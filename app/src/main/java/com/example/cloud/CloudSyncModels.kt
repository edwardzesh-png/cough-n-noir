package com.example.cloud

import androidx.annotation.Keep
import com.example.database.NoteEntity
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date
import org.json.JSONObject

sealed interface CloudUpsertOutcome {
    data object Created : CloudUpsertOutcome
    data object Updated : CloudUpsertOutcome
    data class SkippedRemoteNewer(val remoteDoc: EncryptedNoteDoc) : CloudUpsertOutcome
}

data class SyncPassSummary(
    val pulledCount: Int = 0,
    val pushedCount: Int = 0,
    val tombstonesPushed: Int = 0,
    val conflictsResolved: Int = 0,
    val failedCount: Int = 0
)

@Keep
@IgnoreExtraProperties
data class VaultMetaDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val kdfSaltBase64: String = "",
    val kdfIterations: Int = 120_000,
    val canaryCipherBase64: String = "",
    val keyVersion: Int = 1,
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null
)

@Keep
@IgnoreExtraProperties
data class EncryptedNoteDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val syncVersion: Long = 1L,
    val clientUpdatedAt: Long = 0L,
    val deleted: Boolean = false,
    val e2eeKeyVersion: Int = 1,
    val encryptedPayload: String = "",
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null
)

data class DecryptedNotePayload(
    val title: String,
    val originalTranscript: String,
    val processedText: String,
    val folder: String,
    val tagsCsv: String,
    val styleId: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    val modelUsed: String,
    val providerId: String,
    val isFavorite: Boolean,
    val isPinned: Boolean,
    val isArchived: Boolean,
    val isTrashed: Boolean,
    val durationMs: Long,
    val segmentsJson: String,
    val sourceNoteIdsCsv: String,
    val createdAt: Long,
    val updatedAt: Long
) {
    fun toJsonString(): String = JSONObject().apply {
        put("title", title)
        put("originalTranscript", originalTranscript)
        put("processedText", processedText)
        put("folder", folder)
        put("tagsCsv", tagsCsv)
        put("styleId", styleId)
        put("sourceLanguage", sourceLanguage)
        put("targetLanguage", targetLanguage)
        put("modelUsed", modelUsed)
        put("providerId", providerId)
        put("isFavorite", isFavorite)
        put("isPinned", isPinned)
        put("isArchived", isArchived)
        put("isTrashed", isTrashed)
        put("durationMs", durationMs)
        put("segmentsJson", segmentsJson)
        put("sourceNoteIdsCsv", sourceNoteIdsCsv)
        put("createdAt", createdAt)
        put("updatedAt", updatedAt)
    }.toString()

    companion object {
        fun fromEntity(note: NoteEntity): DecryptedNotePayload = DecryptedNotePayload(
            title = note.title,
            originalTranscript = note.originalTranscript,
            processedText = note.processedText,
            folder = note.folder,
            tagsCsv = note.tagsCsv,
            styleId = note.styleId,
            sourceLanguage = note.sourceLanguage,
            targetLanguage = note.targetLanguage,
            modelUsed = note.modelUsed,
            providerId = note.providerId,
            isFavorite = note.isFavorite,
            isPinned = note.isPinned,
            isArchived = note.isArchived,
            isTrashed = note.isTrashed,
            durationMs = note.durationMs,
            segmentsJson = note.segmentsJson,
            sourceNoteIdsCsv = note.sourceNoteIdsCsv,
            createdAt = note.createdAt,
            updatedAt = note.updatedAt
        )

        fun fromJsonString(raw: String): DecryptedNotePayload {
            val obj = JSONObject(raw)
            return DecryptedNotePayload(
                title = obj.optString("title", "Заметка"),
                originalTranscript = obj.optString("originalTranscript", ""),
                processedText = obj.optString("processedText", ""),
                folder = obj.optString("folder", "Inbox"),
                tagsCsv = obj.optString("tagsCsv", ""),
                styleId = obj.optString("styleId", "smart_dictation"),
                sourceLanguage = obj.optString("sourceLanguage", "auto"),
                targetLanguage = obj.optString("targetLanguage", "ru-RU"),
                modelUsed = obj.optString("modelUsed", ""),
                providerId = obj.optString("providerId", ""),
                isFavorite = obj.optBoolean("isFavorite", false),
                isPinned = obj.optBoolean("isPinned", false),
                isArchived = obj.optBoolean("isArchived", false),
                isTrashed = obj.optBoolean("isTrashed", false),
                durationMs = obj.optLong("durationMs", 0L),
                segmentsJson = obj.optString("segmentsJson", "[]"),
                sourceNoteIdsCsv = obj.optString("sourceNoteIdsCsv", ""),
                createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
            )
        }
    }
}
