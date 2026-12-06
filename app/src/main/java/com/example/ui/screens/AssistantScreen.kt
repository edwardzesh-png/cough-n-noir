package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppStrings
import com.example.ui.AiRunState
import com.example.ui.AutoPenViewModel
import com.example.ui.components.StudioCard

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AssistantScreen(
    viewModel: AutoPenViewModel,
    strings: AppStrings,
    onOpenNote: (Long) -> Unit
) {
    val messages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val notes by viewModel.activeNotes.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()

    var input by remember { mutableStateOf("") }
    var selectedNoteIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showContextPicker by remember { mutableStateOf(false) }

    val quickPrompts = listOf(
        "Какие задачи остались незавершёнными?",
        "Найди все мои идеи по Android-приложениям",
        "Составь план на основе последних десяти заметок",
        "Что я обещал сделать вчера?"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(strings.assistantTitle, style = MaterialTheme.typography.titleLarge)
                Text(
                    "Модель: ${settings.primaryLlm.displayName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row {
                FilledTonalButton(
                    onClick = { showContextPicker = true },
                    modifier = Modifier.testTag("assistant_context_button")
                ) {
                    Icon(Icons.Default.FilterList, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (selectedNoteIds.isEmpty()) "Авто-RAG" else "${selectedNoteIds.size} зам.")
                }
                IconButton(onClick = { viewModel.clearAssistantChat() }) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Очистить чат")
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            quickPrompts.forEach { q ->
                AssistChip(
                    onClick = { viewModel.askAssistant(q, selectedNoteIds.toList()) },
                    label = { Text(q) }
                )
            }
        }

        if (aiState is AiRunState.Processing) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator()
                Text((aiState as AiRunState.Processing).status, style = MaterialTheme.typography.bodySmall)
            }
        } else if (aiState is AiRunState.Error) {
            Text(
                (aiState as AiRunState.Error).message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    StudioCard(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Локальный RAG по вашей библиотеке", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Задавайте вопросы по всем заметкам или выберите конкретные записи для контекста. Ответы содержат ссылки на источники.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                StudioCard(
                    containerColor = if (isUser) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isUser) "Вы" else "AutoPen · ${msg.modelUsed}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                        if (!isUser && msg.citedNoteIds.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                msg.citedNoteIds.forEach { noteId ->
                                    val noteTitle = notes.firstOrNull { it.id == noteId }?.title ?: "#$noteId"
                                    AssistChip(
                                        onClick = { onOpenNote(noteId) },
                                        leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                                        label = { Text(noteTitle.take(24)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text(strings.assistantHint) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("assistant_input_field"),
                maxLines = 3
            )
            Button(
                onClick = {
                    val q = input.trim()
                    if (q.isNotEmpty()) {
                        input = ""
                        viewModel.askAssistant(q, selectedNoteIds.toList())
                    }
                },
                modifier = Modifier.testTag("assistant_send_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = strings.send)
            }
        }
    }

    if (showContextPicker) {
        ModalBottomSheet(onDismissRequest = { showContextPicker = false }) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${strings.selectContextNotes} (${notes.size})", style = MaterialTheme.typography.titleLarge)
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    items(notes, key = { it.id }) { n ->
                        val checked = n.id in selectedNoteIds
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedNoteIds = if (checked) selectedNoteIds - n.id else selectedNoteIds + n.id
                                }
                            )
                            Text(n.title, modifier = Modifier.weight(1f))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { selectedNoteIds = emptySet() }, modifier = Modifier.weight(1f)) {
                        Text("Авто-поиск")
                    }
                    Button(onClick = { showContextPicker = false }, modifier = Modifier.weight(1f)) {
                        Text("Готово")
                    }
                }
            }
        }
    }
}
