package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.DesignStyle
import com.example.core.ThemeMode

@Immutable
data class StudioStyleTokens(
    val designStyle: DesignStyle = DesignStyle.OBSIDIAN_NEON,
    val cardCornerRadius: Dp = 18.dp,
    val chipCornerRadius: Dp = 12.dp,
    val cardBorderWidth: Dp = 1.dp,
    val cardElevation: Dp = 4.dp,
    val glassmorphismActive: Boolean = true,
    val glassOpacity: Float = 0.76f,
    val glassBlurDp: Dp = 12.dp,
    val isDark: Boolean = true
)

val LocalStudioTokens = staticCompositionLocalOf { StudioStyleTokens() }

fun resolveColorScheme(
    designStyle: DesignStyle,
    chromePaletteId: String?,
    useDark: Boolean
): ColorScheme {
    val overridePalette = ChromePalettes.byId(chromePaletteId)
    if (overridePalette != null) {
        return if (useDark) overridePalette.darkColorScheme else overridePalette.lightColorScheme
    }
    return baseSchemeFor(designStyle, useDark)
}

@Composable
fun AutoPenTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    designStyle: DesignStyle = DesignStyle.OBSIDIAN_NEON,
    chromePaletteId: String? = null,
    dynamicColor: Boolean = false,
    fontScale: Float = 1.0f,
    liquidGlassActive: Boolean = false,
    liquidGlassOpacity: Float = 0.76f,
    liquidGlassBlurDp: Float = 12f,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> resolveColorScheme(designStyle, chromePaletteId, useDark)
    }

    val clampedAlpha = liquidGlassOpacity.coerceIn(0.45f, 0.94f)
    val clampedBlur = liquidGlassBlurDp.coerceIn(0f, 28f).dp
    val colorScheme = if (liquidGlassActive) {
        baseScheme.copy(
            surfaceContainer = baseScheme.surfaceContainer.copy(alpha = clampedAlpha),
            surfaceContainerHigh = baseScheme.surfaceContainerHigh.copy(alpha = (clampedAlpha + 0.08f).coerceAtMost(0.95f)),
            surfaceContainerHighest = baseScheme.surfaceContainerHighest.copy(alpha = (clampedAlpha + 0.14f).coerceAtMost(0.98f))
        )
    } else {
        baseScheme
    }

    val tokens = StudioStyleTokens(
        designStyle = designStyle,
        cardCornerRadius = designStyle.cardRadiusDp.dp,
        chipCornerRadius = designStyle.chipRadiusDp.dp,
        cardBorderWidth = designStyle.borderWidthDp.dp,
        cardElevation = if (liquidGlassActive) 0.dp else designStyle.elevationDp.dp,
        glassmorphismActive = liquidGlassActive,
        glassOpacity = clampedAlpha,
        glassBlurDp = clampedBlur,
        isDark = useDark
    )

    val shapes = Shapes(
        extraSmall = RoundedCornerShape(tokens.chipCornerRadius),
        small = RoundedCornerShape(tokens.chipCornerRadius),
        medium = RoundedCornerShape(tokens.cardCornerRadius),
        large = RoundedCornerShape((tokens.cardCornerRadius.value + 4f).dp),
        extraLarge = RoundedCornerShape((tokens.cardCornerRadius.value + 8f).dp)
    )

    CompositionLocalProvider(LocalStudioTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = createAutoPenTypography(fontScale),
            shapes = shapes,
            content = content
        )
    }
}
