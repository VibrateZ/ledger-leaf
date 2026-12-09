package com.ledgerleaf.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTonalElevationEnabled
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class AppearanceMode(val label: String) {
    System("跟随系统"),
    Light("浅色"),
    Dark("深色"),
}

object LedgerShapes {
    val extraExtraLarge = RoundedCornerShape(48.dp)

    internal val material = Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(20.dp),
        extraLarge = RoundedCornerShape(32.dp),
    )
}

private val chineseLocales = LocaleList("zh-Hans-CN")

private fun TextStyle.ledgerType(
    size: Int,
    line: Int,
    weight: FontWeight = FontWeight.Normal,
): TextStyle = copy(
    // Android sans-serif selects Roboto and a locale-appropriate Noto Sans CJK fallback on AOSP.
    fontFamily = FontFamily.SansSerif,
    localeList = chineseLocales,
    fontSize = size.sp,
    lineHeight = (line * 1.07f).sp,
    fontWeight = weight,
)

private val base = Typography()
private val ledgerTypography = Typography(
    displayLarge = base.displayLarge.ledgerType(57, 64),
    displayMedium = base.displayMedium.ledgerType(45, 52),
    displaySmall = base.displaySmall.ledgerType(36, 44),
    headlineLarge = base.headlineLarge.ledgerType(32, 40),
    headlineMedium = base.headlineMedium.ledgerType(28, 36),
    headlineSmall = base.headlineSmall.ledgerType(24, 32),
    titleLarge = base.titleLarge.ledgerType(22, 28, FontWeight.Medium),
    titleMedium = base.titleMedium.ledgerType(16, 24, FontWeight.Medium),
    titleSmall = base.titleSmall.ledgerType(14, 20, FontWeight.Medium),
    bodyLarge = base.bodyLarge.ledgerType(16, 24),
    bodyMedium = base.bodyMedium.ledgerType(14, 20),
    bodySmall = base.bodySmall.ledgerType(12, 16),
    labelLarge = base.labelLarge.ledgerType(14, 20, FontWeight.Medium),
    labelMedium = base.labelMedium.ledgerType(12, 16, FontWeight.Medium),
    labelSmall = base.labelSmall.ledgerType(11, 16, FontWeight.Medium),
)

val TextStyle.emphasized: TextStyle
    get() = copy(fontWeight = FontWeight.SemiBold)

val TextStyle.amount: TextStyle
    get() = emphasized.copy(fontFeatureSettings = "'tnum' 1")

@Composable
fun LedgerTheme(
    palette: LedgerPalette = LedgerPalette.CoastalBlue,
    appearance: AppearanceMode = AppearanceMode.System,
    content: @Composable () -> Unit,
) {
    val dark = when (appearance) {
        AppearanceMode.System -> isSystemInDarkTheme()
        AppearanceMode.Light -> false
        AppearanceMode.Dark -> true
    }
    CompositionLocalProvider(LocalTonalElevationEnabled provides false) {
        MaterialTheme(
            colorScheme = palette.colorScheme(dark),
            shapes = LedgerShapes.material,
            typography = ledgerTypography,
        ) {
            val voxelPalette = rememberVoxelPalette(dark)
            CompositionLocalProvider(
                LocalVoxelPalette provides voxelPalette,
                LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                content = content,
            )
        }
    }
}
