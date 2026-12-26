package com.rgplayer.desktop.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.awt.Color
import java.awt.Component
import java.awt.FileDialog
import java.awt.Frame
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.imageio.ImageIO
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.UIManager
import javax.swing.filechooser.FileNameExtensionFilter
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * Non-blocking Swing/AWT file and directory pickers executed safely on the EDT with the native
 * system look-and-feel on Windows, macOS, and Linux.
 */
object DesktopFileDialogs {

    private val lookAndFeelInitialized = AtomicBoolean(false)

    /**
     * Opens a folder chooser for selecting a local music library root directory.
     * Returns the selected folder's absolute path, or `null` if cancelled.
     */
    suspend fun pickMusicFolder(
        parent: Component? = null,
        initialDirectory: File? = null,
    ): String? = runOnEdt {
        ensureSystemLookAndFeel()

        val osName = System.getProperty("os.name").orEmpty().lowercase()
        if (osName.contains("mac")) {
            val prevProp = System.getProperty("apple.awt.fileDialogForDirectories")
            try {
                System.setProperty("apple.awt.fileDialogForDirectories", "true")
                val dialog = FileDialog(parent as? Frame, "Select Music Folder", FileDialog.LOAD).apply {
                    initialDirectory?.takeIf { it.isDirectory }?.let { directory = it.absolutePath }
                    isVisible = true
                }
                val dir = dialog.directory
                val file = dialog.file
                if (dir != null && file != null) {
                    File(dir, file).absolutePath
                } else {
                    null
                }
            } finally {
                if (prevProp == null) {
                    System.clearProperty("apple.awt.fileDialogForDirectories")
                } else {
                    System.setProperty("apple.awt.fileDialogForDirectories", prevProp)
                }
            }
        } else {
            val chooser = JFileChooser(initialDirectory ?: defaultMusicDirectory()).apply {
                dialogTitle = "Select Music Folder"
                fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                isAcceptAllFileFilterUsed = false
                isMultiSelectionEnabled = false
            }
            val result = chooser.showOpenDialog(parent)
            if (result == JFileChooser.APPROVE_OPTION) {
                chooser.selectedFile?.absolutePath
            } else {
                null
            }
        }
    }

    /**
     * Opens a save dialog for exporting a `.rgplayer` local database backup.
     * Automatically ensures a `.rgplayer` or `.db` extension if none was entered.
     */
    suspend fun pickBackupExportFile(
        defaultName: String = "rgplayer-backup.rgplayer",
        parent: Component? = null,
        initialDirectory: File? = null,
    ): File? = runOnEdt {
        ensureSystemLookAndFeel()

        val normalizedDefault = defaultName.ifBlank { "rgplayer-backup.rgplayer" }
        val startDir = initialDirectory?.takeIf { it.isDirectory } ?: defaultDocumentsDirectory()
        val chooser = JFileChooser(startDir).apply {
            dialogTitle = "Export RG Player Backup"
            fileSelectionMode = JFileChooser.FILES_ONLY
            fileFilter = FileNameExtensionFilter("RG Player Backup (*.rgplayer, *.db)", "rgplayer", "db")
            selectedFile = File(startDir, normalizedDefault)
        }
        val result = chooser.showSaveDialog(parent)
        if (result == JFileChooser.APPROVE_OPTION) {
            val selected = chooser.selectedFile ?: return@runOnEdt null
            val lower = selected.name.lowercase()
            if (lower.endsWith(".rgplayer") || lower.endsWith(".db")) {
                selected
            } else {
                File(selected.parentFile, "${selected.name}.rgplayer")
            }
        } else {
            null
        }
    }

