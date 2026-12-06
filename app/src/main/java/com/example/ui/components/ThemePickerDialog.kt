package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.BackdropKind
import com.example.core.DesignStyle
import com.example.core.HomeLayoutMode
import com.example.core.ThemeMode
import com.example.settings.AutoPenSettings
import com.example.ui.theme.ChromePalette
import com.example.ui.theme.ChromePalettes
import com.example.ui.theme.LocalStudioTokens
import com.example.ui.theme.baseSchemeFor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemePickerDialog(
    settings: AutoPenSettings,
    onSelectDesignStyle: (DesignStyle) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectChromePalette: (String?) -> Unit,
    onSelectBackdrop: (BackdropKind) -> Unit,
    onChangeGlassOpacity: (Float) -> Unit,
    onChangeGlassBlurDp: (Float) -> Unit = {},
    onSelectLayoutMode: (HomeLayoutMode) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalStudioTokens.current
    val activePalette = ChromePalettes.byId(settings.chromePaletteId)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(tokens.cardCornerRadius.coerceAtLeast(16.dp)),
            color = MaterialTheme.colorScheme.surface,
            border = liquidGlassCardBorder(active = tokens.glassmorphismActive),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 20.dp)
                .testTag("theme_picker_dialog")
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Default.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text("Дизайн-система 2.0", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${settings.designStyle.title} • R:${settings.designStyle.cardRadiusDp.toInt()}dp · B:${settings.designStyle.borderWidthDp}dp",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Закрыть")
                    }
                }

                Spacer(Modifier.height(10.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .testTag("theme_picker_list")
                ) {
                    // Live Hero Preview Card
                    item {
                        StudioCard(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(
                                alpha = if (tokens.glassmorphismActive) 0.78f else 1f
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(tokens.chipCornerRadius),
                                        color = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ) {
                                        Text(
                                            text = settings.designStyle.badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Text(
                                        text = activePalette?.title ?: "Акцент стиля",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    text = "Coagh-n-Noir · Предпросмотр токенов",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Стекло: ${settings.selectedBackdrop.labelRu} · Макет: ${settings.homeLayoutMode.labelRu}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }

                    // Mode (Dark / Light / System)
                    item {
                        Text("Режим темы", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onSelectThemeMode(mode) },
                                    label = { Text(mode.labelRu) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("theme_mode_${mode.id}")
                                )
                            }
                        }
                    }

                    // 4 Design Variants
                    item {
                        Text("1. Визуальное направление (4 стиля)", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DesignStyle.entries.forEach { style ->
                                val selected = settings.designStyle == style
                                val previewScheme = baseSchemeFor(style, tokens.isDark)
                                Card(
                                    shape = RoundedCornerShape(style.cardRadiusDp.dp),
                                    border = BorderStroke(
                                        width = if (selected) 2.dp else style.borderWidthDp.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                    ),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh
                                        else MaterialTheme.colorScheme.surfaceContainer
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(style.cardRadiusDp.dp))
                                        .clickable { onSelectDesignStyle(style) }
                                        .testTag("design_style_${style.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                style.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                "R:${style.cardRadiusDp.toInt()}dp · B:${style.borderWidthDp}dp",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Text(
                                            style.descRu,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf(
                                                previewScheme.primary,
                                                previewScheme.secondary,
                                                previewScheme.tertiary,
                                                previewScheme.background,
                                                previewScheme.surface,
                                                previewScheme.outline
                                            ).forEach { swatchColor ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(swatchColor)
                                                        .border(
                                                            1.dp,
                                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                                            RoundedCornerShape(6.dp)
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 16 Split Chrome Palettes
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("2. Цветовая схема (16 палитр)", style = MaterialTheme.typography.titleMedium)
                            if (settings.chromePaletteId != null) {
                                OutlinedButton(
                                    onClick = { onSelectChromePalette(null) },
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("К стилю")
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ChromePalettes.all.forEach { palette ->
                                ChromePaletteChip(
                                    palette = palette,
                                    selected = settings.chromePaletteId == palette.id,
                                    chipRadius = tokens.chipCornerRadius,
                                    onClick = { onSelectChromePalette(palette.id) }
                                )
                            }
                        }
                    }

                    // 3 Texture Backdrops + Glassmorphism Opacity
                    item {
                        Text("3. Текстурная подложка и Glassmorphism", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BackdropKind.entries.forEach { bg ->
                                FilterChip(
                                    selected = settings.selectedBackdrop == bg,
                                    onClick = { onSelectBackdrop(bg) },
                                    label = { Text(bg.labelRu) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("picker_backdrop_${bg.id}")
                                )
                            }
                        }
                        if (settings.selectedBackdrop != BackdropKind.NONE) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Размытие текстуры (Blur): ${settings.liquidGlassBlurDp.toInt()} dp",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Slider(
                                value = settings.liquidGlassBlurDp,
                                onValueChange = onChangeGlassBlurDp,
                                valueRange = 0f..24f,
                                modifier = Modifier.testTag("picker_glass_blur_slider")
                            )
                            Text(
                                "Плотность матового стекла: ${(settings.liquidGlassOpacity * 100).toInt()}%",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Slider(
                                value = settings.liquidGlassOpacity,
                                onValueChange = onChangeGlassOpacity,
                                valueRange = 0.50f..0.92f
                            )
                        }
                    }

                    // 3 Library / Workspace Layouts
                    item {
                        Text("4. Макет библиотеки заметок", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HomeLayoutMode.entries.forEach { layout ->
                                FilterChip(
                                    selected = settings.homeLayoutMode == layout,
                                    onClick = { onSelectLayoutMode(layout) },
                                    label = { Text(layout.labelRu) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("layout_mode_${layout.id}")
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Готово")
                }
            }
        }
    }
}

@Composable
private fun ChromePaletteChip(
    palette: ChromePalette,
    selected: Boolean,
    chipRadius: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(chipRadius),
        color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh
        else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(chipRadius))
            .clickable(onClick = onClick)
            .testTag("chrome_palette_${palette.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                SplitChromeCircle(
                    topHalf = palette.topHalfColor,
                    bottomLeft = palette.bottomLeftColor,
                    bottomRight = palette.bottomRightColor,
                    borderColor = MaterialTheme.colorScheme.outline
                )
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
            Text(
                text = palette.title,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SplitChromeCircle(
    topHalf: Color,
    bottomLeft: Color,
    bottomRight: Color,
    borderColor: Color,
    modifier: Modifier = Modifier.size(28.dp)
) {
    Canvas(
        modifier = modifier
            .clip(CircleShape)
            .border(1.dp, borderColor.copy(alpha = 0.65f), CircleShape)
    ) {
        val w = size.width
        val h = size.height
        drawRect(color = topHalf, topLeft = Offset.Zero, size = Size(w, h / 2f))
        drawRect(color = bottomLeft, topLeft = Offset(0f, h / 2f), size = Size(w / 2f, h / 2f))
        drawRect(color = bottomRight, topLeft = Offset(w / 2f, h / 2f), size = Size(w / 2f, h / 2f))
    }
}
