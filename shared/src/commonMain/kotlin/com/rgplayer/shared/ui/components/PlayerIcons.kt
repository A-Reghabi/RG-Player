package com.rgplayer.shared.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Crisp 16x16 geometric vector icons for the desktop player bar:
 * Play, Pause, Previous, Next, Shuffle, Repeat, Repeat One,
 * Now Playing View, Lyrics Microphone, Queue, and Volume states.
 */
object PlayerIcons {

    val Play: ImageVector by lazy {
        ImageVector.Builder(
            name = "PlayerIconPlay",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 16f,
            viewportHeight = 16f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 1.713f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = true, 1.05f, -0.607f)
                lineToRelative(10.89f, 6.288f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0f, 1.212f)
                lineTo(4.05f, 14.894f)
                arcTo(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3f, 14.288f)
                verticalLineTo(1.713f)
                close()
            }
        }.build()
    }

    val Pause: ImageVector by lazy {
        ImageVector.Builder(
            name = "PlayerIconPause",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 16f,
            viewportHeight = 16f,
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(2.7f, 1f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = false, -0.7f, 0.7f)
                verticalLineToRelative(12.6f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = false, 0.7f, 0.7f)
                horizontalLineToRelative(2.6f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = false, 0.7f, -0.7f)
                verticalLineTo(1.7f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = false, -0.7f, -0.7f)
                horizontalLineTo(2.7f)
                close()
                moveTo(10.7f, 1f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = false, -0.7f, 0.7f)
                verticalLineToRelative(12.6f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = false, 0.7f, 0.7f)
                horizontalLineToRelative(2.6f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = false, 0.7f, -0.7f)
                verticalLineTo(1.7f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = false, -0.7f, -0.7f)
                horizontalLineToRelative(-2.6f)
                close()
            }
        }.build()
    }

    val Previous: ImageVector by lazy {
        ImageVector.Builder(
            name = "PlayerIconPrevious",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 16f,
            viewportHeight = 16f,
        ).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(3.3f, 1f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0.7f, 0.7f)
                verticalLineToRelative(5.15f)
                lineToRelative(9.95f, -5.744f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = true, 1.05f, 0.606f)
                verticalLineToRelative(12.575f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = true, -1.05f, 0.607f)
                lineTo(4f, 9.149f)
                verticalLineTo(14.3f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = true, -0.7f, 0.7f)
                horizontalLineTo(1.7f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = true, -0.7f, -0.7f)
                verticalLineTo(1.7f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0.7f, -0.7f)
                horizontalLineToRelative(1.6f)
                close()
            }
        }.build()
    }

    val Next: ImageVector by lazy {
        ImageVector.Builder(
            name = "PlayerIconNext",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 16f,
            viewportHeight = 16f,
        ).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(12.7f, 1f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = false, -0.7f, 0.7f)
                verticalLineToRelative(5.15f)
                lineTo(2.05f, 1.107f)
                arcTo(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = false, 1f, 1.712f)
                verticalLineToRelative(12.575f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = false, 1.05f, 0.607f)
                lineTo(12f, 9.149f)
                verticalLineTo(14.3f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = false, 0.7f, 0.7f)
                horizontalLineToRelative(1.6f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = false, 0.7f, -0.7f)
                verticalLineTo(1.7f)
                arcToRelative(0.7f, 0.7f, 0f, isMoreThanHalf = false, isPositiveArc = false, -0.7f, -0.7f)
                horizontalLineToRelative(-1.6f)
                close()
            }
        }.build()
    }

    val Shuffle: ImageVector by lazy {
        ImageVector.Builder(
            name = "PlayerIconShuffle",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 16f,
            viewportHeight = 16f,
        ).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(13.151f, 0.922f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = true, isPositiveArc = false, -1.06f, 1.06f)
                lineTo(13.109f, 3f)
                horizontalLineTo(11.16f)
                arcToRelative(3.75f, 3.75f, 0f, isMoreThanHalf = false, isPositiveArc = false, -2.873f, 1.34f)
                lineToRelative(-6.173f, 7.356f)
                arcTo(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0.39f, 12.5f)
                horizontalLineTo(0f)
                verticalLineTo(14f)
                horizontalLineToRelative(0.391f)
                arcToRelative(3.75f, 3.75f, 0f, isMoreThanHalf = false, isPositiveArc = false, 2.873f, -1.34f)
                lineToRelative(6.173f, -7.356f)
                arcToRelative(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = true, 1.724f, -0.804f)
                horizontalLineToRelative(1.947f)
                lineToRelative(-1.017f, 1.018f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = false, isPositiveArc = false, 1.06f, 1.06f)
                lineTo(15.98f, 3.75f)
                lineTo(13.15f, 0.922f)
                close()
                moveTo(0.391f, 3.5f)
                arcToRelative(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = true, 1.724f, 0.804f)
                lineToRelative(2.226f, 2.652f)
                lineToRelative(0.98f, -1.168f)
                lineToRelative(-2.057f, -2.448f)
                arcTo(3.75f, 3.75f, 0f, isMoreThanHalf = false, isPositiveArc = false, 0.39f, 2f)
                horizontalLineTo(0f)
                verticalLineToRelative(1.5f)
                horizontalLineToRelative(0.391f)
                close()
                moveTo(9.437f, 10.696f)
                lineToRelative(-0.98f, 1.168f)
                lineToRelative(0.28f, 0.334f)
                arcToRelative(3.75f, 3.75f, 0f, isMoreThanHalf = false, isPositiveArc = false, 2.423f, 1.302f)
                horizontalLineToRelative(1.949f)
                lineToRelative(-1.018f, 1.018f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = true, isPositiveArc = false, 1.06f, 1.06f)
                lineToRelative(2.829f, -2.828f)
                lineToRelative(-2.829f, -2.828f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = true, isPositiveArc = false, -1.06f, 1.06f)
                lineTo(13.109f, 12f)
                horizontalLineTo(11.16f)
                arcToRelative(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = true, -1.724f, -0.804f)
                lineToRelative(-0.0f, -0.5f)
                close()
            }
        }.build()
    }

    val Repeat: ImageVector by lazy {
        ImageVector.Builder(
            name = "PlayerIconRepeat",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 16f,
            viewportHeight = 16f,
        ).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(0f, 4.75f)
                arcTo(3.75f, 3.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3.75f, 1f)
                horizontalLineToRelative(8.5f)
                arcTo(3.75f, 3.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, 16f, 4.75f)
                verticalLineToRelative(5f)
                arcToRelative(3.75f, 3.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, -3.75f, 3.75f)
                horizontalLineTo(9.81f)
                lineToRelative(1.018f, 1.018f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = true, isPositiveArc = true, -1.06f, 1.06f)
                lineTo(6.939f, 12.75f)
                lineToRelative(2.829f, -2.828f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = true, isPositiveArc = true, 1.06f, 1.06f)
                lineTo(9.811f, 12f)
                horizontalLineToRelative(2.439f)
                arcToRelative(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = false, 2.25f, -2.25f)
                verticalLineToRelative(-5f)
                arcToRelative(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = false, -2.25f, -2.25f)
                horizontalLineToRelative(-8.5f)
                arcTo(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = false, 1.5f, 4.75f)
                verticalLineToRelative(5f)
                arcTo(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = false, 3.75f, 12f)
                horizontalLineTo(5f)
                verticalLineToRelative(1.5f)
                horizontalLineTo(3.75f)
                arcTo(3.75f, 3.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0f, 9.75f)
                verticalLineToRelative(-5f)
                close()
            }
        }.build()
    }

    val RepeatOne: ImageVector by lazy {
        ImageVector.Builder(
            name = "PlayerIconRepeatOne",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 16f,
            viewportHeight = 16f,
        ).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(0f, 4.75f)
                arcTo(3.75f, 3.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3.75f, 1f)
                horizontalLineToRelative(8.5f)
                arcTo(3.75f, 3.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, 16f, 4.75f)
                verticalLineToRelative(5f)
                arcToRelative(3.75f, 3.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, -3.75f, 3.75f)
                horizontalLineTo(9.81f)
                lineToRelative(1.018f, 1.018f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = true, isPositiveArc = true, -1.06f, 1.06f)
                lineTo(6.939f, 12.75f)
                lineToRelative(2.829f, -2.828f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = true, isPositiveArc = true, 1.06f, 1.06f)
                lineTo(9.811f, 12f)
                horizontalLineToRelative(2.439f)
                arcToRelative(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = false, 2.25f, -2.25f)
                verticalLineToRelative(-5f)
                arcToRelative(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = false, -2.25f, -2.25f)
                horizontalLineToRelative(-8.5f)
                arcTo(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = false, 1.5f, 4.75f)
                verticalLineToRelative(5f)
                arcTo(2.25f, 2.25f, 0f, isMoreThanHalf = false, isPositiveArc = false, 3.75f, 12f)
                horizontalLineTo(5f)
                verticalLineToRelative(1.5f)
                horizontalLineTo(3.75f)
                arcTo(3.75f, 3.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0f, 9.75f)
                verticalLineToRelative(-5f)
                close()
                // Crisp "1" inside loop
                moveTo(7.35f, 5.2f)
                horizontalLineToRelative(1.3f)
                verticalLineToRelative(4.4f)
                horizontalLineToRelative(-1.15f)
                verticalLineTo(6.35f)
                lineToRelative(-0.85f, 0.55f)
                verticalLineToRelative(-1.05f)
                lineToRelative(0.7f, -0.65f)
                close()
            }
        }.build()
    }

    /** Desktop "Now Playing View" icon: rounded frame with play triangle inside. */
    val NowPlayingView: ImageVector by lazy {
        ImageVector.Builder(
            name = "PlayerIconNowPlayingView",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 16f,
            viewportHeight = 16f,
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.EvenOdd,
            ) {
                moveTo(11.196f, 8f)
                lineTo(6f, 5f)
                verticalLineToRelative(6f)
                lineToRelative(5.196f, -3f)
                close()
                moveTo(1.5f, 2f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 0f, 3.5f)
                verticalLineToRelative(9f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 1.5f, 14f)
                horizontalLineToRelative(13f)
                arcToRelative(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 1.5f, -1.5f)
                verticalLineToRelative(-9f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 14.5f, 2f)
                horizontalLineToRelative(-13f)
                close()
                moveTo(1.5f, 3.5f)
                horizontalLineToRelative(13f)
                verticalLineToRelative(9f)
                horizontalLineToRelative(-13f)
                verticalLineToRelative(-9f)
                close()
            }
        }.build()
    }

    /** Desktop "Lyrics" icon: iconic angled stage microphone. */
    val LyricsMic: ImageVector by lazy {
        ImageVector.Builder(
            name = "PlayerIconLyricsMic",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 16f,
            viewportHeight = 16f,
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.45f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Mic head circle centered around (11, 5)
                moveTo(13.4f, 2.6f)
                arcToRelative(3.1f, 3.1f, 0f, isMoreThanHalf = true, isPositiveArc = true, -4.38f, 4.38f)
                arcToRelative(3.1f, 3.1f, 0f, isMoreThanHalf = false, isPositiveArc = true, 4.38f, -4.38f)
                close()
                // Diagonal grip band across mic head
                moveTo(9.1f, 3.4f)
                lineTo(12.6f, 6.9f)
                // Tapered handle going down-left
                moveTo(8.7f, 7.3f)
                lineTo(3.1f, 11.4f)
                arcToRelative(1.1f, 1.1f, 0f, isMoreThanHalf = false, isPositiveArc = false, -0.15f, 1.65f)
                lineToRelative(0.0f, 0.0f)
                arcToRelative(1.1f, 1.1f, 0f, isMoreThanHalf = false, isPositiveArc = false, 1.65f, -0.15f)
                lineTo(8.7f, 7.3f)
            }
        }.build()
    }

    /** Desktop "Queue" icon: top rounded box + 2 horizontal bars below. */
    val Queue: ImageVector by lazy {
        ImageVector.Builder(
            name = "PlayerIconQueue",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 16f,
            viewportHeight = 16f,
        ).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(15f, 15f)
                horizontalLineTo(1f)
                verticalLineToRelative(-1.5f)
                horizontalLineToRelative(14f)
                verticalLineTo(15f)
                close()
                moveTo(15f, 11f)
                horizontalLineTo(1f)
                verticalLineToRelative(-1.5f)
                horizontalLineToRelative(14f)
                verticalLineTo(11f)
                close()
                moveTo(12.5f, 1f)
                horizontalLineToRelative(-9f)
                arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 1f, 3.5f)
                verticalLineTo(4f)
                arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 3.5f, 6.5f)
                horizontalLineToRelative(9f)
                arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 15f, 4f)
                verticalLineToRelative(-0.5f)
                arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 12.5f, 1f)
                close()
                moveTo(13.5f, 4f)
                arcToRelative(1f, 1f, 0f, isMoreThanHalf = false, isPositiveArc = true, -1f, 1f)
                horizontalLineToRelative(-9f)
                arcToRelative(1f, 1f, 0f, isMoreThanHalf = false, isPositiveArc = true, -1f, -1f)
                verticalLineToRelative(-0.5f)
                arcToRelative(1f, 1f, 0f, isMoreThanHalf = false, isPositiveArc = true, 1f, -1f)
                horizontalLineToRelative(9f)
                arcToRelative(1f, 1f, 0f, isMoreThanHalf = false, isPositiveArc = true, 1f, 1f)
                verticalLineTo(4f)
                close()
            }
        }.build()
    }

    val VolumeHigh: ImageVector by lazy {
        ImageVector.Builder(
            name = "PlayerIconVolumeHigh",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 16f,
            viewportHeight = 16f,
        ).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(9.741f, 0.85f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0.375f, 0.65f)
                verticalLineToRelative(13f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, -1.125f, 0.65f)
                lineToRelative(-6.925f, -4f)
                arcToRelative(3.642f, 3.642f, 0f, isMoreThanHalf = false, isPositiveArc = true, -1.33f, -4.967f)
                arcToRelative(3.639f, 3.639f, 0f, isMoreThanHalf = false, isPositiveArc = true, 1.33f, -1.332f)
                lineToRelative(6.925f, -4f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0.75f, 0f)
                close()
                moveTo(8.616f, 2.799f)
                lineTo(2.816f, 6.149f)
                arcToRelative(2.142f, 2.142f, 0f, isMoreThanHalf = false, isPositiveArc = false, 0f, 3.703f)
                lineToRelative(5.8f, 3.35f)
                verticalLineTo(2.799f)
                close()
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12.2f, 5.4f)
                arcToRelative(3.6f, 3.6f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0f, 5.2f)
                moveTo(14.0f, 3.6f)
                arcToRelative(6.2f, 6.2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0f, 8.8f)
            }
        }.build()
    }

    val VolumeMedium: ImageVector by lazy {
        ImageVector.Builder(
            name = "PlayerIconVolumeMedium",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 16f,
            viewportHeight = 16f,
        ).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(9.741f, 0.85f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0.375f, 0.65f)
                verticalLineToRelative(13f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, -1.125f, 0.65f)
                lineToRelative(-6.925f, -4f)
                arcToRelative(3.642f, 3.642f, 0f, isMoreThanHalf = false, isPositiveArc = true, -1.33f, -4.967f)
                arcToRelative(3.639f, 3.639f, 0f, isMoreThanHalf = false, isPositiveArc = true, 1.33f, -1.332f)
                lineToRelative(6.925f, -4f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0.75f, 0f)
                close()
                moveTo(8.616f, 2.799f)
                lineTo(2.816f, 6.149f)
                arcToRelative(2.142f, 2.142f, 0f, isMoreThanHalf = false, isPositiveArc = false, 0f, 3.703f)
                lineToRelative(5.8f, 3.35f)
                verticalLineTo(2.799f)
                close()
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12.2f, 5.4f)
                arcToRelative(3.6f, 3.6f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0f, 5.2f)
            }
        }.build()
    }

    val VolumeMute: ImageVector by lazy {
        ImageVector.Builder(
            name = "PlayerIconVolumeMute",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 16f,
            viewportHeight = 16f,
        ).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(9.741f, 0.85f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0.375f, 0.65f)
                verticalLineToRelative(13f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, -1.125f, 0.65f)
                lineToRelative(-6.925f, -4f)
                arcToRelative(3.642f, 3.642f, 0f, isMoreThanHalf = false, isPositiveArc = true, -1.33f, -4.967f)
                arcToRelative(3.639f, 3.639f, 0f, isMoreThanHalf = false, isPositiveArc = true, 1.33f, -1.332f)
                lineToRelative(6.925f, -4f)
                arcToRelative(0.75f, 0.75f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0.75f, 0f)
                close()
                moveTo(8.616f, 2.799f)
                lineTo(2.816f, 6.149f)
                arcToRelative(2.142f, 2.142f, 0f, isMoreThanHalf = false, isPositiveArc = false, 0f, 3.703f)
                lineToRelative(5.8f, 3.35f)
                verticalLineTo(2.799f)
                close()
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(11.8f, 6.1f)
                lineTo(15.2f, 9.5f)
                moveTo(15.2f, 6.1f)
                lineTo(11.8f, 9.5f)
            }
        }.build()
    }
}
