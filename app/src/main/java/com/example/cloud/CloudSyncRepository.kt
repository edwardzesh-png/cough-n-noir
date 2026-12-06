package com.example.cloud

import android.content.Context
import com.example.R
import com.example.security.VaultCreationArtifacts
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

interface CloudNotesRemoteDataSource {
    fun observeVaultMeta(userId: String): Flow<Result<VaultMetaDoc?>>
    suspend fun fetchVaultMetaOnce(userId: String): Result<VaultMetaDoc?>
    suspend fun createOrUpdateVaultMeta(
        userId: String,
        artifacts: VaultCreationArtifacts,
        keyVersion: Int
    ): Result<Unit>

    fun observeEncryptedNotes(userId: String): Flow<Result<List<EncryptedNoteDoc>>>
    suspend fun fetchEncryptedNotesOnce(userId: String): Result<List<EncryptedNoteDoc>>
    suspend fun upsertEncryptedNote(
        userId: String,
        cloudId: String,
        syncVersion: Long,
        clientUpdatedAt: Long,
        deleted: Boolean,
        e2eeKeyVersion: Int,
        encryptedPayload: String
    ): Result<CloudUpsertOutcome>
}

/**
 * Firestore remote data source bound to the provisioned named database (`R.string.firestore_database_id`).
 * Maintains 1:1 schema and validation parity with `firestore.rules`.
 */
class CloudSyncRepository(context: Context) : CloudNotesRemoteDataSource {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore by lazy {
        val instance = FirebaseFirestore.getInstance(
            appContext.getString(R.string.firestore_database_id)
        )
        runCatching {
            instance.firestoreSettings = firestoreSettings {
                setLocalCacheSettings(persistentCacheSettings {})
            }
        }
        instance
    }

    private fun requireValidUserId(userId: String) {
        require(userId.isNotBlank()) { "Authenticated userId is required for Firestore operations" }
    }

    private fun vaultMetaRef(userId: String) =
        db.collection("users").document(userId).collection("vault").document("meta")

    private fun notesCollection(userId: String) =
        db.collection("users").document(userId).collection("notes")

    override fun observeVaultMeta(userId: String): Flow<Result<VaultMetaDoc?>> {
        requireValidUserId(userId)
        val path = "users/$userId/vault/meta"
        return vaultMetaRef(userId)
            .snapshots(MetadataChanges.EXCLUDE)
            .map { snapshot ->
                Result.success(
                    snapshot.toObject(
                        VaultMetaDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                )
            }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(Result.failure(handleFirestoreError(error, OperationType.GET, path)))
            }
    }

    override suspend fun fetchVaultMetaOnce(userId: String): Result<VaultMetaDoc?> {
        requireValidUserId(userId)
        val path = "users/$userId/vault/meta"
        return try {
            val snapshot = vaultMetaRef(userId).get().await()
            val doc = snapshot.toObject(
                VaultMetaDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(doc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.GET, path))
        }
    }

