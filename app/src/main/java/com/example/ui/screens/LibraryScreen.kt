package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cloud.CloudSyncUiState
import com.example.cloud.VaultStatus
import com.example.core.AppStrings
import com.example.core.HomeLayoutMode
import com.example.database.NoteEntity
import com.example.notes.SuperSummaryMode
import com.example.ui.AutoPenViewModel
import com.example.ui.components.StudioCard
import com.example.ui.theme.LocalStudioTokens

private enum class LibraryTab { ALL, FAVORITES, ARCHIVE, TRASH }
private enum class SortBy { UPDATED_DESC, UPDATED_ASC, TITLE_ASC }

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: AutoPenViewModel,
    strings: AppStrings,
    cloudSyncState: CloudSyncUiState? = null,
    isSignedIn: Boolean = false,
    onOpenCloudSettings: () -> Unit = {},
    onOpenNote: (Long) -> Unit
) {
    val activeNotes by viewModel.activeNotes.collectAsStateWithLifecycle()
    val archivedNotes by viewModel.archivedNotes.collectAsStateWithLifecycle()
    val trashedNotes by viewModel.trashedNotes.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tokens = LocalStudioTokens.current

    var currentTab by remember { mutableStateOf(LibraryTab.ALL) }
    var query by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var sortBy by remember { mutableStateOf(SortBy.UPDATED_DESC) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showSuperSummarySheet by remember { mutableStateOf(false) }
    var showNewNoteDialog by remember { mutableStateOf(false) }

    val baseList = when (currentTab) {
        LibraryTab.ALL -> activeNotes
        LibraryTab.FAVORITES -> activeNotes.filter { it.isFavorite }
        LibraryTab.ARCHIVE -> archivedNotes
        LibraryTab.TRASH -> trashedNotes
    }

    val folders = remember(activeNotes) { activeNotes.map { it.folder }.distinct().sorted() }
    val tags = remember(activeNotes) { activeNotes.flatMap { it.tags }.distinct().sorted() }

    val filtered = remember(baseList, query, selectedFolder, selectedTag, sortBy) {
        val q = query.trim().lowercase()
        val list = baseList.filter { n ->
            val matchQ = q.isEmpty() ||
                n.title.lowercase().contains(q) ||
                n.processedText.lowercase().contains(q) ||
                n.originalTranscript.lowercase().contains(q) ||
                n.tagsCsv.lowercase().contains(q)
            val matchFolder = selectedFolder == null || n.folder == selectedFolder
            val matchTag = selectedTag == null || selectedTag in n.tags
            matchQ && matchFolder && matchTag
        }
        when (sortBy) {
            SortBy.UPDATED_DESC -> list.sortedWith(compareByDescending<com.example.database.NoteEntity> { it.isPinned }.thenByDescending { it.updatedAt })
            SortBy.UPDATED_ASC -> list.sortedBy { it.updatedAt }
            SortBy.TITLE_ASC -> list.sortedBy { it.title.lowercase() }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewNoteDialog = true },
                modifier = Modifier.testTag("new_text_note_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Создать текстовую заметку")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(strings.searchNotesHint) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("library_search_input")
                )
                val cloudLabel = when {
                    !isSignedIn -> "Облако"
                    cloudSyncState?.vaultStatus != VaultStatus.UNLOCKED -> "Ключ"
                    cloudSyncState.isSyncing -> "Синхр..."
                    cloudSyncState.pendingLocalCount > 0 -> "E2EE · ${cloudSyncState.pendingLocalCount}"
                    else -> "E2EE"
                }
                val cloudIcon = when {
                    !isSignedIn -> Icons.Default.CloudOff
                    cloudSyncState?.vaultStatus == VaultStatus.UNLOCKED -> Icons.Default.CloudDone
                    else -> Icons.Default.Lock
                }
                AssistChip(
                    onClick = onOpenCloudSettings,
                    leadingIcon = { Icon(cloudIcon, contentDescription = null) },
                    label = { Text(cloudLabel) },
                    modifier = Modifier.testTag("library_cloud_pill")
                )
            }

            // Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(selected = currentTab == LibraryTab.ALL, onClick = { currentTab = LibraryTab.ALL }, label = { Text("${strings.allNotes} (${activeNotes.size})") })
                FilterChip(selected = currentTab == LibraryTab.FAVORITES, onClick = { currentTab = LibraryTab.FAVORITES }, label = { Text(strings.favorites) })
                FilterChip(selected = currentTab == LibraryTab.ARCHIVE, onClick = { currentTab = LibraryTab.ARCHIVE }, label = { Text(strings.archive) })
                FilterChip(selected = currentTab == LibraryTab.TRASH, onClick = { currentTab = LibraryTab.TRASH }, label = { Text("${strings.trash} (${trashedNotes.size})") })
            }

            // Folders & Sort
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = selectedFolder == null,
                    onClick = { selectedFolder = null },
                    label = { Text("Все папки") }
                )
                folders.forEach { folder ->
                    FilterChip(
                        selected = selectedFolder == folder,
                        onClick = { selectedFolder = if (selectedFolder == folder) null else folder },
                        label = { Text(folder) }
                    )
                }
                tags.forEach { tag ->
                    FilterChip(
                        selected = selectedTag == tag,
                        onClick = { selectedTag = if (selectedTag == tag) null else tag },
                        label = { Text("#$tag") }
                    )
                }
                HomeLayoutMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.homeLayoutMode == mode,
                        onClick = { viewModel.setHomeLayoutMode(mode) },
                        label = { Text(mode.labelRu) }
                    )
                }
                OutlinedButton(
                    onClick = {
                        sortBy = when (sortBy) {
                            SortBy.UPDATED_DESC -> SortBy.UPDATED_ASC
                            SortBy.UPDATED_ASC -> SortBy.TITLE_ASC
                            SortBy.TITLE_ASC -> SortBy.UPDATED_DESC
                        }
                    }
                ) {
                    Text(
                        when (sortBy) {
                            SortBy.UPDATED_DESC -> "Новые"
                            SortBy.UPDATED_ASC -> "Старые"
                            SortBy.TITLE_ASC -> "А–Я"
                        }
                    )
                }
            }

            // Bulk Selection Bar + SuperSummary Trigger
            if (selectedIds.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Выбрано: ${selectedIds.size}", style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = { showSuperSummarySheet = true },
                                modifier = Modifier.testTag("open_supersummary_button")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(strings.superSummary)
                            }
                            IconButton(onClick = {
                                selectedIds.forEach { viewModel.setArchived(it, true) }
                                selectedIds = emptySet()
                            }) {
                                Icon(Icons.Default.Archive, contentDescription = "В архив")
                            }
                            IconButton(onClick = {
                                selectedIds.forEach { viewModel.moveToTrash(it) }
                                selectedIds = emptySet()
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "В корзину")
                            }
                            IconButton(onClick = { selectedIds = emptySet() }) {
                                Icon(Icons.Default.SelectAll, contentDescription = "Снять выделение")
                            }
                        }
                    }
                }
            } else if (currentTab == LibraryTab.TRASH && trashedNotes.isNotEmpty()) {
                OutlinedButton(onClick = { viewModel.emptyTrash() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Очистить корзину")
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (settings.homeLayoutMode) {
                    HomeLayoutMode.BENTO -> {
                        if (filtered.isNotEmpty() && selectedIds.isEmpty()) {
                            val heroNote = filtered.first()
                            item(key = "bento_hero_${heroNote.id}") {
                                StudioCard(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(
                                        alpha = if (tokens.glassmorphismActive) 0.78f else 1f
                                    ),
                                    onClick = { onOpenNote(heroNote.id) },
                                    modifier = Modifier.fillMaxWidth()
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
                                                text = "BENTO ФОКУС · ${heroNote.folder}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "${filtered.size} зам.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                        Text(
                                            text = (if (heroNote.isPinned) "📌 " else "") + heroNote.title,
                                            style = MaterialTheme.typography.titleLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = heroNote.processedText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }
                        }
                        val restNotes = if (filtered.isNotEmpty() && selectedIds.isEmpty()) filtered.drop(1) else filtered
                        items(restNotes, key = { it.id }) { note ->
                            LibraryNoteListItem(
                                note = note,
                                isChecked = note.id in selectedIds,
                                selectionMode = selectedIds.isNotEmpty(),
                                isTrash = currentTab == LibraryTab.TRASH,
                                onToggleCheck = {
                                    selectedIds = if (note.id in selectedIds) selectedIds - note.id else selectedIds + note.id
                                },
                                onOpen = { onOpenNote(note.id) },
                                onRestore = { viewModel.restoreFromTrash(note.id) },
                                onDeleteForever = { viewModel.deletePermanently(note.id) }
                            )
                        }
                    }

                    HomeLayoutMode.SEARCH_GRID -> {
                        val rows = filtered.chunked(2)
                        items(rows, key = { row -> row.joinToString("_") { it.id.toString() } }) { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { note ->
                                    val isChecked = note.id in selectedIds
                                    StudioCard(
                                        containerColor = if (isChecked) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .weight(1f)
                                            .combinedClickable(
                                                onClick = {
                                                    if (selectedIds.isNotEmpty()) {
                                                        selectedIds = if (isChecked) selectedIds - note.id else selectedIds + note.id
                                                    } else {
                                                        onOpenNote(note.id)
                                                    }
                                                },
                                                onLongClick = {
                                                    selectedIds = if (isChecked) selectedIds - note.id else selectedIds + note.id
                                                }
                                            )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = note.folder,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = (if (note.isPinned) "📌 " else "") + note.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = note.processedText,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    HomeLayoutMode.COMPACT_TILES -> {
                        val rows = filtered.chunked(2)
                        items(rows, key = { row -> "tile_" + row.joinToString("_") { it.id.toString() } }) { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { note ->
                                    val isChecked = note.id in selectedIds
                                    StudioCard(
                                        containerColor = if (isChecked) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .weight(1f)
                                            .combinedClickable(
                                                onClick = {
                                                    if (selectedIds.isNotEmpty()) {
                                                        selectedIds = if (isChecked) selectedIds - note.id else selectedIds + note.id
                                                    } else {
                                                        onOpenNote(note.id)
                                                    }
                                                },
                                                onLongClick = {
                                                    selectedIds = if (isChecked) selectedIds - note.id else selectedIds + note.id
                                                }
                                            )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = note.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${note.folder} · ${note.styleId}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSuperSummarySheet) {
        val chosenNotes = activeNotes.filter { it.id in selectedIds }
        var selectedMode by remember { mutableStateOf(SuperSummaryMode.GENERAL_SUMMARY) }
        var customPrompt by remember { mutableStateOf("") }

        ModalBottomSheet(onDismissRequest = { showSuperSummarySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("SuperSummary (${chosenNotes.size} заметок)", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Исходные заметки не изменяются; итоговая заметка сохранит ссылки на источники.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SuperSummaryMode.entries) { mode ->
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = { Text(mode.labelRu) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                if (selectedMode == SuperSummaryMode.CUSTOM) {
                    OutlinedTextField(
                        value = customPrompt,
                        onValueChange = { customPrompt = it },
                        label = { Text("Пользовательский запрос для объединения") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Button(
                    onClick = {
                        showSuperSummarySheet = false
                        selectedIds = emptySet()
                        viewModel.runSuperSummary(chosenNotes, selectedMode, customPrompt, onOpenNote)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Объединить заметки")
                }
            }
        }
    }

    if (showNewNoteDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var folder by remember { mutableStateOf("Inbox") }
        AlertDialog(
            onDismissRequest = { showNewNoteDialog = false },
            title = { Text("Новая текстовая заметка") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Заголовок") })
                    OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Папка") })
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Текст") }, minLines = 4)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (body.isNotBlank()) {
                        showNewNoteDialog = false
                        viewModel.createTextNote(title, body, folder, onOpenNote)
                    }
                }) { Text("Создать") }
            },
            dismissButton = {
                TextButton(onClick = { showNewNoteDialog = false }) { Text("Отмена") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryNoteListItem(
    note: NoteEntity,
    isChecked: Boolean,
    selectionMode: Boolean,
    isTrash: Boolean,
    onToggleCheck: () -> Unit,
    onOpen: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit
) {
    StudioCard(
        containerColor = if (isChecked) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { if (selectionMode) onToggleCheck() else onOpen() },
                onLongClick = onToggleCheck
            )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = isChecked,
                    onCheckedChange = { onToggleCheck() }
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = (if (note.isPinned) "📌 " else "") + note.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(note.folder, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                Text(
                    note.processedText,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isTrash) {
                IconButton(onClick = onRestore) {
                    Icon(Icons.Default.RestoreFromTrash, contentDescription = "Восстановить")
                }
                IconButton(onClick = onDeleteForever) {
                    Icon(Icons.Default.DeleteForever, contentDescription = "Удалить навсегда")
                }
            }
        }
    }
}

