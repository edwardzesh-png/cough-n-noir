package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AutoPenRecordingService
import com.example.audio.RecordingState
import com.example.core.AutoPenGraph
import com.example.core.BackdropKind
import com.example.core.DesignStyle
import com.example.core.DeviceHardwareProfile
import com.example.core.GemmaBannerVariant
import com.example.core.HomeLayoutMode
import com.example.core.LlmProviderKind
import com.example.core.OperationMode
import com.example.core.OutputFormat
import com.example.core.ProcessingLevel
import com.example.core.SpeechLanguage
import com.example.core.SttProviderKind
import com.example.core.ThemeMode
import com.example.core.TtsProviderKind
import com.example.core.UiLanguage
import com.example.database.ChatMessageEntity
import com.example.database.DictionaryEntryEntity
import com.example.database.LocalModelEntity
import com.example.database.NoteEntity
import com.example.database.NoteVersionEntity
import com.example.database.StyleEntity
import com.example.database.SyncQueueEntity
import com.example.export.ExportFormat
import com.example.integrations.AutoPenMcpService
import com.example.llm.LlmStreamEvent
import com.example.llm.LocalVoiceCommand
import com.example.llm.VoiceCommandEngine
import com.example.notes.SuperSummaryMode
import com.example.settings.AutoPenSettings
import com.example.settings.ProviderEndpointConfig
import com.example.settings.RecoveryDraft
import com.example.speech.SttRequest
import com.example.speech.TranscriptSegment
import com.example.tts.TtsPlaybackState
import java.io.File
import java.security.SecureRandom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

sealed interface AiRunState {
    data object Idle : AiRunState
    data class Processing(val status: String, val streamedPreview: String = "") : AiRunState
    data class Success(val noteId: Long, val message: String) : AiRunState
    data class Error(val message: String, val preservedTranscript: String? = null) : AiRunState
}

class AutoPenViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val settingsRepo = AutoPenGraph.settings
    private val notesRepo = AutoPenGraph.notesRepository
    private val audioRecorder = AutoPenGraph.audioRecorder
    private val liveSpeech = AutoPenGraph.liveSpeech

    val settings: StateFlow<AutoPenSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AutoPenSettings())

    val activeNotes: StateFlow<List<NoteEntity>> = notesRepo.activeNotesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trashedNotes: StateFlow<List<NoteEntity>> = notesRepo.trashedNotesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val archivedNotes: StateFlow<List<NoteEntity>> = notesRepo.archivedNotesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val styles: StateFlow<List<StyleEntity>> = notesRepo.stylesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dictionary: StateFlow<List<DictionaryEntryEntity>> = notesRepo.dictionaryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val chatMessages: StateFlow<List<ChatMessageEntity>> = notesRepo.chatMessagesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val localModels: StateFlow<List<LocalModelEntity>> = AutoPenGraph.localModelManager.modelsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val syncQueue: StateFlow<List<SyncQueueEntity>> = AutoPenGraph.syncManager.queueFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recoveryDraft: StateFlow<RecoveryDraft?> = settingsRepo.recoveryDraftFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val recordingState: StateFlow<RecordingState> = audioRecorder.state
    val waveformHistory: StateFlow<List<Float>> = audioRecorder.waveformHistory
    val elapsedMs: StateFlow<Long> = audioRecorder.elapsedMs
    val ttsState: StateFlow<TtsPlaybackState> = AutoPenGraph.ttsManager.state
    val isAudioPlaying: StateFlow<Boolean> = AutoPenGraph.audioPlayer.isPlaying
    val playingAudioPath: StateFlow<String?> = AutoPenGraph.audioPlayer.playingPath

    val liveTranscript: StateFlow<String> = combine(
        liveSpeech.committedSegments,
        liveSpeech.partialText
    ) { committed, partial ->
        val joined = (committed.map { it.text } + listOfNotNull(partial.takeIf { it.isNotBlank() }))
            .joinToString(" ")
            .trim()
        AutoPenGraph.liveTranscriptBuffer.value = joined
        joined
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    private val _aiState = MutableStateFlow<AiRunState>(AiRunState.Idle)
    val aiState: StateFlow<AiRunState> = _aiState.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _voiceCommandDraft = MutableStateFlow("")
    val voiceCommandDraft: StateFlow<String> = _voiceCommandDraft.asStateFlow()

    private val _voiceCommandUndoStack = MutableStateFlow<List<String>>(emptyList())
    private val _pendingClearConfirm = MutableStateFlow(false)
    val pendingClearConfirm: StateFlow<Boolean> = _pendingClearConfirm.asStateFlow()

    private val _appendTargetNoteId = MutableStateFlow<Long?>(null)
    val appendTargetNoteId: StateFlow<Long?> = _appendTargetNoteId.asStateFlow()

    val hardwareProfile = DeviceHardwareProfile.inspect(appContext)
    private var activeRecordingFile: File? = null
    private var activeJob: Job? = null

    init {
        viewModelScope.launch {
            notesRepo.ensureSeededStyles()
        }
    }

    fun consumeToast() {
        _statusToast.value = null
    }

    fun postToast(msg: String) {
        _statusToast.value = msg
    }

    fun observeNote(id: Long): Flow<NoteEntity?> = notesRepo.observeNote(id)
    fun observeVersions(noteId: Long): Flow<List<NoteVersionEntity>> = notesRepo.observeVersions(noteId)

    fun startRecording(appendToNoteId: Long? = null) {
        if (recordingState.value == RecordingState.RECORDING) return
        _appendTargetNoteId.value = appendToNoteId
        _aiState.value = AiRunState.Idle

        val dir = File(appContext.filesDir, "recordings").apply { mkdirs() }
        val file = File(dir, "rec_${System.currentTimeMillis()}.wav")
        activeRecordingFile = file

        val s = settings.value
        AutoPenRecordingService.start(appContext, file, s.useBluetoothMic)
        liveSpeech.start(s.sourceLanguage.bcp47)
    }

    fun pauseRecording() {
        AutoPenRecordingService.pause(appContext)
        liveSpeech.stop()
    }

    fun resumeRecording() {
        AutoPenRecordingService.resume(appContext)
        liveSpeech.start(settings.value.sourceLanguage.bcp47)
    }

    fun stopAndProcessRecording(onNoteCreated: (Long) -> Unit) {
        val segments = liveSpeech.stop()
        val liveText = segments.joinToString(" ") { it.text }.trim()
        val (recFile, duration) = audioRecorder.stopRecording()
        AutoPenRecordingService.stop(appContext)

        val finalAudioFile = if (settings.value.saveSourceAudio) {
            recFile ?: activeRecordingFile
        } else {
            recFile?.delete()
            null
        }

        val currentSettings = settings.value
        viewModelScope.launch {
            settingsRepo.clearRecoveryDraft()
            activeJob?.cancel()
            _aiState.value = AiRunState.Processing("Подготовка распознавания речи...")
            try {
                var transcriptText = liveText
                var finalSegments = segments
                val audioToTranscribe = recFile?.takeIf { it.exists() && it.length() > 44L }

                // If user selected cloud STT or live SpeechRecognizer captured nothing, transcribe saved WAV
                if (audioToTranscribe != null &&
                    (currentSettings.sttProvider != SttProviderKind.ANDROID_SPEECH || transcriptText.isBlank())
                ) {
                    if (currentSettings.sttProvider.isCloud &&
                        currentSettings.operationMode != OperationMode.LOCAL_ONLY
                    ) {
                        _aiState.value = AiRunState.Processing("Транскрибация аудио (${currentSettings.sttProvider.id})...")
                        val dict = dictionary.value.map { it.term }
                        val sttResult = AutoPenGraph.cloudSttProvider(currentSettings.sttProvider)
                            .transcribeFile(SttRequest(audioToTranscribe, currentSettings.sourceLanguage.bcp47, dict))
                        if (sttResult.text.isNotBlank()) {
                            transcriptText = sttResult.text
                            finalSegments = sttResult.segments
                        }
                    } else if (transcriptText.isBlank() &&
                        currentSettings.operationMode != OperationMode.LOCAL_ONLY &&
                        currentSettings.primaryLlm == LlmProviderKind.FIREBASE_GEMINI
                    ) {
                        _aiState.value = AiRunState.Processing("Мультимодальное распознавание Gemini...")
                        val dict = dictionary.value.map { it.term }
                        transcriptText = AutoPenGraph.firebaseGemini.transcribeAudioFile(
                            audioToTranscribe, "audio/wav", currentSettings.sourceLanguage.bcp47, dict
                        )
                        if (transcriptText.isNotBlank() && finalSegments.isEmpty()) {
                            finalSegments = listOf(TranscriptSegment(0L, duration.coerceAtLeast(1000L), transcriptText))
                        }
                    }
                }

                if (transcriptText.isBlank()) {
                    _aiState.value = AiRunState.Error(
                        "Речь не распознана. Проверьте микрофон или добавьте облачный STT-провайдер; аудиофайл сохранён.",
                        preservedTranscript = null
                    )
                    return@launch
                }

                processAndPersistTranscript(
                    rawTranscript = transcriptText,
                    audioPath = finalAudioFile?.absolutePath,
                    durationMs = duration,
                    segments = finalSegments,
                    styleId = currentSettings.selectedStyleId,
                    onNoteCreated = onNoteCreated
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Recording processing failed", e)
                _aiState.value = AiRunState.Error(
                    e.localizedMessage ?: "Ошибка обработки",
                    preservedTranscript = liveText
                )
            }
        }
    }

    private suspend fun processAndPersistTranscript(
        rawTranscript: String,
        audioPath: String?,
        durationMs: Long,
        segments: List<TranscriptSegment>,
        styleId: String,
        onNoteCreated: (Long) -> Unit
    ) {
        val currentSettings = settings.value
        var finalProcessed = rawTranscript
        var modelUsed = currentSettings.primaryLlm.defaultModel
        var providerId = currentSettings.primaryLlm.id

        _aiState.value = AiRunState.Processing("Структурирование текста ИИ...")
        notesRepo.processTranscriptStream(rawTranscript, styleId).collect { evt ->
            when (evt) {
                is LlmStreamEvent.Delta -> {
                    _aiState.value = AiRunState.Processing("Генерация текста...", evt.accumulatedText)
                }
                is LlmStreamEvent.Completed -> {
                    finalProcessed = evt.fullText
                    modelUsed = evt.modelUsed
                    providerId = evt.providerId
                }
            }
        }

        val appendId = _appendTargetNoteId.value
        if (appendId != null) {
            notesRepo.appendTranscriptToNote(appendId, rawTranscript, finalProcessed, segments)
            _appendTargetNoteId.value = null
            _aiState.value = AiRunState.Success(appendId, "Диктовка добавлена в заметку")
            onNoteCreated(appendId)
        } else {
            val newId = notesRepo.createNoteFromDictation(
                rawTranscript = rawTranscript,
                processedText = finalProcessed,
                audioFilePath = audioPath,
                durationMs = durationMs,
                segments = segments,
                styleId = styleId,
                sourceLanguage = currentSettings.sourceLanguage.bcp47,
                targetLanguage = currentSettings.targetLanguage.bcp47,
                modelUsed = modelUsed,
                providerId = providerId
            )
            if (currentSettings.autoExportNewNotes) {
                notesRepo.observeNote(newId).let {
                    val created = AutoPenGraph.database.noteDao().getNoteById(newId)
                    if (created != null) {
                        AutoPenGraph.syncManager.enqueueNoteSync(created, currentSettings.autoExportIntegration)
                    }
                }
            }
            _aiState.value = AiRunState.Success(newId, "Заметка сохранена")
            onNoteCreated(newId)
        }
    }

    fun recoverInterruptedDraft(onNoteCreated: (Long) -> Unit) {
        val draft = recoveryDraft.value ?: return
        viewModelScope.launch {
            val text = draft.partialTranscript.ifBlank { "Восстановленная аудиозапись (требует транскрибации)" }
            val noteId = notesRepo.createNoteFromDictation(
                rawTranscript = text,
                processedText = text,
                audioFilePath = draft.audioPath.takeIf { it.isNotBlank() && File(it).exists() },
                durationMs = draft.durationMs,
                segments = emptyList(),
                styleId = settings.value.selectedStyleId,
                sourceLanguage = settings.value.sourceLanguage.bcp47,
                targetLanguage = settings.value.targetLanguage.bcp47,
                modelUsed = "recovery",
                providerId = "recovery"
            )
            settingsRepo.clearRecoveryDraft()
            postToast("Незавершённая запись восстановлена")
            onNoteCreated(noteId)
        }
    }

    fun discardRecoveryDraft() {
        viewModelScope.launch {
            recoveryDraft.value?.audioPath?.let { path ->
                runCatching { File(path).delete() }
            }
            settingsRepo.clearRecoveryDraft()
        }
    }

    fun importAudioOrVideo(uri: Uri, onNoteCreated: (Long) -> Unit) {
        viewModelScope.launch {
            _aiState.value = AiRunState.Processing("Декодирование аудио/видео по сегментам...")
            try {
                val chunks = AutoPenGraph.audioImporter.importAndSegment(uri)
                val currentSettings = settings.value
                val dict = dictionary.value.map { it.term }
                val transcriptParts = mutableListOf<String>()
                val allSegments = mutableListOf<TranscriptSegment>()

                chunks.forEachIndexed { idx, chunk ->
                    _aiState.value = AiRunState.Processing("Распознавание сегмента ${idx + 1} из ${chunks.size}...")
                    val chunkText = when {
                        currentSettings.sttProvider.isCloud &&
                            currentSettings.operationMode != OperationMode.LOCAL_ONLY -> {
                            val res = AutoPenGraph.cloudSttProvider(currentSettings.sttProvider)
                                .transcribeFile(
                                    SttRequest(chunk.file, currentSettings.sourceLanguage.bcp47, dict, chunk.startMs)
                                )
                            allSegments.addAll(res.segments)
                            res.text
                        }
                        currentSettings.operationMode != OperationMode.LOCAL_ONLY &&
                            currentSettings.primaryLlm == LlmProviderKind.FIREBASE_GEMINI -> {
                            val txt = AutoPenGraph.firebaseGemini.transcribeAudioFile(
                                chunk.file, chunk.mimeType, currentSettings.sourceLanguage.bcp47, dict
                            )
                            if (txt.isNotBlank()) {
                                allSegments.add(TranscriptSegment(chunk.startMs, chunk.startMs + chunk.durationMs.coerceAtLeast(1000L), txt))
                            }
                            txt
                        }
                        else -> throw IllegalStateException(
                            "Для импорта аудиофайлов выберите облачный STT/Gemini или подключите Whisper endpoint в Настройках."
                        )
                    }
                    if (chunkText.isNotBlank()) transcriptParts.add(chunkText)
                }

                val combinedTranscript = transcriptParts.joinToString("\n\n").trim()
                if (combinedTranscript.isBlank()) {
                    _aiState.value = AiRunState.Error("Не удалось извлечь речь из выбранного файла.")
                    return@launch
                }
                val totalDuration = chunks.sumOf { it.durationMs }
                val primaryAudio = chunks.firstOrNull()?.file?.takeIf { currentSettings.saveSourceAudio }?.absolutePath
                processAndPersistTranscript(
                    rawTranscript = combinedTranscript,
                    audioPath = primaryAudio,
                    durationMs = totalDuration,
                    segments = allSegments,
                    styleId = currentSettings.selectedStyleId,
                    onNoteCreated = onNoteCreated
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Import failed", e)
                _aiState.value = AiRunState.Error(e.localizedMessage ?: "Ошибка импорта файла")
            }
        }
    }

    fun handleIncomingSharedText(sharedText: String, onNoteCreated: (Long) -> Unit) {
        if (sharedText.isBlank()) return
        viewModelScope.launch {
            _aiState.value = AiRunState.Processing("Обработка переданного текста...")
            try {
                processAndPersistTranscript(
                    rawTranscript = sharedText,
                    audioPath = null,
                    durationMs = 0L,
                    segments = emptyList(),
                    styleId = settings.value.selectedStyleId,
                    onNoteCreated = onNoteCreated
                )
            } catch (e: Exception) {
                _aiState.value = AiRunState.Error(e.localizedMessage ?: "Ошибка обработки", sharedText)
            }
        }
    }

    // Local Voice Commands Mode
    fun updateVoiceCommandDraft(text: String) {
        _voiceCommandDraft.value = text
    }

    fun executeLocalVoiceCommandUtterance(utterance: String) {
        val cmd = VoiceCommandEngine.parseCommand(utterance)
        val cur = _voiceCommandDraft.value
        if (cmd == null) {
            _voiceCommandUndoStack.value = _voiceCommandUndoStack.value + cur
            val sep = if (cur.isBlank() || cur.endsWith("\n") || cur.endsWith(" ")) "" else " "
            _voiceCommandDraft.value = cur + sep + utterance.trim()
            return
        }
        when (cmd) {
            LocalVoiceCommand.Undo -> {
                val prev = _voiceCommandUndoStack.value.lastOrNull()
                if (prev != null) {
                    _voiceCommandUndoStack.value = _voiceCommandUndoStack.value.dropLast(1)
                    _voiceCommandDraft.value = prev
                }
            }
            LocalVoiceCommand.CopyText -> {
                copyTextToClipboard(cur)
                postToast("Текст скопирован голосовой командой")
            }
            LocalVoiceCommand.SelectAll -> {
                postToast("Выделен весь текст (${cur.length} симв.)")
            }
            LocalVoiceCommand.SaveNote -> {
                if (cur.isNotBlank()) {
                    viewModelScope.launch {
                        notesRepo.createNoteFromDictation(
                            rawTranscript = cur,
                            processedText = cur,
                            audioFilePath = null,
                            durationMs = 0L,
                            segments = emptyList(),
                            styleId = "verbatim",
                            sourceLanguage = settings.value.sourceLanguage.bcp47,
                            targetLanguage = settings.value.targetLanguage.bcp47,
                            modelUsed = "local_voice_commands",
                            providerId = "local"
                        )
                        postToast("Заметка сохранена голосовой командой")
                    }
                }
            }
            LocalVoiceCommand.ClearWithConfirm -> {
                _pendingClearConfirm.value = true
            }
            else -> {
                _voiceCommandUndoStack.value = _voiceCommandUndoStack.value + cur
                _voiceCommandDraft.value = VoiceCommandEngine.applyTextMutation(cur, cmd)
            }
        }
    }

    fun confirmClearVoiceCommandDraft(confirm: Boolean) {
        if (confirm) {
            _voiceCommandUndoStack.value = _voiceCommandUndoStack.value + _voiceCommandDraft.value
            _voiceCommandDraft.value = ""
        }
        _pendingClearConfirm.value = false
    }

    // Editor actions
    fun saveNoteEdit(note: NoteEntity, title: String, processedText: String, folder: String, tagsCsv: String) {
        viewModelScope.launch {
            notesRepo.updateNoteContent(note, title, processedText, folder, tagsCsv)
            postToast("Изменения сохранены")
        }
    }

    fun reprocessNote(note: NoteEntity, styleId: String, onDone: (String) -> Unit) {
        viewModelScope.launch {
            _aiState.value = AiRunState.Processing("Повторная обработка стилем...")
            try {
                var result = note.processedText
                var modelUsed = note.modelUsed
                notesRepo.processTranscriptStream(note.originalTranscript.ifBlank { note.processedText }, styleId)
                    .collect { evt ->
                        when (evt) {
                            is LlmStreamEvent.Delta -> _aiState.value = AiRunState.Processing("Генерация...", evt.accumulatedText)
                            is LlmStreamEvent.Completed -> {
                                result = evt.fullText
                                modelUsed = evt.modelUsed
                            }
                        }
                    }
                notesRepo.updateNoteContent(
                    note = note,
                    newTitle = note.title,
                    newProcessedText = result,
                    newFolder = note.folder,
                    newTagsCsv = note.tagsCsv,
                    saveVersionSnapshot = true,
                    styleIdOverride = styleId,
                    modelUsedOverride = modelUsed
                )
                _aiState.value = AiRunState.Idle
                onDone(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiState.value = AiRunState.Error(e.localizedMessage ?: "Ошибка переобработки")
            }
        }
    }

    suspend fun requestVoiceEditPreview(selectedText: String, command: String): Result<String> =
        runCatching {
            val (edited, _) = notesRepo.voiceEditText(selectedText, command)
            edited
        }

    fun toggleFavorite(note: NoteEntity) = viewModelScope.launch { notesRepo.toggleFavorite(note) }
    fun togglePinned(note: NoteEntity) = viewModelScope.launch { notesRepo.togglePinned(note) }
    fun moveToTrash(id: Long) = viewModelScope.launch { notesRepo.moveToTrash(id) }
    fun restoreFromTrash(id: Long) = viewModelScope.launch { notesRepo.restoreFromTrash(id) }
    fun setArchived(id: Long, archived: Boolean) = viewModelScope.launch { notesRepo.setArchived(id, archived) }
    fun deletePermanently(id: Long) = viewModelScope.launch { notesRepo.deletePermanently(id) }
    fun emptyTrash() = viewModelScope.launch { notesRepo.emptyTrash() }

    fun createTextNote(title: String, body: String, folder: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val id = notesRepo.createNoteFromDictation(
                rawTranscript = body,
                processedText = body,
                audioFilePath = null,
                durationMs = 0L,
                segments = emptyList(),
                styleId = "verbatim",
                sourceLanguage = settings.value.sourceLanguage.bcp47,
                targetLanguage = settings.value.targetLanguage.bcp47,
                modelUsed = "manual",
                providerId = "manual",
                folder = folder
            )
            val created = AutoPenGraph.database.noteDao().getNoteById(id)
            if (created != null && title.isNotBlank()) {
                notesRepo.updateNoteContent(created, title, body, folder, "", saveVersionSnapshot = false)
            }
            onCreated(id)
        }
    }

    // SuperSummary
    fun runSuperSummary(
        selectedNotes: List<NoteEntity>,
        mode: SuperSummaryMode,
        customPrompt: String,
        onCreated: (Long) -> Unit
    ) {
        viewModelScope.launch {
            _aiState.value = AiRunState.Processing("Объединение ${selectedNotes.size} заметок (SuperSummary)...")
            try {
                val newId = notesRepo.createSuperSummary(selectedNotes, mode, customPrompt)
                _aiState.value = AiRunState.Success(newId, "Сводка создана")
                onCreated(newId)
            } catch (e: Exception) {
                _aiState.value = AiRunState.Error(e.localizedMessage ?: "Ошибка SuperSummary")
            }
        }
    }

    // Assistant RAG Chat
    fun askAssistant(question: String, contextNoteIds: List<Long>) {
        if (question.isBlank()) return
        viewModelScope.launch {
            _aiState.value = AiRunState.Processing("Поиск по заметкам и генерация ответа...")
            try {
                notesRepo.askNotesAssistant(question, contextNoteIds)
                _aiState.value = AiRunState.Idle
            } catch (e: Exception) {
                _aiState.value = AiRunState.Error(e.localizedMessage ?: "Ошибка ИИ-ассистента")
            }
        }
    }

    fun clearAssistantChat() = viewModelScope.launch { notesRepo.clearChat() }

    // Export & Backup
    fun exportAndShare(notes: List<NoteEntity>, format: ExportFormat) {
        viewModelScope.launch {
            runCatching {
                val file = AutoPenGraph.exportEngine.exportNotes(notes, format)
                AutoPenGraph.exportEngine.shareFile(file, format.mimeType)
            }.onFailure { err ->
                postToast(err.localizedMessage ?: "Ошибка экспорта")
            }
        }
    }

    fun exportFullBackupZip() {
        viewModelScope.launch {
            runCatching {
                val zip = AutoPenGraph.exportEngine.exportFullLibraryZip()
                AutoPenGraph.exportEngine.shareFile(zip, ExportFormat.ZIP.mimeType)
            }.onFailure { postToast(it.localizedMessage ?: "Ошибка резервной копии") }
        }
    }

    fun importBackupZip(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val count = AutoPenGraph.exportEngine.importBackupZip(uri)
                postToast("Восстановлено заметок: $count")
            }.onFailure { postToast(it.localizedMessage ?: "Ошибка импорта ZIP") }
        }
    }

    // TTS
    fun speakText(text: String) {
        val s = settings.value
        AutoPenGraph.ttsManager.speak(text, s.ttsSpeechRate, s.ttsVoiceName)
    }

    fun pauseTts() = AutoPenGraph.ttsManager.pause()
    fun resumeTts() = AutoPenGraph.ttsManager.resume()
    fun stopTts() = AutoPenGraph.ttsManager.stop()

    fun exportTtsAudio(text: String) {
        viewModelScope.launch {
            val s = settings.value
            AutoPenGraph.ttsManager.exportToAudioFile(text, s.ttsSpeechRate, s.ttsVoiceName)
                .onSuccess { file ->
                    AutoPenGraph.exportEngine.shareFile(file, "audio/wav")
                }
                .onFailure { postToast(it.localizedMessage ?: "Ошибка экспорта аудио TTS") }
        }
    }

    fun toggleNoteAudioPlayback(path: String) = AutoPenGraph.audioPlayer.togglePlay(path)

    // Settings updates
    fun setUiLanguage(lang: UiLanguage) = viewModelScope.launch { settingsRepo.setUiLanguage(lang) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDynamicColor(enabled) }
    fun setFontScale(scale: Float) = viewModelScope.launch { settingsRepo.setFontScale(scale) }
    fun setOperationMode(mode: OperationMode) = viewModelScope.launch { settingsRepo.setOperationMode(mode) }
    fun setSttProvider(kind: SttProviderKind) = viewModelScope.launch { settingsRepo.setSttProvider(kind) }
    fun setPrimaryLlm(kind: LlmProviderKind) = viewModelScope.launch { settingsRepo.setPrimaryLlm(kind) }
    fun setFallbackLlm(kind: LlmProviderKind) = viewModelScope.launch { settingsRepo.setFallbackLlm(kind) }
    fun setAllowFallback(allow: Boolean) = viewModelScope.launch { settingsRepo.setAllowFallback(allow) }
    fun setForbidPaid(forbid: Boolean) = viewModelScope.launch { settingsRepo.setForbidPaidProviders(forbid) }
    fun setCloudConsent(granted: Boolean) = viewModelScope.launch { settingsRepo.setCloudConsent(granted) }
    fun setDailyLimit(limit: Int) = viewModelScope.launch { settingsRepo.setDailyRequestLimit(limit) }
    fun setSaveSourceAudio(save: Boolean) = viewModelScope.launch { settingsRepo.setSaveSourceAudio(save) }
    fun setUseBluetoothMic(use: Boolean) = viewModelScope.launch { settingsRepo.setUseBluetoothMic(use) }
    fun setSourceLanguage(lang: SpeechLanguage) = viewModelScope.launch { settingsRepo.setSourceLanguage(lang) }
    fun setTargetLanguage(lang: SpeechLanguage) = viewModelScope.launch { settingsRepo.setTargetLanguage(lang) }
    fun setSelectedStyle(id: String) = viewModelScope.launch { settingsRepo.setSelectedStyleId(id) }
    fun setProcessingLevel(level: ProcessingLevel) = viewModelScope.launch { settingsRepo.setProcessingLevel(level) }
    fun setOutputFormat(format: OutputFormat) = viewModelScope.launch { settingsRepo.setOutputFormat(format) }
    fun setPersonalWritingSample(sample: String) = viewModelScope.launch { settingsRepo.setPersonalWritingSample(sample) }
    fun setResultOverrides(tone: String, length: String, detail: String) =
        viewModelScope.launch { settingsRepo.setResultStyleOverrides(tone, length, detail) }
    fun setTtsConfig(provider: TtsProviderKind, rate: Float, voice: String) =
        viewModelScope.launch { settingsRepo.setTtsConfig(provider, rate, voice) }
    fun setLocalLimits(threads: Int, ramMb: Int) =
        viewModelScope.launch { settingsRepo.setLocalResourceLimits(threads, ramMb) }
    fun setFloatingButtonEnabled(enabled: Boolean) =
        viewModelScope.launch { settingsRepo.setFloatingButtonEnabled(enabled) }
    fun setSelectedBackdrop(kind: BackdropKind) =
        viewModelScope.launch { settingsRepo.setSelectedBackdrop(kind) }
    fun setSelectedGemmaBanner(variant: GemmaBannerVariant) =
        viewModelScope.launch { settingsRepo.setSelectedGemmaBanner(variant) }
    fun setLiquidGlassOpacity(opacity: Float) =
        viewModelScope.launch { settingsRepo.setLiquidGlassOpacity(opacity) }
    fun setLiquidGlassBlurDp(blurDp: Float) =
        viewModelScope.launch { settingsRepo.setLiquidGlassBlurDp(blurDp) }
    fun setDesignStyle(style: DesignStyle, applyRecommendedMode: Boolean = false) =
        viewModelScope.launch {
            settingsRepo.setDesignStyle(style)
            if (applyRecommendedMode) {
                settingsRepo.setThemeMode(style.defaultThemeMode)
            }
        }
    fun setChromePaletteId(paletteId: String?) =
        viewModelScope.launch { settingsRepo.setChromePaletteId(paletteId) }
    fun setHomeLayoutMode(mode: HomeLayoutMode) =
        viewModelScope.launch { settingsRepo.setHomeLayoutMode(mode) }
    fun setAppLockEnabled(enabled: Boolean) =
        viewModelScope.launch {
            settingsRepo.setAppLockEnabled(enabled)
            if (!enabled) AutoPenGraph.appLockManager.unlock()
        }
    fun setAutoTriggerBiometric(enabled: Boolean) =
        viewModelScope.launch { settingsRepo.setAutoTriggerBiometric(enabled) }
    fun setCloudSyncEnabled(enabled: Boolean) =
        viewModelScope.launch { settingsRepo.setCloudSyncEnabled(enabled) }

    suspend fun getProviderConfig(id: String): ProviderEndpointConfig = settingsRepo.getProviderConfig(id)
    fun hasProviderKey(id: String): Boolean = settingsRepo.secretVault.hasSecret("api_key_$id")

    fun saveProviderConfig(config: ProviderEndpointConfig, apiKey: String?) {
        viewModelScope.launch {
            settingsRepo.saveProviderConfig(config, apiKey)
            postToast("Настройки ${config.providerId} сохранены в Android Keystore")
        }
    }

    suspend fun testLlmConnection(kind: LlmProviderKind): Result<String> =
        AutoPenGraph.modelRouter.providerFor(kind).testConnection()

    suspend fun testSttConnection(kind: SttProviderKind): Result<String> =
        if (kind == SttProviderKind.ANDROID_SPEECH) Result.success("Android SpeechRecognizer ready")
        else if (kind == SttProviderKind.LOCAL_WHISPER) Result.success("Local Whisper slot configured")
        else AutoPenGraph.cloudSttProvider(kind).testConnection()

    // Custom styles import/export/CRUD
    fun saveCustomStyle(name: String, prompt: String, tone: String, length: String) {
        if (name.isBlank() || prompt.isBlank()) return
        viewModelScope.launch {
            val id = "custom_${System.currentTimeMillis()}"
            notesRepo.saveCustomStyle(
                StyleEntity(
                    id = id,
                    name = name.trim(),
                    category = "Пользовательские",
                    systemPrompt = prompt.trim(),
                    tone = tone,
                    length = length,
                    isCustom = true
                )
            )
            postToast("Стиль «$name» создан")
        }
    }

    fun deleteCustomStyle(id: String) = viewModelScope.launch { notesRepo.deleteCustomStyle(id) }

    fun exportCustomStylesJson() {
        viewModelScope.launch {
            val customs = styles.value.filter { it.isCustom }
            val arr = JSONArray()
            customs.forEach { s ->
                arr.put(JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("systemPrompt", s.systemPrompt)
                    put("tone", s.tone)
                    put("length", s.length)
                })
            }
            val file = File(File(appContext.filesDir, "exports").apply { mkdirs() }, "autopen_styles.json")
            file.writeText(arr.toString(2))
            AutoPenGraph.exportEngine.shareFile(file, "application/json")
        }
    }

    fun importCustomStylesJson(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val raw = appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                val arr = JSONArray(raw)
                var count = 0
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    notesRepo.saveCustomStyle(
                        StyleEntity(
                            id = o.optString("id", "custom_${System.currentTimeMillis()}_$i"),
                            name = o.getString("name"),
                            category = "Пользовательские",
                            systemPrompt = o.getString("systemPrompt"),
                            tone = o.optString("tone", "balanced"),
                            length = o.optString("length", "medium"),
                            isCustom = true
                        )
                    )
                    count++
                }
                postToast("Импортировано стилей: $count")
            }.onFailure { postToast("Ошибка импорта стилей: ${it.localizedMessage}") }
        }
    }

    fun addDictionaryTerm(term: String, hint: String, category: String) =
        viewModelScope.launch { notesRepo.addDictionaryTerm(term, hint, category) }

    fun deleteDictionaryTerm(id: Long) =
        viewModelScope.launch { notesRepo.deleteDictionaryTerm(id) }

    // Local models
    fun importLocalModel(uri: Uri, kind: String, displayName: String) {
        viewModelScope.launch {
            AutoPenGraph.localModelManager.importModelFromUri(uri, kind, displayName)
                .onSuccess { postToast("Модель ${it.name} импортирована (${it.sizeBytes / (1024 * 1024)} МБ)") }
                .onFailure { postToast("Ошибка импорта модели: ${it.localizedMessage}") }
        }
    }

    fun verifyLocalModel(model: LocalModelEntity) {
        viewModelScope.launch {
            val ok = AutoPenGraph.localModelManager.verifyIntegrity(model)
            postToast(if (ok) "SHA-256 целостность подтверждена" else "Файл модели повреждён или изменён!")
        }
    }

    fun selectLocalModel(model: LocalModelEntity) =
        viewModelScope.launch { AutoPenGraph.localModelManager.selectModel(model) }

    fun deleteLocalModel(model: LocalModelEntity) =
        viewModelScope.launch { AutoPenGraph.localModelManager.deleteModel(model) }

    // Integrations & MCP
    fun saveIntegrations(
        autoExport: Boolean,
        target: String,
        telegramChatId: String,
        telegramBotToken: String?,
        webhookUrl: String,
        webhookSecret: String?,
        obsidianVault: String,
        notionDb: String,
        notionToken: String?,
        gdriveFolder: String
    ) {
        viewModelScope.launch {
            if (telegramBotToken != null) settingsRepo.secretVault.putSecret("integration_telegram_token", telegramBotToken)
            if (webhookSecret != null) settingsRepo.secretVault.putSecret("integration_webhook_secret", webhookSecret)
            if (notionToken != null) settingsRepo.secretVault.putSecret("integration_notion_token", notionToken)
            settingsRepo.setIntegrationSettings(
                autoExport, target, telegramChatId, webhookUrl, obsidianVault, notionDb, gdriveFolder
            )
            postToast("Настройки интеграций сохранены")
        }
    }

    fun enqueueSync(note: NoteEntity, target: String) {
        viewModelScope.launch {
            AutoPenGraph.syncManager.enqueueNoteSync(note, target)
            postToast("Поставлено в очередь синхронизации ($target)")
        }
    }

    fun retrySyncQueueNow() {
        viewModelScope.launch {
            val done = AutoPenGraph.syncManager.processPendingNow()
            postToast("Обработано задач синхронизации: $done")
        }
    }

    fun clearDoneSyncItems() = viewModelScope.launch { AutoPenGraph.syncManager.clearDone() }

    fun toggleMcpServer(enable: Boolean, port: Int) {
        viewModelScope.launch {
            if (enable && !settingsRepo.secretVault.hasSecret("mcp_bearer_token")) {
                regenerateMcpToken()
            }
            settingsRepo.setMcpConfig(enable, port)
            if (enable) {
                AutoPenMcpService.start(appContext, port)
                postToast("MCP-сервер запущен на 127.0.0.1:$port")
            } else {
                AutoPenMcpService.stop(appContext)
                postToast("MCP-сервер остановлен")
            }
        }
    }

    fun regenerateMcpToken(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        val token = "ap_" + bytes.joinToString("") { "%02x".format(it) }
        settingsRepo.secretVault.putSecret("mcp_bearer_token", token)
        return token
    }

    fun getMcpToken(): String = settingsRepo.secretVault.getSecret("mcp_bearer_token")

    fun wipeAllUserData() {
        viewModelScope.launch {
            AutoPenMcpService.stop(appContext)
            notesRepo.deleteAllUserData()
            postToast("Все пользовательские данные и ключи удалены")
        }
    }

    fun copyTextToClipboard(text: String) {
        val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Coagh-n-Noir", text))
        postToast("Скопировано в буфер обмена")
    }

    companion object {
        private const val TAG = "AutoPenViewModel"
    }
}