    override suspend fun createOrUpdateVaultMeta(
        userId: String,
        artifacts: VaultCreationArtifacts,
        keyVersion: Int
    ): Result<Unit> {
        requireValidUserId(userId)
        val path = "users/$userId/vault/meta"
        val docRef = vaultMetaRef(userId)
        return try {
            db.runTransaction { tx ->
                val existing = tx.get(docRef)
                if (!existing.exists()) {
                    val createMap = hashMapOf<String, Any?>(
                        "userId" to userId,
                        "kdfSaltBase64" to artifacts.kdfSaltBase64,
                        "kdfIterations" to artifacts.kdfIterations,
                        "canaryCipherBase64" to artifacts.canaryCipherBase64,
                        "keyVersion" to keyVersion,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    tx.set(docRef, createMap)
                } else {
                    val updateMap = hashMapOf<String, Any?>(
                        "kdfSaltBase64" to artifacts.kdfSaltBase64,
                        "kdfIterations" to artifacts.kdfIterations,
                        "canaryCipherBase64" to artifacts.canaryCipherBase64,
                        "keyVersion" to keyVersion,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    tx.update(docRef, updateMap)
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.WRITE, path))
        }
    }

    override fun observeEncryptedNotes(userId: String): Flow<Result<List<EncryptedNoteDoc>>> {
        requireValidUserId(userId)
        val path = "users/$userId/notes"
        return notesCollection(userId)
            .snapshots(MetadataChanges.EXCLUDE)
            .map { snapshot ->
                val docs = snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        EncryptedNoteDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                Result.success(docs)
            }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(Result.failure(handleFirestoreError(error, OperationType.LIST, path)))
            }
    }

    override suspend fun fetchEncryptedNotesOnce(userId: String): Result<List<EncryptedNoteDoc>> {
        requireValidUserId(userId)
        val path = "users/$userId/notes"
        return try {
            val snapshot = notesCollection(userId).get().await()
            val docs = snapshot.documents.mapNotNull { doc ->
                doc.toObject(
                    EncryptedNoteDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            Result.success(docs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.LIST, path))
        }
    }

    override suspend fun upsertEncryptedNote(
        userId: String,
        cloudId: String,
        syncVersion: Long,
        clientUpdatedAt: Long,
        deleted: Boolean,
        e2eeKeyVersion: Int,
        encryptedPayload: String
    ): Result<CloudUpsertOutcome> {
        requireValidUserId(userId)
        require(VALID_DOC_ID_REGEX.matches(cloudId)) { "Invalid Firestore note document id: $cloudId" }
        require(encryptedPayload.length in 16..MAX_ENCRYPTED_PAYLOAD_CHARS) {
            "Encrypted note payload exceeds Firestore limit (${encryptedPayload.length} chars)"
        }
        val path = "users/$userId/notes/$cloudId"
        val docRef = notesCollection(userId).document(cloudId)
        return try {
            val outcome = db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) {
                    val createMap = hashMapOf<String, Any?>(
                        "userId" to userId,
                        "syncVersion" to syncVersion.coerceAtLeast(1L),
                        "clientUpdatedAt" to clientUpdatedAt.coerceAtLeast(0L),
                        "deleted" to deleted,
                        "e2eeKeyVersion" to e2eeKeyVersion.coerceIn(1, 100),
                        "encryptedPayload" to encryptedPayload,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    tx.set(docRef, createMap)
                    CloudUpsertOutcome.Created
                } else {
                    val remoteUpdatedAt = snap.getLong("clientUpdatedAt") ?: 0L
                    val remoteSyncVersion = snap.getLong("syncVersion") ?: 1L
                    val localWins = clientUpdatedAt > remoteUpdatedAt ||
                        (clientUpdatedAt == remoteUpdatedAt && syncVersion >= remoteSyncVersion)
                    if (localWins) {
                        val updateMap = hashMapOf<String, Any?>(
                            "syncVersion" to syncVersion.coerceAtLeast(1L),
                            "clientUpdatedAt" to clientUpdatedAt.coerceAtLeast(0L),
                            "deleted" to deleted,
                            "e2eeKeyVersion" to e2eeKeyVersion.coerceIn(1, 100),
                            "encryptedPayload" to encryptedPayload,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        tx.update(docRef, updateMap)
                        CloudUpsertOutcome.Updated
                    } else {
                        val remoteDoc = snap.toObject(
                            EncryptedNoteDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: EncryptedNoteDoc(
                            id = cloudId,
                            userId = userId,
                            syncVersion = remoteSyncVersion,
                            clientUpdatedAt = remoteUpdatedAt,
                            deleted = snap.getBoolean("deleted") ?: false,
                            e2eeKeyVersion = (snap.get("e2eeKeyVersion") as? Number)?.toInt() ?: 1,
                            encryptedPayload = snap.getString("encryptedPayload").orEmpty()
                        )
                        CloudUpsertOutcome.SkippedRemoteNewer(remoteDoc)
                    }
                }
            }.await()
            Result.success(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.WRITE, path))
        }
    }

    companion object {
        const val MAX_ENCRYPTED_PAYLOAD_CHARS = 500_000
        private val VALID_DOC_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
    }
}
