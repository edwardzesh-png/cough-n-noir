package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppStrings
import com.example.core.AutoPenGraph
import com.example.export.ExportFormat
import com.example.tts.TtsStatus
import com.example.ui.AutoPenViewModel
import com.example.ui.components.StudioCard
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    noteId: Long,
    viewModel: AutoPenViewModel,
    strings: AppStrings,
    onBack: () -> Unit,
    onOpenNote: (Long) -> Unit
) {
    val note by viewModel.observeNote(noteId).collectAsStateWithLifecycle(initialValue = null)
    val versions by viewModel.observeVersions(noteId).collectAsStateWithLifecycle(initialValue = emptyList())
    val styles by viewModel.styles.collectAsStateWithLifecycle()
    val ttsState by viewModel.ttsState.collectAsStateWithLifecycle()
    val isAudioPlaying by viewModel.isAudioPlaying.collectAsStateWithLifecycle()
    val playingPath by viewModel.playingAudioPath.collectAsStateWithLifecycle()

    val currentNote = note
    if (currentNote == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Заметка не найдена")
            Spacer(Modifier.height(12.dp))
            Button(onClick = onBack) { Text("Назад") }
        }
        return
    }

    var title by remember(currentNote.id) { mutableStateOf(currentNote.title) }
    var body by remember(currentNote.id) { mutableStateOf(currentNote.processedText) }
    var folder by remember(currentNote.id) { mutableStateOf(currentNote.folder) }
    var tagsCsv by remember(currentNote.id) { mutableStateOf(currentNote.tagsCsv) }
    var activeTab by remember { mutableIntStateOf(0) }

    var showReprocessSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showVoiceEditDialog by remember { mutableStateOf(false) }
    var showSyncDialog by remember { mutableStateOf(false) }

    LaunchedEffect(currentNote.processedText) {
        body = currentNote.processedText
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(currentNote.folder, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.toggleFavorite(currentNote) }) {
                        Icon(
                            if (currentNote.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Избранное"
                        )
                    }
                    IconButton(onClick = { viewModel.togglePinned(currentNote) }) {
                        Icon(
                            Icons.Default.PushPin,
                            contentDescription = "Закрепить",
                            tint = if (currentNote.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { showSyncDialog = true }) {
                        Icon(Icons.Default.CloudUpload, contentDescription = "Отправить в интеграцию")
                    }
                    IconButton(onClick = {
                        viewModel.saveNoteEdit(currentNote, title, body, folder, tagsCsv)
                    }, modifier = Modifier.testTag("editor_save_button")) {
                        Icon(Icons.Default.Save, contentDescription = "Сохранить")
                    }
                    IconButton(onClick = {
                        viewModel.moveToTrash(currentNote.id)
                        onBack()
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Удалить в корзину")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TabRow(selectedTabIndex = activeTab) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text(strings.editorProcessed) })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text(strings.editorOriginal) })
                Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("${strings.editorHistory} (${versions.size})") })
                Tab(selected = activeTab == 3, onClick = { activeTab = 3 }, text = { Text(strings.editorDiff) })
            }

            // Source note links for SuperSummary notes
            if (currentNote.sourceNoteIds.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Источники:", style = MaterialTheme.typography.labelMedium)
                    currentNote.sourceNoteIds.forEach { srcId ->
                        AssistChip(
                            onClick = { onOpenNote(srcId) },
                            label = { Text("Заметка #$srcId") }
                        )
                    }
                }
            }

            // Original Audio Playback & TTS Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val audioPath = currentNote.audioFilePath
                if (!audioPath.isNullOrBlank() && File(audioPath).exists()) {
                    val playingThis = isAudioPlaying && playingPath == audioPath
                    FilledAudioPill(
                        label = if (playingThis) "Стоп аудио" else "Слушать запись",
                        isPlaying = playingThis,
                        onClick = { viewModel.toggleNoteAudioPlayback(audioPath) }
                    )
                }

                OutlinedButton(onClick = {
                    when (ttsState.status) {
                        TtsStatus.IDLE -> viewModel.speakText(body)
                        TtsStatus.SPEAKING -> viewModel.pauseTts()
                        TtsStatus.PAUSED -> viewModel.resumeTts()
                    }
                }) {
                    Icon(
                        when (ttsState.status) {
                            TtsStatus.SPEAKING -> Icons.Default.Pause
                            TtsStatus.PAUSED -> Icons.Default.PlayArrow
                            TtsStatus.IDLE -> Icons.AutoMirrored.Filled.VolumeUp
                        },
                        contentDescription = strings.readAloud
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        when (ttsState.status) {
                            TtsStatus.SPEAKING -> "Пауза TTS"
                            TtsStatus.PAUSED -> "Продолжить TTS"
                            TtsStatus.IDLE -> strings.readAloud
                        }
                    )
                }
                if (ttsState.status != TtsStatus.IDLE) {
                    IconButton(onClick = { viewModel.stopTts() }) {
                        Icon(Icons.Default.Stop, contentDescription = "Остановить TTS")
                    }
                }
                OutlinedButton(onClick = { viewModel.exportTtsAudio(body) }) {
                    Text("TTS → WAV")
                }
            }

            // Tab Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (activeTab) {
                    0 -> {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Заголовок") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = folder,
                                onValueChange = { folder = it },
                                label = { Text("Папка") },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = tagsCsv,
                                onValueChange = { tagsCsv = it },
                                label = { Text("Теги (через запятую)") },
                                modifier = Modifier.weight(1.4f)
                            )
                        }
                        OutlinedTextField(
                            value = body,
                            onValueChange = { body = it },
                            label = { Text("Обработанный текст") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_body_input"),
                            minLines = 10
                        )
                    }
                    1 -> {
                        StudioCard(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = currentNote.originalTranscript.ifBlank { "Исходная транскрипция отсутствует." },
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                    2 -> {
                        val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                        versions.forEach { ver ->
                            StudioCard(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("${ver.styleId} · ${ver.modelUsed}", style = MaterialTheme.typography.labelMedium)
                                        Text(fmt.format(Date(ver.createdAt)), style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(ver.processedText, style = MaterialTheme.typography.bodyMedium, maxLines = 5)
                                    TextButton(onClick = {
                                        body = ver.processedText
                                        activeTab = 0
                                    }) {
                                        Text("Восстановить эту версию")
                                    }
                                }
                            }
                        }
                    }
                    3 -> {
                        Text("Исходная речь", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            Text(currentNote.originalTranscript, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
                        }
                        Text("Обработанный текст", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))) {
                            Text(body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
                        }
                    }
                }
            }

            // Bottom Action Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = { showReprocessSheet = true }, modifier = Modifier.testTag("editor_reprocess_button")) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(strings.reprocess)
                }
                OutlinedButton(onClick = { showVoiceEditDialog = true }, modifier = Modifier.testTag("editor_voice_edit_button")) {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(strings.voiceEdit)
                }
                OutlinedButton(onClick = {
                    viewModel.startRecording(appendToNoteId = currentNote.id)
                    onBack()
                }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(strings.appendDictation)
                }
                OutlinedButton(onClick = { viewModel.copyTextToClipboard(body) }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(strings.copyText)
                }
                OutlinedButton(onClick = { showExportSheet = true }, modifier = Modifier.testTag("editor_export_button")) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(strings.exportShare)
                }
            }
        }
    }

    if (showReprocessSheet) {
        ModalBottomSheet(onDismissRequest = { showReprocessSheet = false }) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Повторная обработка стилем", style = MaterialTheme.typography.titleLarge)
                LazyColumn(modifier = Modifier.height(380.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(styles, key = { it.id }) { style ->
                        Card(
                            onClick = {
                                showReprocessSheet = false
                                viewModel.reprocessNote(currentNote, style.id) { newBody -> body = newBody }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(style.name, style = MaterialTheme.typography.titleMedium)
                                Text(style.systemPrompt, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExportSheet) {
        ModalBottomSheet(onDismissRequest = { showExportSheet = false }) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Экспорт и отправка", style = MaterialTheme.typography.titleLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportFormat.entries.forEach { fmt ->
                        Button(onClick = {
                            showExportSheet = false
                            viewModel.exportAndShare(listOf(currentNote.copy(title = title, processedText = body)), fmt)
                        }) {
                            Text(fmt.label)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showVoiceEditDialog) {
        VoiceEditDialog(
            originalText = body,
            viewModel = viewModel,
            onApply = { updated ->
                val undoBackup = body
                body = updated
                viewModel.saveNoteEdit(currentNote, title, updated, folder, tagsCsv)
                viewModel.postToast("Правка применена (предыдущая версия сохранена в Истории)")
                showVoiceEditDialog = false
            },
            onDismiss = { showVoiceEditDialog = false }
        )
    }

    if (showSyncDialog) {
        AlertDialog(
            onDismissRequest = { showSyncDialog = false },
            title = { Text("Отправить в интеграцию") },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("TELEGRAM", "NOTION", "WEBHOOK", "OBSIDIAN", "GDRIVE", "ZAPIER", "MAKE", "N8N", "TASKER", "MACRODROID")
                        .forEach { target ->
                            AssistChip(
                                onClick = {
                                    viewModel.enqueueSync(currentNote.copy(title = title, processedText = body), target)
                                    showSyncDialog = false
                                },
                                label = { Text(target) }
                            )
                        }
                }
            },
            confirmButton = { TextButton(onClick = { showSyncDialog = false }) { Text("Закрыть") } }
        )
    }
}

@Composable
private fun FilledAudioPill(label: String, isPlaying: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick) {
        Icon(if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = label)
        Spacer(Modifier.width(4.dp))
        Text(label)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceEditDialog(
    originalText: String,
    viewModel: AutoPenViewModel,
    onApply: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var command by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var micListening by remember { mutableStateOf(false) }

    val presets = listOf(
        "Сократи",
        "Переведи на польский",
        "Исправь ошибки",
        "Сделай официальным",
        "Добавь структуру",
        "Перепиши в моём стиле",
        "Сделай техническое задание",
        "Убери последний абзац",
        "Преобразуй в список",
        "Сделай промпт для Claude"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Голосовое редактирование") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.forEach { p ->
                        FilterChip(
                            selected = command == p,
                            onClick = { command = p },
                            label = { Text(p) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = command,
                        onValueChange = { command = it },
                        label = { Text("Команда редактирования") },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        if (!micListening) {
                            micListening = true
                            AutoPenGraph.liveSpeech.start("auto") { spoken ->
                                command = spoken
                            }
                        } else {
                            micListening = false
                            val segs = AutoPenGraph.liveSpeech.stop()
                            if (segs.isNotEmpty()) command = segs.joinToString(" ") { it.text }
                        }
                    }) {
                        Icon(
                            if (micListening) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = "Продиктовать команду"
                        )
                    }
                }

                Button(
                    onClick = {
                        if (command.isBlank()) return@Button
                        scope.launch {
                            loading = true
                            error = null
                            viewModel.requestVoiceEditPreview(originalText, command)
                                .onSuccess { preview = it }
                                .onFailure { error = it.localizedMessage }
                            loading = false
                        }
                    },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (loading) "Генерация..." else "Предпросмотр замены")
                }

                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

                preview?.let { edited ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Предложенный вариант:", style = MaterialTheme.typography.labelMedium)
                            Text(edited, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { preview?.let(onApply) },
                enabled = preview != null
            ) { Text("Заменить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
