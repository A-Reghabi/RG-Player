package com.rgplayer.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import com.rgplayer.android.library.AndroidLibraryBridge
import com.rgplayer.android.playback.RgPlayerPlaybackService
import com.rgplayer.android.sync.AndroidOAuthHelper
import com.rgplayer.android.ui.AndroidMobileShell
import com.rgplayer.shared.state.RgPlayerStore
import com.rgplayer.shared.sync.LocalBackupManager
import com.rgplayer.shared.ui.theme.RgPlayerTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val store: RgPlayerStore
        get() = (application as RgPlayerApplication).store

    private var pendingMediaStoreAdd = false
    private var pendingAutoScanOnGrant = false
    private var pendingCoverImageDeferred: CompletableDeferred<ByteArray?>? = null
    private val audioPermissionGrantedState = mutableStateOf(false)
    private val notificationPermissionGrantedState = mutableStateOf(true)
    private val bluetoothPermissionGrantedState = mutableStateOf(true)
    private val permissionAttemptedState = mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        permissionAttemptedState.value = true
        refreshPermissionStates()
        val audioPermission = requiredAudioPermission()
        val audioGranted = grants[audioPermission] == true || hasAudioPermission()
        if (pendingMediaStoreAdd || (pendingAutoScanOnGrant && audioGranted && store.uiState.value.allTracks.isEmpty())) {
            val wasExplicitMediaStore = pendingMediaStoreAdd
            pendingMediaStoreAdd = false
            pendingAutoScanOnGrant = false
            if (audioGranted) {
                store.addLibraryRootAndScan(
                    uri = AndroidLibraryBridge.MEDIA_STORE_AUDIO_ROOT,
                    displayName = "Device Audio (MediaStore)",
                )
            } else if (wasExplicitMediaStore) {
                store.showSnackbar("Audio permission is needed to scan Device Audio")
            }
        } else {
            pendingAutoScanOnGrant = false
        }
    }

    private val pickCoverImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        val deferred = pendingCoverImageDeferred
        pendingCoverImageDeferred = null
        if (deferred == null) return@registerForActivityResult
        if (uri == null) {
            deferred.complete(null)
            return@registerForActivityResult
        }
        lifecycleScope.launch(Dispatchers.IO) {
            val bytes = decodeAndResizeImageUri(uri)
            deferred.complete(bytes)
        }
    }

    private val pickFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            handlePickedMusicFolder(treeUri)
        }
    }

    private val pickSyncFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            val readWriteFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { contentResolver.takePersistableUriPermission(treeUri, readWriteFlags) }
            val name = DocumentFile.fromTreeUri(this, treeUri)?.name?.takeIf { it.isNotBlank() } ?: "Sync Folder"
            store.configureSyncFolder(treeUri.toString(), name)
        }
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { outputUri ->
        if (outputUri != null) {
            exportPortableBackupToUri(outputUri)
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { inputUri ->
        if (inputUri != null) {
            importPortableBackupFromUri(inputUri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        AndroidOAuthHelper.handleIntent(intent)
        refreshPermissionStates()

        setContent {
            val uiState by store.uiState.collectAsState()
            RgPlayerTheme(accentTheme = uiState.accentTheme) {
                AndroidMobileShell(
                    store = store,
                    hasAudioPermission = audioPermissionGrantedState.value,
                    hasNotificationPermission = notificationPermissionGrantedState.value,
                    hasBluetoothPermission = bluetoothPermissionGrantedState.value,
                    permissionAlreadyAttempted = permissionAttemptedState.value,
                    onRequestAllEssentialPermissions = { requestEssentialPermissionsFromOnboarding() },
                    onRequestAudioPermission = { requestAudioPermissionNow() },
                    onRequestNotificationPermission = { requestNotificationPermissionNow() },
                    onRequestBluetoothPermission = { requestBluetoothPermissionNow() },
                    onOpenNotificationSettings = { openNotificationSettings() },
                    onOpenAppSystemSettings = { openAppSystemSettings() },
                    onPickPlaylistCoverImage = { pickPlaylistCoverImage() },
                    onPickMusicFolder = { pickFolderLauncher.launch(null) },
                    onPickSyncFolder = { pickSyncFolderLauncher.launch(null) },
                    onAddMediaStore = { handleAddMediaStore() },
                    onExportLocalBackup = { exportBackupLauncher.launch(defaultBackupFileName()) },
                    onImportLocalBackup = {
                        importBackupLauncher.launch(
                            arrayOf(
                                "application/zip",
                                "application/octet-stream",
                                "application/x-sqlite3",
                                "application/json",
                                "*/*",
                            ),
                        )
                    },
                    onConnectGoogleDrive = { launchGoogleDriveOAuth() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStates()
        store.syncLibraryDeltaIfNeeded()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        AndroidOAuthHelper.handleIntent(intent)
    }

    private fun requiredAudioPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, requiredAudioPermission()) == PackageManager.PERMISSION_GRANTED

    private fun hasNotificationPermission(): Boolean {
        val systemEnabled = NotificationManagerCompat.from(this).areNotificationsEnabled()
        if (!systemEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun refreshPermissionStates() {
        audioPermissionGrantedState.value = hasAudioPermission()
        notificationPermissionGrantedState.value = hasNotificationPermission()
        bluetoothPermissionGrantedState.value = hasBluetoothPermission()
    }

    private fun requestEssentialPermissionsFromOnboarding() {
        val needed = buildList {
            val audioPerm = requiredAudioPermission()
            if (ContextCompat.checkSelfPermission(this@MainActivity, audioPerm) != PackageManager.PERMISSION_GRANTED) {
                add(audioPerm)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.BLUETOOTH_CONNECT,
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    add(Manifest.permission.BLUETOOTH_CONNECT)
                }
            }
        }
        if (needed.isNotEmpty()) {
            pendingAutoScanOnGrant = true
            permissionLauncher.launch(needed.toTypedArray())
        } else {
            refreshPermissionStates()
        }
    }

    private fun requestAudioPermissionNow() {
        permissionLauncher.launch(arrayOf(requiredAudioPermission()))
    }

    private fun requestNotificationPermissionNow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        } else {
            openNotificationSettings()
        }
    }

    private fun requestBluetoothPermissionNow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
        } else {
            openAppSystemSettings()
        }
    }

    private fun openNotificationSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, RgPlayerPlaybackService.PLAYBACK_CHANNEL_ID)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
        }
        runCatching { startActivity(intent) }.onFailure { openAppSystemSettings() }
    }

    private fun openAppSystemSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        runCatching { startActivity(intent) }
    }

    private suspend fun pickPlaylistCoverImage(): ByteArray? {
        pendingCoverImageDeferred?.cancel()
        val deferred = CompletableDeferred<ByteArray?>()
        pendingCoverImageDeferred = deferred
        withContext(Dispatchers.Main) {
            pickCoverImageLauncher.launch("image/*")
        }
        return runCatching { deferred.await() }.getOrNull()
    }

    private fun decodeAndResizeImageUri(uri: Uri): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        val maxDim = 512
        var sampleSize = 1
        while ((bounds.outWidth / sampleSize) > maxDim * 2 || (bounds.outHeight / sampleSize) > maxDim * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val raw = contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return@runCatching null

        val scale = minOf(1f, maxDim.toFloat() / maxOf(raw.width, raw.height).toFloat())
        val finalBitmap = if (scale < 1f) {
            val w = (raw.width * scale).roundToInt().coerceAtLeast(1)
            val h = (raw.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(raw, w, h, true).also {
                if (it !== raw) raw.recycle()
            }
        } else {
            raw
        }

        val baos = ByteArrayOutputStream()
        finalBitmap.compress(Bitmap.CompressFormat.JPEG, 86, baos)
        finalBitmap.recycle()
        baos.toByteArray()
    }.getOrNull()

    private fun requestStartupPermissionsIfNeeded() {
        val needed = buildList {
            val audioPerm = requiredAudioPermission()
            if (ContextCompat.checkSelfPermission(this@MainActivity, audioPerm) != PackageManager.PERMISSION_GRANTED) {
                add(audioPerm)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun handleAddMediaStore() {
        if (hasAudioPermission()) {
            store.addLibraryRootAndScan(
                uri = AndroidLibraryBridge.MEDIA_STORE_AUDIO_ROOT,
                displayName = "Device Audio (MediaStore)",
            )
        } else {
            pendingMediaStoreAdd = true
            permissionLauncher.launch(arrayOf(requiredAudioPermission()))
        }
    }

    private fun handlePickedMusicFolder(treeUri: Uri) {
        val readWriteFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            contentResolver.takePersistableUriPermission(treeUri, readWriteFlags)
        }.onFailure {
            runCatching {
                contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val displayName = runCatching {
            DocumentFile.fromTreeUri(this, treeUri)?.name?.takeIf { it.isNotBlank() }
        }.getOrNull()
            ?: treeUri.lastPathSegment
                ?.substringAfterLast(':')
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
            ?: "Music Folder"

        store.addLibraryRootAndScan(treeUri.toString(), displayName)
    }

    private fun exportPortableBackupToUri(outputUri: Uri) {
        lifecycleScope.launch(Dispatchers.IO) {
            val tmpFile = File(cacheDir, "rgplayer_export_${System.currentTimeMillis()}.rgplayer")
            try {
                val exportResult = LocalBackupManager.exportPortableBackup(
                    repo = store.repository,
                    artworkCacheDir = store.libraryBridge.artworkCacheDir,
                    outputFile = tmpFile,
                    deviceName = store.deviceName,
                )
                exportResult.onSuccess { exportedFile ->
                    val outStream = contentResolver.openOutputStream(outputUri, "wt")
                        ?: contentResolver.openOutputStream(outputUri)
                        ?: throw IllegalStateException("Could not open destination file for writing")
                    outStream.use { out ->
                        exportedFile.inputStream().use { input ->
                            input.copyTo(out)
                        }
                        out.flush()
                    }
                    val chosenName = runCatching {
                        DocumentFile.fromSingleUri(this@MainActivity, outputUri)?.name
                    }.getOrNull()?.takeIf { it.isNotBlank() } ?: exportedFile.name
                    store.showSnackbar("Exported portable backup: $chosenName")
                }.onFailure { err ->
                    store.showSnackbar("Export failed: ${err.message ?: "Unknown error"}")
                }
            } catch (t: Throwable) {
                store.showSnackbar("Export failed: ${t.message ?: "Could not write backup file"}")
            } finally {
                runCatching { tmpFile.delete() }
            }
        }
    }

    private fun importPortableBackupFromUri(inputUri: Uri) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                // Clean up older temporary import files before creating a new copy.
                val cutoff = System.currentTimeMillis() - 5 * 60 * 1000L
                cacheDir.listFiles { f -> f.name.startsWith("rgplayer_import_") && f.lastModified() < cutoff }
                    ?.forEach { runCatching { it.delete() } }

                val originalName = runCatching {
                    DocumentFile.fromSingleUri(this@MainActivity, inputUri)?.name
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: "backup.rgplayer"
                val safeName = originalName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val tmpFile = File(cacheDir, "rgplayer_import_${System.currentTimeMillis()}_$safeName")

                val inStream = contentResolver.openInputStream(inputUri)
                    ?: throw IllegalStateException("Could not read selected backup file")
                inStream.use { input ->
                    tmpFile.outputStream().use { out ->
                        input.copyTo(out)
                        out.flush()
                    }
                }

                store.importLocalBackup(tmpFile)
            } catch (t: Throwable) {
                store.showSnackbar("Import failed: ${t.message ?: "Could not open backup file"}")
            }
        }
    }

    private fun launchGoogleDriveOAuth() {
        val prepared = store.prepareGoogleDriveAuth(AndroidOAuthHelper.REDIRECT_URI)
        if (prepared == null) {
            store.showSnackbar("Configure and save your Google Drive OAuth Client ID first")
            return
        }
        val (authUrl, codeVerifier) = prepared
        lifecycleScope.launch {
            val result = AndroidOAuthHelper.launchAndAwaitAuthCode(
                context = this@MainActivity,
                authUrl = authUrl,
            )
            result.onSuccess { authCode ->
                store.completeGoogleDriveOAuth(
                    authCode = authCode,
                    redirectUri = AndroidOAuthHelper.REDIRECT_URI,
                    codeVerifier = codeVerifier,
                )
            }.onFailure { err ->
                store.showSnackbar(err.message ?: "Google Drive sign-in was cancelled")
            }
        }
    }

    private fun defaultBackupFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        return "rgplayer-backup-$stamp.rgplayer"
    }
}
