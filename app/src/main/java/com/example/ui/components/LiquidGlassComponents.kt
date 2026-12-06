package com.example.ui.components

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.BackdropKind
import com.example.core.ThemeMode
import com.example.ui.theme.LocalStudioTokens

@DrawableRes
fun backdropDrawableRes(backdrop: BackdropKind): Int? = when (backdrop) {
    BackdropKind.NONE -> null
    BackdropKind.WET_CONCRETE -> R.drawable.backdrop_wet_concrete
    BackdropKind.ASPHALT -> R.drawable.backdrop_asphalt
    BackdropKind.WINTER_GLASS -> R.drawable.backdrop_winter_night
}

@Composable
fun KochNoirBackdropLayer(
    backdrop: BackdropKind,
    themeMode: ThemeMode,
    glassOpacity: Float = 0.76f,
    glassBlurDp: Float = 12f,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val bgBase = MaterialTheme.colorScheme.background

    Box(modifier = modifier.fillMaxSize()) {
        Crossfade(
            targetState = backdrop,
            animationSpec = tween(durationMillis = 360),
            label = "backdropCrossfade"
        ) { activeBackdrop ->
            val drawableRes = backdropDrawableRes(activeBackdrop)
            if (drawableRes != null) {
                val effectiveBlur = glassBlurDp.coerceIn(0f, 28f).dp
                val imageModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && effectiveBlur > 0.dp) {
                    Modifier
                        .fillMaxSize()
                        .blur(
                            radiusX = effectiveBlur,
                            radiusY = effectiveBlur,
                            edgeTreatment = BlurredEdgeTreatment.Rectangle
                        )
                } else {
                    Modifier.fillMaxSize()
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = drawableRes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = imageModifier
                    )

                    // Frosted Glassmorphism atmospheric scrim + subtle accent reflection
                    val scrimAlphaTop = if (isDark) (0.54f * glassOpacity + 0.14f) else 0.72f
                    val scrimAlphaMid = if (isDark) (0.38f * glassOpacity + 0.08f) else 0.62f
                    val scrimAlphaBot = if (isDark) (0.68f * glassOpacity + 0.16f) else 0.84f

                    val scrimBrush = Brush.verticalGradient(
                        listOf(
                            bgBase.copy(alpha = scrimAlphaTop.coerceIn(0.28f, 0.90f)),
                            bgBase.copy(alpha = scrimAlphaMid.coerceIn(0.20f, 0.85f)),
                            bgBase.copy(alpha = scrimAlphaBot.coerceIn(0.42f, 0.94f))
                        )
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(scrimBrush)
                    )

                    // Specular ambient gradient highlight for depth under liquid glass cards
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        primary.copy(alpha = if (isDark) 0.14f else 0.09f),
                                        secondary.copy(alpha = if (isDark) 0.08f else 0.05f),
                                        Color.Transparent
                                    ),
                                    center = Offset(220f, 260f),
                                    radius = 1250f
                                )
                            )
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgBase)
                )
            }
        }

        content()
    }
}

@Composable
fun liquidGlassCardBorder(
    active: Boolean,
    borderWidth: Dp = 1.dp
): BorderStroke {
    val tokens = LocalStudioTokens.current
    val effectiveWidth = if (active) borderWidth.coerceAtLeast(1.dp) else tokens.cardBorderWidth
    return if (active) {
        BorderStroke(
            width = effectiveWidth,
            brush = Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = if (tokens.isDark) 0.36f else 0.74f),
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.40f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.26f),
                    Color.White.copy(alpha = if (tokens.isDark) 0.14f else 0.45f)
                )
            )
        )
    } else {
        BorderStroke(
            width = effectiveWidth,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalStudioTokens.current
    val shape = RoundedCornerShape(tokens.cardCornerRadius)
    val glassActive = tokens.glassmorphismActive
    val border = liquidGlassCardBorder(active = glassActive, borderWidth = tokens.cardBorderWidth)

    val sheenBrush = if (glassActive) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (tokens.isDark) 0.10f else 0.30f),
                Color.White.copy(alpha = if (tokens.isDark) 0.02f else 0.06f),
                Color.Transparent
            )
        )
    } else {
        null
    }

    val clickableModifier = if (onClick != null) {
        modifier.clip(shape).clickable(onClick = onClick)
    } else {
        modifier
    }

    Card(
        shape = shape,
        border = border,
        elevation = CardDefaults.cardElevation(defaultElevation = tokens.cardElevation),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = clickableModifier
    ) {
        if (sheenBrush != null) {
            Column(
                modifier = Modifier.background(sheenBrush),
                content = content
            )
        } else {
            content()
        }
    }
}
