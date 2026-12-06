package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.audio.RecordingState
import com.example.core.AppStrings
import com.example.core.AutoPenGraph
import com.example.core.OperationMode
import com.example.core.OutputFormat
import com.example.core.ProcessingLevel
import com.example.core.SpeechLanguage
import com.example.database.NoteEntity
import com.example.ui.AiRunState
import com.example.ui.AutoPenViewModel
import com.example.ui.components.StudioCard
import com.example.ui.components.liquidGlassCardBorder
import com.example.ui.overlay.QuickDictationActivity
import com.example.ui.theme.LocalStudioTokens
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    viewModel: AutoPenViewModel,
    strings: AppStrings,
    onOpenThemePicker: () -> Unit = {},
    onOpenNote: (Long) -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val notes by viewModel.activeNotes.collectAsStateWithLifecycle()
    val styles by viewModel.styles.collectAsStateWithLifecycle()
    val recState by viewModel.recordingState.collectAsStateWithLifecycle()
    val waveform by viewModel.waveformHistory.collectAsStateWithLifecycle()
    val elapsedMs by viewModel.elapsedMs.collectAsStateWithLifecycle()
    val liveTranscript by viewModel.liveTranscript.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val recoveryDraft by viewModel.recoveryDraft.collectAsStateWithLifecycle()

    var showStyleSheet by remember { mutableStateOf(false) }
    var showVoiceCommandsSheet by remember { mutableStateOf(false) }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val micOk = perms[Manifest.permission.RECORD_AUDIO] == true
        if (micOk) {
            viewModel.startRecording()
        } else {
            viewModel.postToast("Для записи голоса требуется разрешение на микрофон.")
        }
    }

    val mediaImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importAudioOrVideo(uri, onOpenNote)
        }
    }

    val startMicWithChecks: () -> Unit = {
        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            viewModel.startRecording()
        } else {
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(Manifest.permission.BLUETOOTH_CONNECT)
                }
            }.toTypedArray()
            micPermLauncher.launch(perms)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + AI Provider Status Pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Coagh-n-Noir",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Vnutryanka edition · ${strings.studioSubtitle}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val tokens = LocalStudioTokens.current
                    Surface(
                        shape = RoundedCornerShape(tokens.chipCornerRadius),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = liquidGlassCardBorder(tokens.glassmorphismActive)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = if (settings.operationMode == OperationMode.LOCAL_ONLY)
                                    MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = when (settings.operationMode) {
                                    OperationMode.LOCAL_ONLY -> "Офлайн"
                                    OperationMode.HYBRID -> "Гибрид · ${settings.primaryLlm.displayName.take(12)}"
                                    OperationMode.CLOUD -> settings.primaryLlm.displayName.take(15)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(tokens.chipCornerRadius),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = liquidGlassCardBorder(tokens.glassmorphismActive),
                        onClick = onOpenThemePicker,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("open_theme_picker_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = "Оформление и палитры",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Crash Recovery Banner
        if (recoveryDraft != null && recState == RecordingState.IDLE) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f)
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Text(strings.recoverDraftPrompt, style = MaterialTheme.typography.bodyMedium)
                        }
                        Row {
                            TextButton(onClick = { viewModel.discardRecoveryDraft() }) {
                                Text(strings.discardAction)
                            }
                            Button(onClick = { viewModel.recoverInterruptedDraft(onOpenNote) }) {
                                Text(strings.recoverAction)
                            }
                        }
                    }
                }
            }
        }

        // Hero Voice Studio Card
        item {
            StudioCard(
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_voice_studio_banner_1796506259891),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .alpha(0.22f)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Timer & Status
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (recState) {
                                    RecordingState.IDLE -> strings.tapToRecord
                                    RecordingState.RECORDING -> strings.recordingLive
                                    RecordingState.PAUSED -> strings.recordingPaused
                                    RecordingState.INTERRUPTED -> "Пауза (звонок)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (recState == RecordingState.RECORDING)
                                    MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = formatTimer(elapsedMs),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        // Real-time Waveform Canvas
                        WaveformVisualizer(
                            samples = waveform,
                            isActive = recState == RecordingState.RECORDING,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                        )

                        // Big Studio Microphone Button + Pause/Stop Controls
                        val pulseTransition = rememberInfiniteTransition(label = "micPulse")
                        val pulseScale by pulseTransition.animateFloat(
                            initialValue = 1f,
                            targetValue = if (recState == RecordingState.RECORDING) 1.08f else 1f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(750),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "pulse"
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            if (recState != RecordingState.IDLE) {
                                FilledTonalButton(
                                    onClick = {
                                        if (recState == RecordingState.RECORDING) viewModel.pauseRecording()
                                        else viewModel.resumeRecording()
                                    },
                                    modifier = Modifier
                                        .size(56.dp)
                                        .testTag("pause_resume_button"),
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Icon(
                                        imageVector = if (recState == RecordingState.RECORDING)
                                            Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = if (recState == RecordingState.RECORDING) strings.pause else strings.resume
                                    )
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                shadowElevation = 10.dp,
                                color = if (recState == RecordingState.IDLE)
                                    MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .size(84.dp)
                                    .scale(pulseScale)
                                    .clip(CircleShape)
                                    .testTag("record_main_button")
                                    .clickable {
                                        if (recState == RecordingState.IDLE) {
                                            startMicWithChecks()
                                        } else {
                                            viewModel.stopAndProcessRecording(onOpenNote)
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (recState == RecordingState.IDLE)
                                            Icons.Default.Mic else Icons.Default.Stop,
                                        contentDescription = if (recState == RecordingState.IDLE)
                                            strings.tapToRecord else strings.stopAndProcess,
                                        tint = if (recState == RecordingState.IDLE)
                                            MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }

                            if (recState != RecordingState.IDLE) {
                                FilledTonalButton(
                                    onClick = { viewModel.stopAndProcessRecording(onOpenNote) },
                                    modifier = Modifier
                                        .size(56.dp)
                                        .testTag("finish_recording_button"),
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = strings.stopAndProcess)
                                }
                            }
                        }

                        AnimatedVisibility(visible = liveTranscript.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = liveTranscript,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(12.dp),
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // AI Processing / Streaming / Error Banner
        when (val st = aiState) {
            is AiRunState.Processing -> item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                            Text(st.status, style = MaterialTheme.typography.titleMedium)
                        }
                        if (st.streamedPreview.isNotBlank()) {
                            Text(
                                text = st.streamedPreview,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            is AiRunState.Error -> item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(st.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        if (!st.preservedTranscript.isNullOrBlank()) {
                            Text("Сохранённый оригинал: ${st.preservedTranscript}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            else -> {}
        }

        // Quick Controls: Style, Languages (Speech -> Result), Processing Level, Output Format
        item {
            StudioCard(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val activeStyle = styles.firstOrNull { it.id == settings.selectedStyleId }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.styleLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(activeStyle?.name ?: "Умная диктовка", style = MaterialTheme.typography.titleMedium)
                        }
                        FilledTonalButton(
                            onClick = { showStyleSheet = true },
                            modifier = Modifier.testTag("select_style_button")
                        ) {
                            Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Выбрать (${styles.size})")
                        }
                    }

                    // Speech Language -> Output Language
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${strings.speechLangLabel}:", style = MaterialTheme.typography.labelMedium)
                        SpeechLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.sourceLanguage == lang,
                                onClick = { viewModel.setSourceLanguage(lang) },
                                label = { Text(lang.shortCode) }
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("${strings.outputLangLabel}:", style = MaterialTheme.typography.labelMedium)
                        SpeechLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.targetLanguage == lang,
                                onClick = { viewModel.setTargetLanguage(lang) },
                                label = { Text(lang.shortCode) }
                            )
                        }
                    }

                    // 3 Processing Levels
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val levels = listOf(
                            ProcessingLevel.MINIMAL to strings.levelMinimal,
                            ProcessingLevel.BALANCED to strings.levelBalanced,
                            ProcessingLevel.MAXIMUM to strings.levelMaximum
                        )
                        levels.forEachIndexed { idx, (lvl, title) ->
                            SegmentedButton(
                                selected = settings.processingLevel == lvl,
                                onClick = { viewModel.setProcessingLevel(lvl) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = levels.size)
                            ) {
                                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    // Markdown vs Plain + Quick Tools Row
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = settings.outputFormat == OutputFormat.MARKDOWN,
                            onClick = {
                                viewModel.setOutputFormat(
                                    if (settings.outputFormat == OutputFormat.MARKDOWN)
                                        OutputFormat.PLAIN_TEXT else OutputFormat.MARKDOWN
                                )
                            },
                            label = { Text(if (settings.outputFormat == OutputFormat.MARKDOWN) "Markdown" else "Plain Text") }
                        )
                        AssistChip(
                            onClick = { mediaImportLauncher.launch(arrayOf("audio/*", "video/*")) },
                            leadingIcon = { Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            label = { Text(strings.importAudioVideo) },
                            modifier = Modifier.testTag("import_audio_button")
                        )
                        AssistChip(
                            onClick = { showVoiceCommandsSheet = true },
                            leadingIcon = { Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            label = { Text(strings.voiceCommandsMode) },
                            modifier = Modifier.testTag("voice_commands_button")
                        )
                        AssistChip(
                            onClick = {
                                context.startActivity(Intent(context, QuickDictationActivity::class.java))
                            },
                            leadingIcon = { Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            label = { Text(strings.quickOverlay) },
                            modifier = Modifier.testTag("quick_overlay_button")
                        )
                    }
                }
            }
        }

        // Recent Notes Section
        item {
            Text(
                text = strings.recentNotes,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (notes.isEmpty()) {
            item {
                StudioCard(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Translate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(strings.noNotesTitle, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = strings.noNotesSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(notes.take(8), key = { it.id }) { note ->
                NotePreviewCard(note = note, onClick = { onOpenNote(note.id) })
            }
        }
    }

    if (showStyleSheet) {
        ModalBottomSheet(onDismissRequest = { showStyleSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Библиотека стилей (${styles.size})", style = MaterialTheme.typography.titleLarge)
                LazyColumn(
                    modifier = Modifier.height(420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(styles, key = { it.id }) { style ->
                        val selected = style.id == settings.selectedStyleId
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setSelectedStyle(style.id)
                                    showStyleSheet = false
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(style.name, style = MaterialTheme.typography.titleMedium)
                                    Text(style.category, style = MaterialTheme.typography.labelSmall)
                                }
                                Text(
                                    style.systemPrompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showVoiceCommandsSheet) {
        VoiceCommandsSheet(
            viewModel = viewModel,
            onDismiss = { showVoiceCommandsSheet = false }
        )
    }
}

@Composable
fun NotePreviewCard(note: NoteEntity, onClick: () -> Unit) {
    StudioCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("note_card_${note.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = note.folder,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = note.processedText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${note.styleId} · ${note.modelUsed}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (note.durationMs > 0L) {
                    Text(
                        text = formatTimer(note.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }
}

@Composable
private fun WaveformVisualizer(
    samples: List<Float>,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    Canvas(modifier = modifier) {
        val count = samples.size.coerceAtLeast(1)
        val gap = 4.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
        val brush = Brush.verticalGradient(listOf(primary, secondary))
        samples.forEachIndexed { idx, amp ->
            val clamped = amp.coerceIn(0.05f, 1f)
            val barH = size.height * clamped
            val x = idx * (barWidth + gap)
            val y = (size.height - barH) / 2f
            drawRoundRect(
                brush = if (isActive) brush else Brush.verticalGradient(listOf(muted, muted)),
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun VoiceCommandsSheet(
    viewModel: AutoPenViewModel,
    onDismiss: () -> Unit
) {
    val draft by viewModel.voiceCommandDraft.collectAsStateWithLifecycle()
    val pendingClear by viewModel.pendingClearConfirm.collectAsStateWithLifecycle()
    var listening by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Голосовые команды (локально, без ИИ)", style = MaterialTheme.typography.titleLarge)
            Text(
                "Команды: Новый абзац · Новая строка · Поставь точку · Поставь запятую · Удали последнее слово · Отмени изменение · Выдели всё · Скопируй текст · Сохрани заметку · Очисти поле",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = draft,
                onValueChange = { viewModel.updateVoiceCommandDraft(it) },
                label = { Text("Текст под управлением голоса") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
                maxLines = 7
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (!listening) {
                            listening = true
                            AutoPenGraph.liveSpeech.start("auto") { utterance ->
                                viewModel.executeLocalVoiceCommandUtterance(utterance)
                            }
                        } else {
                            listening = false
                            AutoPenGraph.liveSpeech.stop()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (listening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(if (listening) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (listening) "Стоп" else "Слушать команды")
                }
                OutlinedButton(onClick = { viewModel.executeLocalVoiceCommandUtterance("сохрани заметку") }) {
                    Text("Сохранить")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "новый абзац",
                    "новая строка",
                    "поставь точку",
                    "поставь запятую",
                    "удали последнее слово",
                    "отмени изменение",
                    "скопируй текст",
                    "очисти поле"
                ).forEach { cmd ->
                    AssistChip(
                        onClick = { viewModel.executeLocalVoiceCommandUtterance(cmd) },
                        label = { Text(cmd) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (pendingClear) {
        AlertDialog(
            onDismissRequest = { viewModel.confirmClearVoiceCommandDraft(false) },
            title = { Text("Очистить поле?") },
            text = { Text("Подтвердите удаление текста из поля голосовых команд.") },
            confirmButton = {
                Button(onClick = { viewModel.confirmClearVoiceCommandDraft(true) }) { Text("Очистить") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.confirmClearVoiceCommandDraft(false) }) { Text("Отмена") }
            }
        )
    }
}

fun formatTimer(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}
