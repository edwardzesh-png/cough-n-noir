package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.cloud.CloudNotesRemoteDataSource
import com.example.cloud.CloudUpsertOutcome
import com.example.cloud.EncryptedNoteDoc
import com.example.cloud.NotesCloudSyncManager
import com.example.cloud.VaultMetaDoc
import com.example.core.KeystoreSecretVault
import com.example.database.AutoPenDatabase
import com.example.database.NoteEntity
import com.example.llm.FirebaseGeminiLlmProvider
import com.example.llm.LocalRuleAndPromptEngine
import com.example.llm.ModelRouter
import com.example.notes.NotesRepository
import com.example.security.E2eeCryptoEngine
import com.example.security.VaultCreationArtifacts
import com.example.settings.SettingsRepository
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotesDataAccessLayerTest {

    private class FakeFirestoreRemoteDataSource : CloudNotesRemoteDataSource {
        private val vaults = ConcurrentHashMap<String, VaultMetaDoc>()
        private val vaultFlows = ConcurrentHashMap<String, MutableStateFlow<Result<VaultMetaDoc?>>>()
        private val notesByUser = ConcurrentHashMap<String, ConcurrentHashMap<String, EncryptedNoteDoc>>()
        private val notesFlows = ConcurrentHashMap<String, MutableStateFlow<Result<List<EncryptedNoteDoc>>>>()

        override fun observeVaultMeta(userId: String): Flow<Result<VaultMetaDoc?>> =
            vaultFlows.getOrPut(userId) { MutableStateFlow(Result.success(vaults[userId])) }

        override suspend fun fetchVaultMetaOnce(userId: String): Result<VaultMetaDoc?> =
            Result.success(vaults[userId])

        override suspend fun createOrUpdateVaultMeta(
            userId: String,
            artifacts: VaultCreationArtifacts,
            keyVersion: Int
        ): Result<Unit> {
            val now = Date()
            val prev = vaults[userId]
            val doc = VaultMetaDoc(
                id = "meta",
                userId = userId,
                kdfSaltBase64 = artifacts.kdfSaltBase64,
                kdfIterations = artifacts.kdfIterations,
                canaryCipherBase64 = artifacts.canaryCipherBase64,
                keyVersion = keyVersion,
                createdAt = prev?.createdAt ?: now,
                updatedAt = now
            )
            vaults[userId] = doc
            vaultFlows.getOrPut(userId) { MutableStateFlow(Result.success(doc)) }.value = Result.success(doc)
            return Result.success(Unit)
        }

        override fun observeEncryptedNotes(userId: String): Flow<Result<List<EncryptedNoteDoc>>> =
            notesFlows.getOrPut(userId) {
                MutableStateFlow(Result.success(notesByUser[userId]?.values?.toList().orEmpty()))
            }

        override suspend fun fetchEncryptedNotesOnce(userId: String): Result<List<EncryptedNoteDoc>> =
            Result.success(notesByUser[userId]?.values?.toList().orEmpty())

        override suspend fun upsertEncryptedNote(
            userId: String,
            cloudId: String,
            syncVersion: Long,
            clientUpdatedAt: Long,
            deleted: Boolean,
            e2eeKeyVersion: Int,
            encryptedPayload: String
        ): Result<CloudUpsertOutcome> {
            val userMap = notesByUser.getOrPut(userId) { ConcurrentHashMap() }
            val existing = userMap[cloudId]
            val now = Date()
            val outcome = if (existing == null) {
                val created = EncryptedNoteDoc(
                    id = cloudId,
                    userId = userId,
                    syncVersion = syncVersion,
                    clientUpdatedAt = clientUpdatedAt,
                    deleted = deleted,
                    e2eeKeyVersion = e2eeKeyVersion,
                    encryptedPayload = encryptedPayload,
                    createdAt = now,
                    updatedAt = now
                )
                userMap[cloudId] = created
                CloudUpsertOutcome.Created
            } else {
                val localWins = clientUpdatedAt > existing.clientUpdatedAt ||
                    (clientUpdatedAt == existing.clientUpdatedAt && syncVersion >= existing.syncVersion)
                if (localWins) {
                    userMap[cloudId] = existing.copy(
                        syncVersion = syncVersion,
                        clientUpdatedAt = clientUpdatedAt,
                        deleted = deleted,
                        e2eeKeyVersion = e2eeKeyVersion,
                        encryptedPayload = encryptedPayload,
                        updatedAt = now
                    )
                    CloudUpsertOutcome.Updated
                } else {
                    CloudUpsertOutcome.SkippedRemoteNewer(existing)
                }
            }
            notesFlows.getOrPut(userId) { MutableStateFlow(Result.success(emptyList())) }
                .value = Result.success(userMap.values.toList())
            return Result.success(outcome)
        }

        fun storedNotesFor(userId: String): List<EncryptedNoteDoc> =
            notesByUser[userId]?.values?.toList().orEmpty()
    }

    private fun buildDeviceStack(
        context: Context,
        remote: CloudNotesRemoteDataSource
    ): Triple<AutoPenDatabase, NotesRepository, NotesCloudSyncManager> {
        val db = Room.inMemoryDatabaseBuilder(context, AutoPenDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val vault = KeystoreSecretVault(context)
        val settings = SettingsRepository(context, vault)
        val router = ModelRouter(settings, FirebaseGeminiLlmProvider(), LocalRuleAndPromptEngine())
        val notesRepo = NotesRepository(
            noteDao = db.noteDao(),
            versionDao = db.noteVersionDao(),
            styleDao = db.styleDao(),
            dictionaryDao = db.dictionaryDao(),
            chatDao = db.chatDao(),
            cloudTombstoneDao = db.cloudTombstoneDao(),
            settingsRepository = settings,
            modelRouter = router
        )
        val syncMgr = NotesCloudSyncManager(
            remoteDataSource = remote,
            notesRepo = notesRepo,
            e2eeEngine = E2eeCryptoEngine()
        )
        return Triple(db, notesRepo, syncMgr)
    }

    @Test
    fun `room cache syncs encrypted notes to firestore and hydrates second user device`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val remote = FakeFirestoreRemoteDataSource()
        val e2ee = E2eeCryptoEngine()
        val uid = "user_alice_001"
        val passphrase = "noir-passphrase-2026".toCharArray()
        val artifacts = e2ee.createVaultArtifacts(uid, passphrase)
        remote.createOrUpdateVaultMeta(uid, artifacts, keyVersion = 1).getOrThrow()
        val deviceAKey = e2ee.importKeyBase64(artifacts.derivedKeyBase64)

        val (dbA, repoA, syncA) = buildDeviceStack(context, remote)
        val (dbB, repoB, syncB) = buildDeviceStack(context, remote)
        try {
            // Create note locally on Device A offline cache
            val noteId = repoA.createNoteFromDictation(
                rawTranscript = "Голосовая идея для Cough-n-Noir",
                processedText = "Чистый текст для облачного бэкапа",
                audioFilePath = null,
                durationMs = 4200L,
                segments = emptyList(),
                styleId = "smart_dictation",
                sourceLanguage = "ru-RU",
                targetLanguage = "ru-RU",
                modelUsed = "gemini-4-hydrogen",
                providerId = "firebase_gemini"
            )
            assertEquals(1, repoA.observePendingSyncCount(uid).first())

            // Sync Device A -> Firestore
            val pushSummary = syncA.syncNow(uid, deviceAKey, keyVersion = 1).getOrThrow()
            assertEquals(1, pushSummary.pushedCount)
            assertEquals(0, repoA.observePendingSyncCount(uid).first())
            val syncedLocal = dbA.noteDao().getNoteById(noteId)!!
            assertFalse(syncedLocal.syncDirty)
            assertEquals(uid, syncedLocal.ownerUid)

            // Toggle favorite at identical timestamp edge-case -> must still mark syncDirty = true
            dbA.noteDao().setFavorite(noteId, true, now = syncedLocal.updatedAt)
            assertEquals(1, repoA.observePendingSyncCount(uid).first())
            val secondPush = syncA.syncNow(uid, deviceAKey, keyVersion = 1).getOrThrow()
            assertEquals(1, secondPush.pushedCount)

            // Unlock E2EE on fresh Device B and hydrate its Room cache from Firestore
            val metaB = remote.fetchVaultMetaOnce(uid).getOrThrow()!!
            val derivedB = e2ee.unlockWithPassphrase(
                userId = uid,
                passphrase = passphrase,
                saltBase64 = metaB.kdfSaltBase64,
                iterations = metaB.kdfIterations,
                canaryCipherBase64 = metaB.canaryCipherBase64
            ).getOrThrow()
            val deviceBKey = e2ee.importKeyBase64(derivedB)

            val pullSummary = syncB.syncNow(uid, deviceBKey, metaB.keyVersion).getOrThrow()
            assertEquals(1, pullSummary.pulledCount)
            val deviceBNotes = repoB.allNonTrashedFlow.first()
            assertEquals(1, deviceBNotes.size)
            assertEquals("Чистый текст для облачного бэкапа", deviceBNotes.first().processedText)
            assertTrue(deviceBNotes.first().isFavorite)
            assertFalse(deviceBNotes.first().syncDirty)
        } finally {
            dbA.close()
            dbB.close()
        }
    }

    @Test
    fun `conflict resolution converges local room cache to newer remote edit and prevents tombstone resurrection`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val remote = FakeFirestoreRemoteDataSource()
        val e2ee = E2eeCryptoEngine()
        val uid = "user_conflict_002"
        val artifacts = e2ee.createVaultArtifacts(uid, "sync-secret-99".toCharArray())
        val key = e2ee.importKeyBase64(artifacts.derivedKeyBase64)

        val (dbA, repoA, syncA) = buildDeviceStack(context, remote)
        val (dbB, repoB, syncB) = buildDeviceStack(context, remote)
        try {
            val baseTime = 1_700_000_000_000L
            val cloudId = "conflict-note-cloud-1"
            dbA.noteDao().insert(
                NoteEntity(
                    title = "Общая заметка",
                    originalTranscript = "Исходник",
                    processedText = "Версия устройства A (устаревшая)",
                    createdAt = baseTime,
                    updatedAt = baseTime + 1000L,
                    cloudId = cloudId,
                    syncVersion = 2L,
                    ownerUid = uid,
                    syncDirty = true
                )
            )
            // Device B uploads newer edit first
            dbB.noteDao().insert(
                NoteEntity(
                    title = "Общая заметка",
                    originalTranscript = "Исходник",
                    processedText = "Версия устройства B (новее)",
                    createdAt = baseTime,
                    updatedAt = baseTime + 5000L,
                    cloudId = cloudId,
                    syncVersion = 2L,
                    ownerUid = uid,
                    syncDirty = true
                )
            )
            syncB.pushDirtyChanges(uid, key, keyVersion = 1).getOrThrow()

            // Device A attempts push -> SkippedRemoteNewer -> converges Room to Device B's newer text
            val resA = syncA.pushDirtyChanges(uid, key, keyVersion = 1).getOrThrow()
            assertEquals(1, resA.conflictsResolved)
            val converged = dbA.noteDao().getNoteByCloudId(cloudId)!!
            assertEquals("Версия устройства B (новее)", converged.processedText)
            assertFalse(converged.syncDirty)

            // Device A permanently deletes the note offline -> creates tombstone
            repoA.deletePermanently(converged.id)
            assertNull(dbA.noteDao().getNoteByCloudId(cloudId))
            assertEquals(1, repoA.getTombstonesForUserOnce(uid).size)

            // Guard: older remote snapshot arriving before tombstone push must NOT resurrect note
            val staleDocs = remote.fetchEncryptedNotesOnce(uid).getOrThrow()
            syncA.applyRemoteDocs(uid, key, staleDocs).getOrThrow()
            assertNull(dbA.noteDao().getNoteByCloudId(cloudId))

            // Push tombstone -> clears local tombstone and deletes note on Device B on next pull
            val delPush = syncA.pushDirtyChanges(uid, key, keyVersion = 1).getOrThrow()
            assertEquals(1, delPush.tombstonesPushed)
            assertEquals(0, repoA.getTombstonesForUserOnce(uid).size)

            syncB.syncNow(uid, key, keyVersion = 1).getOrThrow()
            assertNull(dbB.noteDao().getNoteByCloudId(cloudId))
        } finally {
            dbA.close()
            dbB.close()
        }
    }

    @Test
    fun `multi-account isolation prevents syncing user A cached notes into user B firestore`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val remote = FakeFirestoreRemoteDataSource()
        val e2ee = E2eeCryptoEngine()
        val keyB = e2ee.importKeyBase64(e2ee.createVaultArtifacts("user_B", "pass-B-123".toCharArray()).derivedKeyBase64)

        val (db, repo, sync) = buildDeviceStack(context, remote)
        try {
            db.noteDao().insert(
                NoteEntity(
                    title = "Секрет Алисы",
                    originalTranscript = "A",
                    processedText = "Только для user_A",
                    cloudId = "alice-private-1",
                    ownerUid = "user_A",
                    syncDirty = true
                )
            )
            val summaryB = sync.syncNow("user_B", keyB, keyVersion = 1).getOrThrow()
            assertEquals(0, summaryB.pushedCount)
            assertTrue(remote.storedNotesFor("user_B").isEmpty())
            assertEquals(0, repo.observePendingSyncCount("user_B").first())
        } finally {
            db.close()
        }
    }
}
