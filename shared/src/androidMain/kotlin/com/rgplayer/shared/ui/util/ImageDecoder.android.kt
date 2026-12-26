package com.rgplayer.shared.ui.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File

private const val MAX_DECODED_ARTWORK_PX = 384

private fun computeSampleSize(outWidth: Int, outHeight: Int, targetMaxPx: Int): Int {
    var sampleSize = 1
    if (outWidth > targetMaxPx || outHeight > targetMaxPx) {
        val halfW = outWidth / 2
        val halfH = outHeight / 2
        while ((halfW / sampleSize) >= targetMaxPx && (halfH / sampleSize) >= targetMaxPx) {
            sampleSize *= 2
        }
    }
    return sampleSize
}

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? =
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, MAX_DECODED_ARTWORK_PX)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)?.asImageBitmap()
    }.getOrNull()

actual fun loadImageBitmapFromFile(path: String?, maxSizePx: Int): ImageBitmap? {
    if (path.isNullOrBlank()) return null
    val file = File(path)
    if (!file.exists() || !file.isFile) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val target = maxSizePx.coerceIn(128, 512)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, target)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(path, decodeOpts)?.asImageBitmap()
    }.getOrNull()
}
