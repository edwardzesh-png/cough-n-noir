package com.example.notes

import com.example.cloud.DecryptedNotePayload
import com.example.core.LlmProviderKind
import com.example.database.ChatDao
import com.example.database.ChatMessageEntity
import com.example.database.CloudTombstoneDao
import com.example.database.CloudTombstoneEntity
import com.example.database.DictionaryDao
import com.example.database.DictionaryEntryEntity
import com.example.database.NoteDao
import com.example.database.NoteEntity
import com.example.database.NoteVersionDao
import com.example.database.NoteVersionEntity
import com.example.database.StyleDao
import com.example.database.StyleEntity
import com.example.llm.LlmStreamEvent
import com.example.llm.ModelRouter
import com.example.llm.PromptBuilder
import com.example.settings.SettingsRepository
import com.example.speech.TranscriptSegment
import com.example.styles.BuiltInStyles
import java.util.UUID
import kotlin.math.sqrt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

enum class SuperSummaryMode(val id: String, val labelRu: String, val instruction: String) {
    GENERAL_SUMMARY("summary", "Общая сводка", "Create a unified executive summary combining all selected notes."),
    UNIFIED_DOC("unified_doc", "Объединённый документ", "Merge all selected notes into one cohesive, well-structured document."),
    ALL_TASKS("tasks", "Список всех задач", "Extract every actionable task from all selected notes into a unified checklist."),
    TIMELINE("timeline", "Хронология событий", "Build a chronological timeline of events, dates, and milestones mentioned across the notes."),
    PROJECT_REPORT("project_report", "Отчёт по проекту", "Compile a structured project status report with progress, blockers, and next steps."),
    IDEA_ANALYSIS("ideas", "Анализ идей", "Synthesize and evaluate all ideas, pros/cons, and themes across the notes."),
    DECISIONS("decisions", "Выделение решений", "List all confirmed decisions, agreements, and open questions."),
    DAILY_DIGEST("daily", "Ежедневная сводка", "Produce a concise daily digest summarizing key highlights and tasks."),
    WEEKLY_DIGEST("weekly", "Еженедельная сводка", "Produce a weekly review covering accomplishments, patterns, and priorities."),
    CUSTOM("custom", "Пользовательский запрос", "Follow the user's custom synthesis instruction faithfully.")
}

