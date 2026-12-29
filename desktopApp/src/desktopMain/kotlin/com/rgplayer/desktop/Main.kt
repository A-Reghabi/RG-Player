package com.rgplayer.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.rgplayer.desktop.audio.DesktopAudioPlayerEngine
import com.rgplayer.desktop.library.DesktopLibraryBridge
import com.rgplayer.desktop.ui.DesktopShell
import com.rgplayer.shared.db.DesktopSqlDatabase
import com.rgplayer.shared.db.RgPlayerRepository
import com.rgplayer.shared.state.RgPlayerStore
import com.rgplayer.shared.sync.GoogleDriveSyncService
import com.rgplayer.shared.ui.theme.RgPlayerColors
import com.rgplayer.shared.ui.theme.RgPlayerTheme
import com.rgplayer.shared.ui.util.decodeImageBitmap
import java.awt.Color
import java.awt.Dimension
import java.io.File
import java.util.Properties
import java.util.concurrent.atomic.AtomicBoolean

fun main() = application {
    val store = remember {
        val bridge = DesktopLibraryBridge()
        val db = DesktopSqlDatabase(File(bridge.appDataDir, "rgplayer.db").absolutePath)
        val repository = RgPlayerRepository(db)
        val playerEngine = DesktopAudioPlayerEngine()
        val osName = System.getProperty("os.name").orEmpty().ifBlank { "Desktop" }
        val userName = System.getProperty("user.name").orEmpty().ifBlank { "User" }
        val oauthProps = Properties().apply {
            runCatching {
                Thread.currentThread().contextClassLoader
                    ?.getResourceAsStream("rgplayer_oauth.properties")
                    ?.use { load(it) }
            }
        }
        val builtInClientId = oauthProps.getProperty("gdrive.client.id")?.trim()?.takeIf { it.isNotBlank() }
        val builtInClientSecret = oauthProps.getProperty("gdrive.client.secret")?.trim()?.takeIf { it.isNotBlank() }
        RgPlayerStore(
            repository = repository,
            playerEngine = playerEngine,
            libraryBridge = bridge,
            deviceName = "$osName ($userName)",
            googleDriveSyncService = GoogleDriveSyncService(
                defaultClientId = builtInClientId,
                defaultClientSecret = builtInClientSecret,
            ),
        )
    }

    val closed = remember { AtomicBoolean(false) }
    val closeStoreOnce = remember(store) {
        {
            if (closed.compareAndSet(false, true)) {
                store.close()
            }
        }
    }

    DisposableEffect(store) {
        onDispose {
            closeStoreOnce()
        }
    }

    LaunchedEffect(store) {
        store.syncLibraryDeltaIfNeeded(force = true)
    }

    var suppressPlaybackShortcuts by remember { mutableStateOf(false) }

    val windowState = rememberWindowState(
        width = 1360.dp,
        height = 860.dp,
        position = WindowPosition.Aligned(Alignment.Center),
    )

    val windowIconBitmap = remember {
        runCatching {
            val stream = Thread.currentThread().contextClassLoader?.getResourceAsStream("rg_player_logo.png")
            val bytes = stream?.use { it.readBytes() }
            bytes?.let { decodeImageBitmap(it) }
        }.getOrNull()
    }
    val inAppLogoBitmap = remember {
        runCatching {
            val stream = Thread.currentThread().contextClassLoader?.getResourceAsStream("rg_player_logo_transparent.png")
            val bytes = stream?.use { it.readBytes() }
            bytes?.let { decodeImageBitmap(it) }
        }.getOrNull() ?: windowIconBitmap
    }
    val windowIcon = remember(windowIconBitmap) {
        windowIconBitmap?.let { BitmapPainter(it) }
    }

    Window(
        onCloseRequest = {
            closeStoreOnce()
            exitApplication()
        },
        state = windowState,
        title = "RG Player",
        icon = windowIcon,
        undecorated = true,
        transparent = true,
        onPreviewKeyEvent = { event ->
            if (event.type != KeyEventType.KeyDown) {
                false
            } else {
                val ctrlOrCmd = event.isCtrlPressed || event.isMetaPressed
                when {
                    ctrlOrCmd && event.key == Key.DirectionRight && !suppressPlaybackShortcuts -> {
                        store.skipNext()
                        true
                    }
                    ctrlOrCmd && event.key == Key.DirectionLeft && !suppressPlaybackShortcuts -> {
                        store.skipPrevious()
                        true
                    }
                    else -> false
                }
            }
        },
        onKeyEvent = { event ->
            if (event.type != KeyEventType.KeyDown) {
                false
            } else {
                when {
                    event.key == Key.Spacebar &&
                        !suppressPlaybackShortcuts &&
                        !event.isCtrlPressed &&
                        !event.isAltPressed &&
                        !event.isMetaPressed -> {
                        store.togglePlayPause()
                        true
                    }
                    else -> false
                }
            }
        },
    ) {
        LaunchedEffect(window) {
            window.minimumSize = Dimension(960, 640)
            window.background = Color(0, 0, 0, 0)
        }

        val uiState by store.uiState.collectAsState()
        val isMaximized = windowState.placement == WindowPlacement.Maximized
        val windowShape = if (isMaximized) RectangleShape else RoundedCornerShape(12.dp)
        val windowBorder = if (isMaximized) null else BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFF282828))
        RgPlayerTheme(accentTheme = uiState.accentTheme) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = windowShape,
                color = RgPlayerColors.AppFrameBase,
                border = windowBorder,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    DesktopShell(
                        store = store,
                        logoBitmap = inAppLogoBitmap,
                        windowScope = this@Window,
                        isMaximized = isMaximized,
                        onMinimizeWindow = { windowState.isMinimized = true },
                        onToggleMaximizeWindow = {
                            windowState.placement = if (windowState.placement == WindowPlacement.Maximized) {
                                WindowPlacement.Floating
                            } else {
                                WindowPlacement.Maximized
                            }
                        },
                        onCloseWindow = {
                            closeStoreOnce()
                            exitApplication()
                        },
                        onSuppressSpaceShortcutChanged = { suppress ->
                            suppressPlaybackShortcuts = suppress
                        },
                    )
                }
            }
        }
    }
}
