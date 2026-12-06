package com.example.core

import android.content.Context
import com.example.audio.AudioMediaImporter
import com.example.audio.AudioPlayerEngine
import com.example.audio.AudioRecorderEngine
import com.example.cloud.CloudSyncRepository
import com.example.cloud.NotesCloudSyncManager
import com.example.database.AutoPenDatabase
import com.example.export.AutoPenExportEngine
import com.example.integrations.IntegrationSyncManager
import com.example.llm.FirebaseGeminiLlmProvider
import com.example.llm.LocalRuleAndPromptEngine
import com.example.llm.ModelRouter
import com.example.localinference.LocalModelManager
import com.example.notes.NotesRepository
import com.example.security.AppLockManager
import com.example.security.E2eeCryptoEngine
import com.example.settings.SettingsRepository
import com.example.speech.AndroidLiveSpeechEngine
import com.example.speech.CloudWhisperSpeechProvider
import com.example.speech.SpeechProvider
import com.example.tts.AutoPenTtsManager
import kotlinx.coroutines.flow.MutableStateFlow

object AutoPenGraph {
    @Volatile
    private var initialized = false

    lateinit var appContext: Context
        private set
    lateinit var secretVault: KeystoreSecretVault
        private set
    lateinit var settings: SettingsRepository
        private set
    lateinit var database: AutoPenDatabase
        private set
    lateinit var audioRecorder: AudioRecorderEngine
        private set
    lateinit var audioImporter: AudioMediaImporter
        private set
    lateinit var audioPlayer: AudioPlayerEngine
        private set
    lateinit var liveSpeech: AndroidLiveSpeechEngine
        private set
    lateinit var firebaseGemini: FirebaseGeminiLlmProvider
        private set
    lateinit var localEngine: LocalRuleAndPromptEngine
        private set
    lateinit var modelRouter: ModelRouter
        private set
    lateinit var notesRepository: NotesRepository
        private set
    lateinit var exportEngine: AutoPenExportEngine
        private set
    lateinit var ttsManager: AutoPenTtsManager
        private set
    lateinit var syncManager: IntegrationSyncManager
        private set
    lateinit var localModelManager: LocalModelManager
        private set
    lateinit var e2eeEngine: E2eeCryptoEngine
        private set
    lateinit var appLockManager: AppLockManager
        private set
    lateinit var cloudSyncRepository: CloudSyncRepository
        private set
    lateinit var notesCloudSyncManager: NotesCloudSyncManager
        private set

    val liveTranscriptBuffer = MutableStateFlow("")

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val app = context.applicationContext
            appContext = app
            secretVault = KeystoreSecretVault(app)
            settings = SettingsRepository(app, secretVault)
            database = AutoPenDatabase.build(app)
            audioRecorder = AudioRecorderEngine(app)
            audioImporter = AudioMediaImporter(app)
            audioPlayer = AudioPlayerEngine()
            liveSpeech = AndroidLiveSpeechEngine(app)
            firebaseGemini = FirebaseGeminiLlmProvider()
            localEngine = LocalRuleAndPromptEngine()
            modelRouter = ModelRouter(settings, firebaseGemini, localEngine)
            notesRepository = NotesRepository(
                noteDao = database.noteDao(),
                versionDao = database.noteVersionDao(),
                styleDao = database.styleDao(),
                dictionaryDao = database.dictionaryDao(),
                chatDao = database.chatDao(),
                cloudTombstoneDao = database.cloudTombstoneDao(),
                settingsRepository = settings,
                modelRouter = modelRouter
            )
            exportEngine = AutoPenExportEngine(
                context = app,
                noteDao = database.noteDao(),
                styleDao = database.styleDao(),
                dictionaryDao = database.dictionaryDao()
            )
            ttsManager = AutoPenTtsManager(app, settings)
            syncManager = IntegrationSyncManager(app, database.syncQueueDao(), settings)
            localModelManager = LocalModelManager(app, database.localModelDao())
            e2eeEngine = E2eeCryptoEngine()
            appLockManager = AppLockManager(secretVault)
            cloudSyncRepository = CloudSyncRepository(app)
            notesCloudSyncManager = NotesCloudSyncManager(
                remoteDataSource = cloudSyncRepository,
                notesRepo = notesRepository,
                e2eeEngine = e2eeEngine
            )
            initialized = true
        }
    }

    fun cloudSttProvider(kind: SttProviderKind): SpeechProvider =
        CloudWhisperSpeechProvider(kind, settings)
}
