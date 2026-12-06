package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.BackdropKind
import com.example.core.DesignStyle
import com.example.core.GemmaBannerVariant
import com.example.core.HomeLayoutMode
import com.example.core.ThemeMode
import com.example.settings.AutoPenSettings
import com.example.ui.theme.LocalStudioTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DynamicThemeBackdropCard(
    title: String,
    settings: AutoPenSettings,
    onOpenThemePicker: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectDesignStyle: (DesignStyle) -> Unit,
    onSelectLayoutMode: (HomeLayoutMode) -> Unit,
    onSelectBackdrop: (BackdropKind) -> Unit,
    onChangeGlassBlurDp: (Float) -> Unit,
    onChangeGlassOpacity: (Float) -> Unit,
    onSelectGemmaBanner: (GemmaBannerVariant) -> Unit,
    onChangeDynamicColor: (Boolean) -> Unit,
    onScrollToTop: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val liquidGlassActive = settings.selectedBackdrop != BackdropKind.NONE
    val tokens = LocalStudioTokens.current

    StudioCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${settings.designStyle.title} · ${settings.selectedBackdrop.labelRu}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onScrollToTop != null) {
                    TextButton(
                        onClick = onScrollToTop,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_top_btn_appearance")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = "Вверх страницы",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("в.верх")
                    }
                }
            }

            // Visual texture & glassmorphism backdrop switcher
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Wallpaper,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Подложка и «жидкое стекло» (Glassmorphism):",
                    style = MaterialTheme.typography.labelMedium
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BackdropKind.entries.forEach { bg ->
                    BackdropTextureTile(
                        backdrop = bg,
                        selected = settings.selectedBackdrop == bg,
                        cornerRadiusDp = tokens.cardCornerRadius.coerceIn(12.dp, 20.dp),
                        onClick = { onSelectBackdrop(bg) }
                    )
                }
            }

            if (liquidGlassActive) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Размытие текстуры (Glassmorphism Blur): ${settings.liquidGlassBlurDp.toInt()} dp",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = settings.liquidGlassBlurDp,
                        onValueChange = onChangeGlassBlurDp,
                        valueRange = 0f..24f,
                        modifier = Modifier.testTag("glass_blur_slider")
                    )

                    Text(
                        text = "Плотность «жидкого стекла»: ${(settings.liquidGlassOpacity * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = settings.liquidGlassOpacity,
                        onValueChange = onChangeGlassOpacity,
                        valueRange = 0.50f..0.92f,
                        modifier = Modifier.testTag("glass_opacity_slider")
                    )
                }
            }

            Text("Режим темы:", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { onSelectThemeMode(mode) },
                        label = { Text(mode.labelRu) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_theme_${mode.id}")
                    )
                }
            }

            Text("Визуальный стиль (Design Variant):", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DesignStyle.entries.forEach { style ->
                    FilterChip(
                        selected = settings.designStyle == style,
                        onClick = { onSelectDesignStyle(style) },
                        label = { Text(style.title) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_style_${style.id}")
                    )
                }
            }

            Text("Макет библиотеки:", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HomeLayoutMode.entries.forEach { layout ->
                    FilterChip(
                        selected = settings.homeLayoutMode == layout,
                        onClick = { onSelectLayoutMode(layout) },
                        label = { Text(layout.labelRu) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Text("Баннер Джеммы в шапке Настроек:", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GemmaBannerVariant.entries.forEach { variant ->
                    FilterChip(
                        selected = settings.selectedGemmaBanner == variant,
                        onClick = { onSelectGemmaBanner(variant) },
                        label = { Text(variant.labelRu) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Динамические цвета Material You",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = settings.dynamicColor,
                    onCheckedChange = onChangeDynamicColor
                )
            }

            Button(
                onClick = onOpenThemePicker,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_open_design_system_button")
            ) {
                Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Дизайн-система 2.0: 4 стиля и 16 палитр")
            }
        }
    }
}

@Composable
private fun BackdropTextureTile(
    backdrop: BackdropKind,
    selected: Boolean,
    cornerRadiusDp: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    val drawableRes = backdropDrawableRes(backdrop)
    val shape = RoundedCornerShape(cornerRadiusDp)

    Surface(
        shape = shape,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        ),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .width(118.dp)
            .height(86.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag("backdrop_chip_${backdrop.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (drawableRes != null) {
                Image(
                    painter = painterResource(id = drawableRes),
                    contentDescription = backdrop.labelRu,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.55f to Color(0x33050811),
                                1.0f to Color(0xCC050811)
                            )
                        )
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surfaceContainerHigh,
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                )
                            )
                        )
                )
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Выбрано",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (drawableRes != null) {
                    Color(0x990A101D)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
            ) {
                Text(
                    text = backdrop.labelRu,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (drawableRes != null) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }
    }
}
