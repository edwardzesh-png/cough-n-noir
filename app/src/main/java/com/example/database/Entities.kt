package com.example.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notes",
    indices = [
        Index(value = ["cloudId"]),
        Index(value = ["ownerUid"]),
        Index(value = ["syncDirty"])
    ]
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val originalTranscript: String,
    val processedText: String,
    val audioFilePath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val folder: String = "Inbox",
    val tagsCsv: String = "",
    val styleId: String = "smart_dictation",
    val sourceLanguage: String = "auto",
    val targetLanguage: String = "ru-RU",
    val modelUsed: String = "gemini-4-hydrogen",
    val providerId: String = "firebase_gemini",
    val isFavorite: Boolean = false,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isTrashed: Boolean = false,
    val durationMs: Long = 0L,
    val segmentsJson: String = "[]",
    val sourceNoteIdsCsv: String = "",
    val cloudId: String = java.util.UUID.randomUUID().toString(),
    val syncVersion: Long = 1L,
    val cloudSyncedAt: Long = 0L,
    val ownerUid: String = "",
    val syncDirty: Boolean = true,
    val lastSyncError: String? = null
) {
    val tags: List<String>
        get() = tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    val sourceNoteIds: List<Long>
        get() = sourceNoteIdsCsv.split(",").mapNotNull { it.trim().toLongOrNull() }
}

@Entity(tableName = "cloud_tombstones")
data class CloudTombstoneEntity(
    @PrimaryKey val cloudId: String,
    val deletedAt: Long = System.currentTimeMillis(),
    val ownerUid: String = "",
    val syncVersion: Long = 1L
)

@Entity(tableName = "note_versions")
data class NoteVersionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    val processedText: String,
    val styleId: String,
    val modelUsed: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "styles")
data class StyleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val systemPrompt: String,
    val tone: String = "balanced",
    val length: String = "medium",
    val detailLevel: String = "medium",
    val outputFormat: String = "markdown",
    val isCustom: Boolean = false,
    val sampleWriting: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "dictionary_entries")
data class DictionaryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val term: String,
    val phoneticHint: String = "",
    val category: String = "Project",
    val notes: String = ""
)

@Entity(tableName = "sync_queue")
data class SyncQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    val integrationType: String,
    val targetLabel: String,
    val payloadJson: String,
    val status: String = "PENDING",
    val attempts: Int = 0,
    val lastError: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String = "default",
    val role: String,
    val text: String,
    val citedNoteIdsCsv: String = "",
    val modelUsed: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val citedNoteIds: List<Long>
        get() = citedNoteIdsCsv.split(",").mapNotNull { it.trim().toLongOrNull() }
}

@Entity(tableName = "local_models")
data class LocalModelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String,
    val filePath: String,
    val sizeBytes: Long,
    val sha256: String,
    val threads: Int = 4,
    val contextLength: Int = 2048,
    val isSelected: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
