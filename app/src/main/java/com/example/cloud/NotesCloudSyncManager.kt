package com.example.cloud

import com.example.database.NoteEntity
import com.example.notes.NotesRepository
import com.example.security.E2eeCryptoEngine
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Coordinates the Data Access Layer between the local Room cache ([NotesRepository]) and
 * encrypted remote Firestore storage ([CloudNotesRemoteDataSource]).
 *
 * Guarantees:
 * - Room remains the offline-first Single Source of Truth for all UI/background consumers.
 * - All pull, conflict-resolution, and push cycles are serialized via [syncMutex].
 * - Conflict convergence honors Last-Write-Wins by `clientUpdatedAt` then `syncVersion`, and
 *   local offline permanent deletions are guarded by [CloudTombstoneEntity] tombstones.
 */
class NotesCloudSyncManager(
    private val remoteDataSource: CloudNotesRemoteDataSource,
    private val notesRepo: NotesRepository,
    private val e2eeEngine: E2eeCryptoEngine
) {
    private val syncMutex = Mutex()

    data class SyncCallbacks(
        val onRemoteCountUpdated: (Int) -> Unit = {},
        val onSyncingChanged: (Boolean) -> Unit = {},
        val onSyncCompleted: (SyncPassSummary) -> Unit = {},
        val onError: (String?) -> Unit = {}
    )

    suspend fun applyRemoteDocs(
        userId: String,
        key: SecretKeySpec,
        remoteDocs: List<EncryptedNoteDoc>
    ): Result<Int> = syncMutex.withLock {
        applyRemoteDocsLocked(userId, key, remoteDocs)
    }

    suspend fun pushDirtyChanges(
        userId: String,
        key: SecretKeySpec,
        keyVersion: Int
    ): Result<SyncPassSummary> = syncMutex.withLock {
        pushDirtyChangesLocked(userId, key, keyVersion)
    }

    suspend fun syncNow(
        userId: String,
        key: SecretKeySpec,
        keyVersion: Int,
        forceUploadAll: Boolean = false
    ): Result<SyncPassSummary> = syncMutex.withLock {
        if (forceUploadAll) {
            notesRepo.markAllNotesDirtyForCloudSync(userId)
        }
        val remoteDocs = remoteDataSource.fetchEncryptedNotesOnce(userId).getOrElse { err ->
            if (err is CancellationException) throw err
            return@withLock Result.failure(err)
        }
        val pulled = applyRemoteDocsLocked(userId, key, remoteDocs).getOrElse { err ->
            if (err is CancellationException) throw err
            return@withLock Result.failure(err)
        }
        val pushSummary = pushDirtyChangesLocked(userId, key, keyVersion).getOrElse { err ->
            if (err is CancellationException) throw err
            return@withLock Result.failure(err)
        }
        Result.success(pushSummary.copy(pulledCount = pulled))
    }

    fun startRealtimeSync(
        scope: CoroutineScope,
        userId: String,
        keyFlow: StateFlow<Pair<SecretKeySpec, Int>?>,
        enabledFlow: Flow<Boolean>,
        callbacks: SyncCallbacks
    ): Job = scope.launch {
        // Inbound: Firestore real-time snapshot listener -> Room local cache
        launch {
            combine(
                remoteDataSource.observeEncryptedNotes(userId),
                keyFlow,
                enabledFlow
            ) { remoteRes, keyPair, enabled ->
                Triple(remoteRes, keyPair, enabled)
            }.collectLatest { (remoteRes, keyPair, enabled) ->
                if (!enabled || keyPair == null) return@collectLatest
                remoteRes.onSuccess { docs ->
                    callbacks.onRemoteCountUpdated(docs.count { !it.deleted })
                    val appliedRes = applyRemoteDocs(userId, keyPair.first, docs)
                    appliedRes.onSuccess { count ->
                        callbacks.onError(null)
                        callbacks.onSyncCompleted(SyncPassSummary(pulledCount = count))
                    }.onFailure { err ->
                        callbacks.onError(err.localizedMessage)
                    }
                }.onFailure { err ->
                    callbacks.onError(err.localizedMessage)
                }
            }
        }

        // Outbound: Room dirty notes + tombstones -> Firestore (conflated + serialized, never cancels mid-upload)
        launch {
            combine(
                notesRepo.allNotesForCloudSyncFlow,
                notesRepo.observeTombstonesForUser(userId),
                keyFlow,
                enabledFlow
            ) { _, _, keyPair, enabled ->
                keyPair to enabled
            }
                .conflate()
                .collect { (keyPair, enabled) ->
                    if (!enabled || keyPair == null) return@collect
                    val (key, keyVersion) = keyPair
                    val dirtyNotes = notesRepo.getDirtyNotesForSync(userId)
                    val tombstones = notesRepo.getTombstonesForUserOnce(userId)
                    if (dirtyNotes.isEmpty() && tombstones.isEmpty()) return@collect

                    callbacks.onSyncingChanged(true)
                    try {
                        val res = pushDirtyChanges(userId, key, keyVersion)
                        res.onSuccess { summary ->
                            callbacks.onSyncCompleted(summary)
                            if (summary.failedCount == 0) {
                                callbacks.onError(null)
                            }
                        }.onFailure { err ->
                            callbacks.onError(err.localizedMessage)
                        }
                    } finally {
                        callbacks.onSyncingChanged(false)
                    }
                }
        }
    }

    private suspend fun applyRemoteDocsLocked(
        userId: String,
        key: SecretKeySpec,
        remoteDocs: List<EncryptedNoteDoc>
    ): Result<Int> {
        var appliedCount = 0
        for (doc in remoteDocs) {
            if (doc.id.isBlank()) continue
            val applied = applySingleRemoteDoc(userId, key, doc)
            if (applied) appliedCount++
        }
        return Result.success(appliedCount)
    }

    private suspend fun applySingleRemoteDoc(
        userId: String,
        key: SecretKeySpec,
        doc: EncryptedNoteDoc
    ): Boolean {
        if (doc.deleted) {
            return notesRepo.applyRemoteCloudNote(
                ownerUid = userId,
                cloudId = doc.id,
                remoteSyncVersion = doc.syncVersion,
                remoteClientUpdatedAt = doc.clientUpdatedAt,
                remoteDeleted = true,
                payload = null
            )
        }
        val payload = runCatching {
            val json = e2eeEngine.decryptString(
                cipherBase64 = doc.encryptedPayload,
                key = key,
                aad = E2eeCryptoEngine.noteAad(userId, doc.id)
            )
            DecryptedNotePayload.fromJsonString(json)
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }.getOrNull() ?: return false

        return notesRepo.applyRemoteCloudNote(
            ownerUid = userId,
            cloudId = doc.id,
            remoteSyncVersion = doc.syncVersion,
            remoteClientUpdatedAt = doc.clientUpdatedAt,
            remoteDeleted = false,
            payload = payload
        )
    }

    private suspend fun pushDirtyChangesLocked(
        userId: String,
        key: SecretKeySpec,
        keyVersion: Int
    ): Result<SyncPassSummary> {
        var pushedCount = 0
        var tombstonesPushed = 0
        var conflictsResolved = 0
        var failedCount = 0
        var firstFailure: Throwable? = null

        val dirtyNotes: List<NoteEntity> = notesRepo.getDirtyNotesForSync(userId)
        for (rawNote in dirtyNotes) {
            val note = notesRepo.ensureCloudId(rawNote)
            val payload = DecryptedNotePayload.fromEntity(note)
            val cipherText = e2eeEngine.encryptString(
                plaintext = payload.toJsonString(),
                key = key,
                aad = E2eeCryptoEngine.noteAad(userId, note.cloudId)
            )
            if (cipherText.length > CloudSyncRepository.MAX_ENCRYPTED_PAYLOAD_CHARS) {
                val errMsg = "Заметка слишком большая для облачной синхронизации (${cipherText.length} байт)"
                notesRepo.markNoteSyncError(note.id, errMsg)
                failedCount++
                if (firstFailure == null) firstFailure = IllegalStateException(errMsg)
                continue
            }
            val upsertRes = remoteDataSource.upsertEncryptedNote(
                userId = userId,
                cloudId = note.cloudId,
                syncVersion = note.syncVersion,
                clientUpdatedAt = note.updatedAt,
                deleted = false,
                e2eeKeyVersion = keyVersion,
                encryptedPayload = cipherText
            )
            upsertRes.onSuccess { outcome ->
                when (outcome) {
                    CloudUpsertOutcome.Created,
                    CloudUpsertOutcome.Updated -> {
                        notesRepo.markNoteCloudSynced(
                            noteId = note.id,
                            ownerUid = userId,
                            cloudId = note.cloudId,
                            syncVersion = note.syncVersion,
                            syncedAt = note.updatedAt
                        )
                        pushedCount++
                    }
                    is CloudUpsertOutcome.SkippedRemoteNewer -> {
                        applySingleRemoteDoc(userId, key, outcome.remoteDoc)
                        conflictsResolved++
                    }
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                notesRepo.markNoteSyncError(note.id, err.localizedMessage)
                failedCount++
                if (firstFailure == null) firstFailure = err
            }
        }

        val tombstones = notesRepo.getTombstonesForUserOnce(userId)
        for (tombstone in tombstones) {
            val markerCipher = e2eeEngine.encryptString(
                plaintext = "{\"deleted\":true}",
                key = key,
                aad = E2eeCryptoEngine.noteAad(userId, tombstone.cloudId)
            )
            val upsertRes = remoteDataSource.upsertEncryptedNote(
                userId = userId,
                cloudId = tombstone.cloudId,
                syncVersion = tombstone.syncVersion.coerceAtLeast(1L),
                clientUpdatedAt = tombstone.deletedAt,
                deleted = true,
                e2eeKeyVersion = keyVersion,
                encryptedPayload = markerCipher
            )
            upsertRes.onSuccess { outcome ->
                when (outcome) {
                    CloudUpsertOutcome.Created,
                    CloudUpsertOutcome.Updated -> {
                        notesRepo.removeCloudTombstone(tombstone.cloudId)
                        tombstonesPushed++
                    }
                    is CloudUpsertOutcome.SkippedRemoteNewer -> {
                        notesRepo.removeCloudTombstone(tombstone.cloudId)
                        applySingleRemoteDoc(userId, key, outcome.remoteDoc)
                        conflictsResolved++
                    }
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                failedCount++
                if (firstFailure == null) firstFailure = err
            }
        }

        val summary = SyncPassSummary(
            pushedCount = pushedCount,
            tombstonesPushed = tombstonesPushed,
            conflictsResolved = conflictsResolved,
            failedCount = failedCount
        )
        return if (failedCount > 0 && pushedCount == 0 && tombstonesPushed == 0 && conflictsResolved == 0 && firstFailure != null) {
            Result.failure(firstFailure)
        } else {
            Result.success(summary)
        }
    }
}