class NotesRepository(
    private val noteDao: NoteDao,
    private val versionDao: NoteVersionDao,
    private val styleDao: StyleDao,
    private val dictionaryDao: DictionaryDao,
    private val chatDao: ChatDao,
    private val cloudTombstoneDao: CloudTombstoneDao,
    private val settingsRepository: SettingsRepository,
    private val modelRouter: ModelRouter
) {
    val activeNotesFlow: Flow<List<NoteEntity>> = noteDao.observeActiveNotes()
    val allNonTrashedFlow: Flow<List<NoteEntity>> = noteDao.observeAllNonTrashed()
    val allNotesForCloudSyncFlow: Flow<List<NoteEntity>> = noteDao.observeAllForCloudSync()
    val cloudTombstonesFlow: Flow<List<CloudTombstoneEntity>> = cloudTombstoneDao.observeTombstones()
    val trashedNotesFlow: Flow<List<NoteEntity>> = noteDao.observeTrashedNotes()
    val archivedNotesFlow: Flow<List<NoteEntity>> = noteDao.observeArchivedNotes()
    val stylesFlow: Flow<List<StyleEntity>> = styleDao.observeAllStyles()
    val dictionaryFlow: Flow<List<DictionaryEntryEntity>> = dictionaryDao.observeEntries()
    val chatMessagesFlow: Flow<List<ChatMessageEntity>> = chatDao.observeMessages()

    fun observeNote(id: Long): Flow<NoteEntity?> = noteDao.observeNoteById(id)
    fun observeVersions(noteId: Long): Flow<List<NoteVersionEntity>> = versionDao.observeVersionsForNote(noteId)

    suspend fun ensureSeededStyles() {
        val existing = styleDao.getAllStylesOnce()
        val existingIds = existing.map { it.id }.toSet()
        val missing = BuiltInStyles.all.filter { it.id !in existingIds }
        if (missing.isNotEmpty()) {
            styleDao.upsertAll(missing)
        }
    }

    suspend fun createNoteFromDictation(
        rawTranscript: String,
        processedText: String,
        audioFilePath: String?,
        durationMs: Long,
        segments: List<TranscriptSegment>,
        styleId: String,
        sourceLanguage: String,
        targetLanguage: String,
        modelUsed: String,
        providerId: String,
        folder: String = "Inbox",
        tagsCsv: String = "",
        sourceNoteIdsCsv: String = ""
    ): Long {
        val title = deriveTitle(processedText.ifBlank { rawTranscript })
        val now = System.currentTimeMillis()
        val note = NoteEntity(
            title = title,
            originalTranscript = rawTranscript,
            processedText = processedText,
            audioFilePath = audioFilePath,
            createdAt = now,
            updatedAt = now,
            folder = folder,
            tagsCsv = tagsCsv,
            styleId = styleId,
            sourceLanguage = sourceLanguage,
            targetLanguage = targetLanguage,
            modelUsed = modelUsed,
            providerId = providerId,
            durationMs = durationMs,
            segmentsJson = TranscriptSegment.listToJson(segments),
            sourceNoteIdsCsv = sourceNoteIdsCsv,
            cloudId = UUID.randomUUID().toString(),
            syncVersion = 1L,
            cloudSyncedAt = 0L,
            ownerUid = "",
            syncDirty = true,
            lastSyncError = null
        )
        val noteId = noteDao.insert(note)
        versionDao.insert(
            NoteVersionEntity(
                noteId = noteId,
                processedText = processedText,
                styleId = styleId,
                modelUsed = modelUsed,
                createdAt = now
            )
        )
        return noteId
    }

    suspend fun updateNoteContent(
        note: NoteEntity,
        newTitle: String,
        newProcessedText: String,
        newFolder: String,
        newTagsCsv: String,
        saveVersionSnapshot: Boolean = true,
        styleIdOverride: String? = null,
        modelUsedOverride: String? = null
    ) {
        val now = System.currentTimeMillis()
        val updated = note.copy(
            title = newTitle.ifBlank { deriveTitle(newProcessedText) },
            processedText = newProcessedText,
            folder = newFolder.ifBlank { "Inbox" },
            tagsCsv = newTagsCsv,
            styleId = styleIdOverride ?: note.styleId,
            modelUsed = modelUsedOverride ?: note.modelUsed,
            updatedAt = now,
            cloudId = note.cloudId.ifBlank { UUID.randomUUID().toString() },
            syncVersion = note.syncVersion + 1L,
            syncDirty = true,
            lastSyncError = null
        )
        noteDao.update(updated)
        if (saveVersionSnapshot) {
            versionDao.insert(
                NoteVersionEntity(
                    noteId = note.id,
                    processedText = newProcessedText,
                    styleId = updated.styleId,
                    modelUsed = updated.modelUsed,
                    createdAt = now
                )
            )
        }
    }

    suspend fun appendTranscriptToNote(
        noteId: Long,
        extraTranscript: String,
        extraProcessed: String,
        extraSegments: List<TranscriptSegment>
    ) {
        val note = noteDao.getNoteById(noteId) ?: return
        val combinedOriginal = listOf(note.originalTranscript, extraTranscript).filter { it.isNotBlank() }.joinToString("\n\n")
        val combinedProcessed = listOf(note.processedText, extraProcessed).filter { it.isNotBlank() }.joinToString("\n\n")
        val existingSegs = TranscriptSegment.listFromJson(note.segmentsJson)
        val offset = existingSegs.lastOrNull()?.endMs ?: note.durationMs
        val shifted = extraSegments.map { it.copy(startMs = it.startMs + offset, endMs = it.endMs + offset) }
        val now = System.currentTimeMillis()
        noteDao.update(
            note.copy(
                originalTranscript = combinedOriginal,
                processedText = combinedProcessed,
                segmentsJson = TranscriptSegment.listToJson(existingSegs + shifted),
                updatedAt = now,
                cloudId = note.cloudId.ifBlank { UUID.randomUUID().toString() },
                syncVersion = note.syncVersion + 1L,
                syncDirty = true,
                lastSyncError = null
            )
        )
        versionDao.insert(
            NoteVersionEntity(
                noteId = noteId,
                processedText = combinedProcessed,
                styleId = note.styleId,
                modelUsed = note.modelUsed,
                createdAt = now
            )
        )
    }

    fun processTranscriptStream(
        rawTranscript: String,
        styleId: String
    ): Flow<LlmStreamEvent> = kotlinx.coroutines.flow.flow {
        ensureSeededStyles()
        val style = styleDao.getStyleById(styleId) ?: BuiltInStyles.all.first { it.id == "smart_dictation" }
        val terms = dictionaryDao.getEntriesOnce().map { it.term }
        modelRouter.processTextStream(rawTranscript, style, terms).collect { emit(it) }
    }

    suspend fun voiceEditText(selectedText: String, command: String): Pair<String, String> {
        val settings = settingsRepository.currentSettings()
        val (sys, usr) = PromptBuilder.buildVoiceEditPrompts(
            selectedText = selectedText,
            voiceCommand = command,
            targetLanguage = settings.targetLanguage.bcp47,
            personalSample = settings.personalWritingSample
        )
        return modelRouter.runDirectPrompt(sys, usr)
    }

    suspend fun createSuperSummary(
        notes: List<NoteEntity>,
        mode: SuperSummaryMode,
        customInstruction: String
    ): Long {
        require(notes.isNotEmpty()) { "Select at least one note" }
        val combinedContext = notes.joinToString("\n\n---\n\n") { n ->
            "Note #${n.id} | Title: ${n.title} | Folder: ${n.folder} | Date: ${n.createdAt}\n${n.processedText}"
        }
        val sys = """
            You are AutoPen SuperSummary. Synthesize multiple notes faithfully without inventing facts.
            Mode: ${mode.labelRu}.
            Instruction: ${if (mode == SuperSummaryMode.CUSTOM && customInstruction.isNotBlank()) customInstruction else mode.instruction}
            Preserve references to source note numbers where helpful.
        """.trimIndent()
        val (summaryText, modelUsed) = modelRouter.runDirectPrompt(sys, combinedContext)
        val sourceIds = notes.joinToString(",") { it.id.toString() }
        val rawJoined = notes.joinToString("\n\n") { "# ${it.title}\n${it.processedText}" }
        return createNoteFromDictation(
            rawTranscript = rawJoined,
            processedText = summaryText,
            audioFilePath = null,
            durationMs = 0L,
            segments = emptyList(),
            styleId = "super_summary_${mode.id}",
            sourceLanguage = "auto",
            targetLanguage = settingsRepository.currentSettings().targetLanguage.bcp47,
            modelUsed = modelUsed,
            providerId = settingsRepository.currentSettings().primaryLlm.id,
            folder = "SuperSummary",
            tagsCsv = "supersummary,${mode.id}",
            sourceNoteIdsCsv = sourceIds
        )
    }

    suspend fun askNotesAssistant(
        question: String,
        explicitContextNoteIds: List<Long>
    ): ChatMessageEntity {
        chatDao.insert(ChatMessageEntity(role = "user", text = question))
        val allNotes = noteDao.getAllNonTrashedOnce()
        val candidates = if (explicitContextNoteIds.isNotEmpty()) {
            allNotes.filter { it.id in explicitContextNoteIds }
        } else {
            rankRelevantNotes(question, allNotes, topK = 6)
        }

        val contextBlock = if (candidates.isEmpty()) {
            "No matching notes found in local library."
        } else {
            candidates.joinToString("\n\n---\n\n") { n ->
                "[Note #${n.id}] Title: ${n.title}\nFolder: ${n.folder} | Tags: ${n.tagsCsv}\nContent:\n${n.processedText}"
            }
        }

        val sys = """
            You are AutoPen Notes Assistant answering strictly from the user's local note library.
            Cite specific source notes using [Note #ID] whenever you reference information from a note.
            If the answer is not in the provided notes, clearly state what is missing without fabricating facts.
        """.trimIndent()
        val usr = "Question: $question\n\nLocal Notes Context:\n$contextBlock"
        val (answer, modelUsed) = modelRouter.runDirectPrompt(sys, usr)
        val citedCsv = candidates.joinToString(",") { it.id.toString() }
        val reply = ChatMessageEntity(
            role = "assistant",
            text = answer,
            citedNoteIdsCsv = citedCsv,
            modelUsed = modelUsed
        )
        chatDao.insert(reply)
        return reply
    }

    /**
     * Hybrid full-text + character trigram cosine similarity ranker for local RAG without external embeddings DB.
     */
    fun rankRelevantNotes(query: String, notes: List<NoteEntity>, topK: Int = 6): List<NoteEntity> {
        if (notes.isEmpty()) return emptyList()
        val qTokens = tokenize(query)
        val qGrams = charTrigrams(query)
        return notes.map { note ->
            val corpus = "${note.title} ${note.folder} ${note.tagsCsv} ${note.processedText} ${note.originalTranscript}"
            val cLower = corpus.lowercase()
            val keywordHits = qTokens.count { tok -> tok.length >= 2 && cLower.contains(tok) }
            val nGrams = charTrigrams(corpus.take(2500))
            val cos = cosineSimilarity(qGrams, nGrams)
            val score = keywordHits * 1.5 + cos * 3.0
            note to score
        }
            .sortedByDescending { it.second }
            .take(topK)
            .map { it.first }
    }

    private fun tokenize(text: String): List<String> =
        text.lowercase().split(Regex("[^\\p{L}\\p{N}_-]+")).filter { it.isNotBlank() }

    private fun charTrigrams(text: String): Map<String, Int> {
        val clean = text.lowercase().replace(Regex("\\s+"), " ")
        if (clean.length < 3) return mapOf(clean to 1)
        val map = HashMap<String, Int>()
        for (i in 0..clean.length - 3) {
            val gram = clean.substring(i, i + 3)
            map[gram] = (map[gram] ?: 0) + 1
        }
        return map
    }

    private fun cosineSimilarity(a: Map<String, Int>, b: Map<String, Int>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        a.forEach { (k, v) ->
            normA += v * v
            dot += v * (b[k] ?: 0)
        }
        b.values.forEach { v -> normB += v * v }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom == 0.0) 0.0 else dot / denom
    }

    suspend fun toggleFavorite(note: NoteEntity) = noteDao.setFavorite(note.id, !note.isFavorite)
    suspend fun togglePinned(note: NoteEntity) = noteDao.setPinned(note.id, !note.isPinned)
    suspend fun moveToTrash(id: Long) = noteDao.setTrashed(id, true)
    suspend fun restoreFromTrash(id: Long) = noteDao.setTrashed(id, false)
    suspend fun setArchived(id: Long, archived: Boolean) = noteDao.setArchived(id, archived)

    suspend fun deletePermanently(id: Long) {
        val existing = noteDao.getNoteById(id)
        if (existing != null && existing.cloudId.isNotBlank()) {
            cloudTombstoneDao.upsert(
                CloudTombstoneEntity(
                    cloudId = existing.cloudId,
                    deletedAt = System.currentTimeMillis(),
                    ownerUid = existing.ownerUid,
                    syncVersion = existing.syncVersion + 1L
                )
            )
        }
        noteDao.deletePermanently(id)
    }

    suspend fun emptyTrash() {
        val now = System.currentTimeMillis()
        noteDao.getTrashedWithCloudIdOnce().forEach { note ->
            cloudTombstoneDao.upsert(
                CloudTombstoneEntity(
                    cloudId = note.cloudId,
                    deletedAt = now,
                    ownerUid = note.ownerUid,
                    syncVersion = note.syncVersion + 1L
                )
            )
        }
        noteDao.emptyTrash()
    }

    fun observePendingSyncCount(ownerUid: String): Flow<Int> =
        noteDao.observePendingSyncCount(ownerUid)

    fun observeTombstonesForUser(ownerUid: String): Flow<List<CloudTombstoneEntity>> =
        cloudTombstoneDao.observeTombstonesForUser(ownerUid)

    suspend fun getDirtyNotesForSync(ownerUid: String): List<NoteEntity> =
        noteDao.getDirtyNotesForSync(ownerUid)

    suspend fun getTombstonesForUserOnce(ownerUid: String): List<CloudTombstoneEntity> =
        cloudTombstoneDao.getTombstonesForUserOnce(ownerUid)

    suspend fun ensureCloudId(note: NoteEntity): NoteEntity {
        if (note.cloudId.isNotBlank()) return note
        val assigned = UUID.randomUUID().toString()
        val updated = note.copy(cloudId = assigned, syncDirty = true)
        noteDao.update(updated)
        return updated
    }

    suspend fun markNoteCloudSynced(
        noteId: Long,
        ownerUid: String,
        cloudId: String,
        syncVersion: Long,
        syncedAt: Long
    ) {
        noteDao.markCloudSynced(noteId, ownerUid, cloudId, syncVersion, syncedAt)
    }

    suspend fun markNoteSyncError(noteId: Long, error: String?) {
        noteDao.markCloudSyncError(noteId, error)
    }

    suspend fun markAllNotesDirtyForCloudSync(ownerUid: String = "") {
        noteDao.getAllForCloudSyncOnce()
            .filter { it.ownerUid.isBlank() || it.ownerUid == ownerUid }
            .forEach { n ->
                if (n.cloudId.isBlank()) {
                    noteDao.update(
                        n.copy(
                            cloudId = UUID.randomUUID().toString(),
                            syncDirty = true,
                            lastSyncError = null
                        )
                    )
                }
            }
        noteDao.markAllDirtyForUser(ownerUid)
    }

    suspend fun removeCloudTombstone(cloudId: String) {
        cloudTombstoneDao.deleteByCloudId(cloudId)
    }

    suspend fun applyRemoteCloudNote(
        ownerUid: String = "",
        cloudId: String,
        remoteSyncVersion: Long,
        remoteClientUpdatedAt: Long,
        remoteDeleted: Boolean,
        payload: DecryptedNotePayload?
    ): Boolean {
        val existing = noteDao.getNoteByCloudId(cloudId)
        val pendingTombstone = cloudTombstoneDao.getByCloudId(cloudId)
        if (remoteDeleted) {
            // Preserve local offline edit if it is strictly newer than the remote deletion
            if (existing != null && existing.syncDirty && existing.updatedAt > remoteClientUpdatedAt) {
                return false
            }
            if (existing != null) {
                noteDao.deletePermanently(existing.id)
            }
            cloudTombstoneDao.deleteByCloudId(cloudId)
            return existing != null
        }
        val data = payload ?: return false
        val effectiveUpdatedAt = maxOf(remoteClientUpdatedAt, data.updatedAt)
        // Guard against resurrecting a note that was permanently deleted offline and awaits tombstone upload
        if (pendingTombstone != null) {
            if (pendingTombstone.deletedAt >= effectiveUpdatedAt) {
                return false
            }
            cloudTombstoneDao.deleteByCloudId(cloudId)
        }
        if (existing == null) {
            noteDao.insert(
                NoteEntity(
                    title = data.title,
                    originalTranscript = data.originalTranscript,
                    processedText = data.processedText,
                    audioFilePath = null,
                    createdAt = data.createdAt,
                    updatedAt = effectiveUpdatedAt,
                    folder = data.folder,
                    tagsCsv = data.tagsCsv,
                    styleId = data.styleId,
                    sourceLanguage = data.sourceLanguage,
                    targetLanguage = data.targetLanguage,
                    modelUsed = data.modelUsed,
                    providerId = data.providerId,
                    isFavorite = data.isFavorite,
                    isPinned = data.isPinned,
                    isArchived = data.isArchived,
                    isTrashed = data.isTrashed,
                    durationMs = data.durationMs,
                    segmentsJson = data.segmentsJson,
                    sourceNoteIdsCsv = data.sourceNoteIdsCsv,
                    cloudId = cloudId,
                    syncVersion = remoteSyncVersion,
                    cloudSyncedAt = effectiveUpdatedAt,
                    ownerUid = ownerUid,
                    syncDirty = false,
                    lastSyncError = null
                )
            )
            return true
        }
        val remoteWins = effectiveUpdatedAt > existing.updatedAt ||
            (effectiveUpdatedAt == existing.updatedAt && remoteSyncVersion > existing.syncVersion)
        if (remoteWins) {
            noteDao.update(
                existing.copy(
                    title = data.title,
                    originalTranscript = data.originalTranscript,
                    processedText = data.processedText,
                    folder = data.folder,
                    tagsCsv = data.tagsCsv,
                    styleId = data.styleId,
                    sourceLanguage = data.sourceLanguage,
                    targetLanguage = data.targetLanguage,
                    modelUsed = data.modelUsed,
                    providerId = data.providerId,
                    isFavorite = data.isFavorite,
                    isPinned = data.isPinned,
                    isArchived = data.isArchived,
                    isTrashed = data.isTrashed,
                    durationMs = data.durationMs,
                    segmentsJson = data.segmentsJson,
                    sourceNoteIdsCsv = data.sourceNoteIdsCsv,
                    updatedAt = effectiveUpdatedAt,
                    syncVersion = maxOf(existing.syncVersion, remoteSyncVersion),
                    cloudSyncedAt = effectiveUpdatedAt,
                    ownerUid = ownerUid.ifBlank { existing.ownerUid },
                    syncDirty = false,
                    lastSyncError = null
                )
            )
            return true
        }
        if (effectiveUpdatedAt == existing.updatedAt && !existing.syncDirty && existing.ownerUid.isBlank() && ownerUid.isNotBlank()) {
            noteDao.markCloudSynced(
                id = existing.id,
                ownerUid = ownerUid,
                cloudId = cloudId,
                syncVersion = maxOf(existing.syncVersion, remoteSyncVersion),
                syncedAt = effectiveUpdatedAt
            )
        }
        return false
    }

    suspend fun clearChat() = chatDao.clearSession()

    suspend fun saveCustomStyle(style: StyleEntity) = styleDao.upsert(style)
    suspend fun deleteCustomStyle(id: String) = styleDao.deleteCustomById(id)

    suspend fun addDictionaryTerm(term: String, hint: String, category: String) {
        if (term.isNotBlank()) {
            dictionaryDao.insert(DictionaryEntryEntity(term = term.trim(), phoneticHint = hint.trim(), category = category))
        }
    }

    suspend fun deleteDictionaryTerm(id: Long) = dictionaryDao.deleteById(id)

    suspend fun deleteAllUserData() {
        noteDao.deleteAll()
        cloudTombstoneDao.deleteAll()
        dictionaryDao.deleteAll()
        chatDao.clearSession()
        settingsRepository.clearAllPreferences()
    }

    private fun deriveTitle(text: String): String {
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: "Заметка Coagh-n-Noir"
        val clean = firstLine.removePrefix("#").removePrefix("*").trim()
        return if (clean.length > 52) clean.take(52) + "…" else clean
    }
}
