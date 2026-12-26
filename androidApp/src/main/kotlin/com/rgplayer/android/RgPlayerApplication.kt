package com.rgplayer.android

import android.app.Application
import android.os.Build
import com.rgplayer.android.library.AndroidLibraryBridge
import com.rgplayer.android.library.RgPlayerLibraryScanService
import com.rgplayer.android.playback.AndroidAudioPlayerEngine
import com.rgplayer.shared.db.AndroidSqlDatabase
import com.rgplayer.shared.db.RgPlayerRepository
import com.rgplayer.shared.state.RgPlayerStore
import com.rgplayer.shared.sync.GoogleDriveSyncService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File

class RgPlayerApplication : Application() {

    private var storeInitialized = false
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val store: RgPlayerStore by lazy {
        val bridge = AndroidLibraryBridge(this)
        val dbFile = File(bridge.appDataDir, "rgplayer.db")
        val database = AndroidSqlDatabase(dbFile.absolutePath)
        val repository = RgPlayerRepository(database)
        val playerEngine = AndroidAudioPlayerEngine(this)
        val modelName = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Device"

        storeInitialized = true
        RgPlayerStore(
            repository = repository,
            playerEngine = playerEngine,
            libraryBridge = bridge,
            deviceName = "Android ($modelName)",
            googleDriveSyncService = GoogleDriveSyncService(
                defaultClientId = BuildConfig.GDRIVE_ANDROID_CLIENT_ID.takeIf { it.isNotBlank() },
                defaultClientSecret = null,
            ),
        ).also { createdStore ->
            // Automatically promote active scans into a Foreground Service so scanning continues
            // smoothly even when the user switches apps or locks the screen.
            appScope.launch {
                createdStore.uiState
                    .map { it.scanProgress.isScanning }
                    .distinctUntilChanged()
                    .collect { scanning ->
                        if (scanning) {
                            RgPlayerLibraryScanService.start(this@RgPlayerApplication)
                        }
                    }
            }
        }
    }

    override fun onTerminate() {
        if (storeInitialized) {
            runCatching { store.close() }
        }
        super.onTerminate()
    }
}
