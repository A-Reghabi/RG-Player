package com.rgplayer.shared.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rgplayer.shared.model.AccentTheme

val LocalAccentTheme = compositionLocalOf { AccentTheme.RG_BLUE }

/**
 * RG Player Dark Studio Palette — high-contrast dark surfaces with crash-free live switching
 * via CompositionLocal between RG Player Electric Azure (#1D9BF0) and Emerald Green (#1ED760).
 */
object RgPlayerColors {
    val RgBlueAccent = Color(0xFF1D9BF0)
    val RgBlueHighlight = Color(0xFF4BB0F5)
    val RgBluePress = Color(0xFF157DC4)
    val RgBlueHeaderTint = Color(0xFF0F3452)
    val RgBlueLyricsCard = Color(0xFF133654)

    val EmeraldGreenAccent = Color(0xFF1ED760)
    val EmeraldGreenHighlight = Color(0xFF3BE477)
    val EmeraldGreenPress = Color(0xFF1ABC54)
    val EmeraldGreenHeaderTint = Color(0xFF123B24)
    val EmeraldGreenLyricsCard = Color(0xFF3A4F63)

    @Volatile
    var activeAccentTheme: AccentTheme = AccentTheme.RG_BLUE
        private set

    fun applyAccentTheme(theme: AccentTheme) {
        activeAccentTheme = theme
    }

    val AppFrameBase = Color(0xFF000000)
    val BackgroundBase = Color(0xFF121212)
    val BackgroundElevated = Color(0xFF1F1F1F)
    val BackgroundElevatedHighlight = Color(0xFF2A2A2A)
    val BackgroundElevatedPress = Color(0xFF191919)
    val BackgroundTintedBase = Color(0x1AFFFFFF)
    val BackgroundTintedHighlight = Color(0x24FFFFFF)

    val EssentialBase = Color(0xFFFFFFFF)
    val EssentialSecondary = Color(0xFFB3B3B3)
    val EssentialSubdued = Color(0xFF7C7C7C)

    val BrightAccent: Color
        @Composable get() = when (LocalAccentTheme.current) {
            AccentTheme.RG_BLUE -> RgBlueAccent
            AccentTheme.EMERALD_GREEN -> EmeraldGreenAccent
        }

    val BrightAccentHighlight: Color
        @Composable get() = when (LocalAccentTheme.current) {
            AccentTheme.RG_BLUE -> RgBlueHighlight
            AccentTheme.EMERALD_GREEN -> EmeraldGreenHighlight
        }

    val BrightAccentPress: Color
        @Composable get() = when (LocalAccentTheme.current) {
            AccentTheme.RG_BLUE -> RgBluePress
            AccentTheme.EMERALD_GREEN -> EmeraldGreenPress
        }

    val OnBrightAccent: Color = Color(0xFF000000)

    val HeaderTint: Color
        @Composable get() = when (LocalAccentTheme.current) {
            AccentTheme.RG_BLUE -> RgBlueHeaderTint
            AccentTheme.EMERALD_GREEN -> EmeraldGreenHeaderTint
        }

    val LocalFilesAccent = Color(0xFF1E3264)
    val Negative = Color(0xFFED2C3F)
    val Warning = Color(0xFFFFA42B)
    val Announcement = Color(0xFF1278F2)
    val Divider = Color(0xFF282828)
    val MiniPlayerSurface = Color(0xFF282828)

    val LyricsCardDefault: Color
        @Composable get() = when (LocalAccentTheme.current) {
            AccentTheme.RG_BLUE -> RgBlueLyricsCard
            AccentTheme.EMERALD_GREEN -> EmeraldGreenLyricsCard
        }

    fun accentFor(theme: AccentTheme): Color = when (theme) {
        AccentTheme.RG_BLUE -> RgBlueAccent
        AccentTheme.EMERALD_GREEN -> EmeraldGreenAccent
    }
}

object RgPlayerDimens {
    val LayoutMargin = 16.dp
    val MiniPlayerHeight = 56.dp
    val MiniPlayerCornerRadius = 8.dp
    val MiniPlayerCoverSize = 40.dp
    val TrackRowMinHeight = 56.dp
    val TrackRowCoverSize = 48.dp
    val CoverCornerRadius = 4.dp
    val CardCornerRadius = 8.dp
    val SheetCornerRadius = 16.dp
    val PlayButtonLarge = 52.dp
    val DesktopGlobalNavHeight = 64.dp
    val DesktopPlayerBarHeight = 72.dp
}

private val RgPlayerTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 32.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
    ),
)

@Composable
fun RgPlayerTheme(
    accentTheme: AccentTheme = AccentTheme.RG_BLUE,
    content: @Composable () -> Unit,
) {
    RgPlayerColors.applyAccentTheme(accentTheme)
    val accent = RgPlayerColors.accentFor(accentTheme)
    val colorScheme = darkColorScheme(
        primary = accent,
        onPrimary = RgPlayerColors.OnBrightAccent,
        secondary = RgPlayerColors.EssentialBase,
        onSecondary = RgPlayerColors.AppFrameBase,
        background = RgPlayerColors.BackgroundBase,
        onBackground = RgPlayerColors.EssentialBase,
        surface = RgPlayerColors.BackgroundElevated,
        onSurface = RgPlayerColors.EssentialBase,
        surfaceVariant = RgPlayerColors.BackgroundElevatedHighlight,
        onSurfaceVariant = RgPlayerColors.EssentialSecondary,
        error = RgPlayerColors.Negative,
        onError = RgPlayerColors.EssentialBase,
        outline = RgPlayerColors.Divider,
    )
    CompositionLocalProvider(LocalAccentTheme provides accentTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RgPlayerTypography,
            content = content,
        )
    }
}
