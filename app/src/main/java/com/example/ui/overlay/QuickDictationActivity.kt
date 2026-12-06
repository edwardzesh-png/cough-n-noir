package com.example.ui.overlay

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.AutoPenGraph
import com.example.core.ThemeMode
import com.example.core.configureAppCheck
import com.example.llm.LlmStreamEvent
import com.example.ui.theme.AutoPenTheme
import kotlinx.coroutines.launch

/**
 * Translucent quick voice input & ACTION_PROCESS_TEXT sheet.
 * Provides Creator-Program-compliant system-wide dictation and selected-text voice editing
 * launched from Android's text selection toolbar, Quick Settings Tile, or Home Widget.
 */
class QuickDictationActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AutoPenGraph.init(this)
        configureAppCheck(this, intent)

        val incomingText = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
        val isReadOnly = intent?.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false) ?: false
        val isProcessText = intent?.action == Intent.ACTION_PROCESS_TEXT

        setContent {
            AutoPenTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                QuickDictationSheet(
                    initialSelectedText = incomingText,
                    isProcessText = isProcessText,
                    isReadOnly = isReadOnly,
                    onReturnProcessedText = { text ->
                        val res = Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, text)
                        setResult(Activity.RESULT_OK, res)
                        finish()
                    },
                    onDismiss = { finish() }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickDictationSheet(
    initialSelectedText: String,
    isProcessText: Boolean,
    isReadOnly: Boolean,
    onReturnProcessedText: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isRecording by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var commandText by remember { mutableStateOf("") }
    var resultText by remember { mutableStateOf(initialSelectedText) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var selectedStyleId by remember { mutableStateOf("smart_dictation") }

    val quickCommands = listOf(
        "Сократи",
        "Переведи на польский",
        "Исправь ошибки",
        "Сделай официальным",
        "Добавь структуру",
        "Преобразуй в список",
        "Сделай промпт для Claude"
    )

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isRecording = true
            AutoPenGraph.liveSpeech.start("auto")
        } else {
            errorMsg = "Нет разрешения на микрофон."
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isProcessText) "Cough-n-Noir: Голосовая правка" else "Cough-n-Noir: Быстрая диктовка",
                        style = MaterialTheme.typography.titleMedium
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Закрыть")
                    }
                }

                if (isProcessText && initialSelectedText.isNotBlank()) {
                    Text(
                        text = "Выделенный фрагмент (${initialSelectedText.length} симв.)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickCommands.forEach { cmd ->
                            FilterChip(
                                selected = commandText == cmd,
                                onClick = {
                                    commandText = cmd
                                    scope.launch {
                                        isProcessing = true
                                        errorMsg = null
                                        runCatching {
                                            val (out, _) = AutoPenGraph.notesRepository.voiceEditText(
                                                initialSelectedText,
                                                cmd
                                            )
                                            resultText = out
                                        }.onFailure { errorMsg = it.localizedMessage }
                                        isProcessing = false
                                    }
                                },
                                label = { Text(cmd) }
                            )
                        }
                    }
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "smart_dictation" to "Умная диктовка",
                            "telegram_message" to "Telegram",
                            "business_letter" to "Деловое письмо",
                            "task_list" to "Задачи",
                            "translation" to "Перевод"
                        ).forEach { (id, label) ->
                            FilterChip(
                                selected = selectedStyleId == id,
                                onClick = { selectedStyleId = id },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        if (!isRecording) {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                isRecording = true
                                errorMsg = null
                                AutoPenGraph.liveSpeech.start("auto")
                            } else {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        } else {
                            isRecording = false
                            val segments = AutoPenGraph.liveSpeech.stop()
                            val spoken = segments.joinToString(" ") { it.text }.trim()
                            if (spoken.isNotBlank()) {
                                scope.launch {
                                    isProcessing = true
                                    errorMsg = null
                                    runCatching {
                                        if (isProcessText && initialSelectedText.isNotBlank()) {
                                            commandText = spoken
                                            val (out, _) = AutoPenGraph.notesRepository.voiceEditText(
                                                initialSelectedText,
                                                spoken
                                            )
                                            resultText = out
                                        } else {
                                            AutoPenGraph.notesRepository.processTranscriptStream(
                                                spoken,
                                                selectedStyleId
                                            ).collect { evt ->
                                                when (evt) {
                                                    is LlmStreamEvent.Delta -> resultText = evt.accumulatedText
                                                    is LlmStreamEvent.Completed -> resultText = evt.fullText
                                                }
                                            }
                                        }
                                    }.onFailure { errorMsg = it.localizedMessage }
                                    isProcessing = false
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_dictate_mic_btn")
                ) {
                    Icon(
                        imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                    Text(
                        if (isRecording) "Остановить и обработать"
                        else if (isProcessText) "Продиктовать команду правки"
                        else "Начать диктовку"
                    )
                }

                if (isProcessing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator()
                        Text("Обработка нейросетью...", style = MaterialTheme.typography.bodySmall)
                    }
                }

                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                OutlinedTextField(
                    value = resultText,
                    onValueChange = { resultText = it },
                    label = { Text("Предпросмотр результата") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 7
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isProcessText && !isReadOnly) {
                        Button(
                            onClick = { onReturnProcessedText(resultText) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Заменить")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Cough-n-Noir", resultText))
                            Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null)
                        Spacer(modifier = Modifier.padding(horizontal = 2.dp))
                        Text("Копия")
                    }
                    OutlinedButton(
                        onClick = {
                            if (resultText.isNotBlank()) {
                                scope.launch {
                                    AutoPenGraph.notesRepository.createNoteFromDictation(
                                        rawTranscript = initialSelectedText.ifBlank { resultText },
                                        processedText = resultText,
                                        audioFilePath = null,
                                        durationMs = 0L,
                                        segments = emptyList(),
                                        styleId = selectedStyleId,
                                        sourceLanguage = "auto",
                                        targetLanguage = "ru-RU",
                                        modelUsed = "quick_sheet",
                                        providerId = "quick_sheet"
                                    )
                                    Toast.makeText(context, "Сохранено в Cough-n-Noir", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(modifier = Modifier.padding(horizontal = 2.dp))
                        Text("В заметки")
                    }
                }
            }
        }
    }
}