    /**
     * Opens a file chooser for importing a `.rgplayer` or `.db` local database backup.
     */
    suspend fun pickBackupImportFile(
        parent: Component? = null,
        initialDirectory: File? = null,
    ): File? = runOnEdt {
        ensureSystemLookAndFeel()

        val startDir = initialDirectory?.takeIf { it.isDirectory } ?: defaultDocumentsDirectory()
        val chooser = JFileChooser(startDir).apply {
            dialogTitle = "Import RG Player Backup"
            fileSelectionMode = JFileChooser.FILES_ONLY
            isMultiSelectionEnabled = false
            fileFilter = FileNameExtensionFilter("RG Player Backup (*.rgplayer, *.db)", "rgplayer", "db")
        }
        val result = chooser.showOpenDialog(parent)
        if (result == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile
        } else {
            null
        }
    }

    /**
     * Opens a file chooser for selecting a custom playlist cover image (JPG/PNG/WEBP),
     * downscales to max 512x512 JPEG bytes so it stores & syncs cleanly inside SQLite + Google Drive.
     */
    suspend fun pickImageFile(
        parent: Component? = null,
        initialDirectory: File? = null,
    ): ByteArray? {
        val selected = runOnEdt {
            ensureSystemLookAndFeel()
            val startDir = initialDirectory?.takeIf { it.isDirectory } ?: defaultPicturesDirectory()
            val chooser = JFileChooser(startDir).apply {
                dialogTitle = "Choose Playlist Cover Photo"
                fileSelectionMode = JFileChooser.FILES_ONLY
                isMultiSelectionEnabled = false
                fileFilter = FileNameExtensionFilter("Images (*.jpg, *.jpeg, *.png, *.webp)", "jpg", "jpeg", "png", "webp")
            }
            val result = chooser.showOpenDialog(parent)
            if (result == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
        } ?: return null

        return withContext(Dispatchers.IO) {
            runCatching {
                val src = ImageIO.read(selected)
                if (src != null && src.width > 0 && src.height > 0) {
                    val maxDim = 512
                    val scale = minOf(1.0, maxDim.toDouble() / maxOf(src.width, src.height).toDouble())
                    val targetW = (src.width * scale).roundToInt().coerceAtLeast(1)
                    val targetH = (src.height * scale).roundToInt().coerceAtLeast(1)
                    val rgb = BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB)
                    val g = rgb.createGraphics()
                    try {
                        g.color = Color(0x12, 0x12, 0x12)
                        g.fillRect(0, 0, targetW, targetH)
                        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
                        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                        g.drawImage(src, 0, 0, targetW, targetH, null)
                    } finally {
                        g.dispose()
                    }
                    val baos = ByteArrayOutputStream()
                    ImageIO.write(rgb, "jpg", baos)
                    baos.toByteArray()
                } else if (selected.length() in 1L..1_500_000L) {
                    selected.readBytes()
                } else {
                    null
                }
            }.getOrNull()
        }
    }

    private suspend fun <T> runOnEdt(block: () -> T): T = suspendCancellableCoroutine { cont ->
        SwingUtilities.invokeLater {
            if (!cont.isActive) return@invokeLater
            try {
                val value = block()
                if (cont.isActive) {
                    cont.resume(value)
                }
            } catch (t: Throwable) {
                if (cont.isActive) {
                    cont.resumeWith(Result.failure(t))
                }
            }
        }
    }

    private fun ensureSystemLookAndFeel() {
        if (lookAndFeelInitialized.compareAndSet(false, true)) {
            runCatching {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())
            }
        }
    }

    private fun defaultMusicDirectory(): File {
        val home = File(System.getProperty("user.home").orEmpty())
        val music = File(home, "Music")
        return if (music.isDirectory) music else home
    }

    private fun defaultDocumentsDirectory(): File {
        val home = File(System.getProperty("user.home").orEmpty())
        val docs = File(home, "Documents")
        return if (docs.isDirectory) docs else home
    }

    private fun defaultPicturesDirectory(): File {
        val home = File(System.getProperty("user.home").orEmpty())
        val pics = File(home, "Pictures")
        return if (pics.isDirectory) pics else home
    }
}
