package com.example.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE isTrashed = 0 AND isArchived = 0 ORDER BY isPinned DESC, updatedAt DESC")
    fun observeActiveNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE isTrashed = 0 ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAllNonTrashed(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE isTrashed = 1 ORDER BY updatedAt DESC")
    fun observeTrashedNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE isArchived = 1 AND isTrashed = 0 ORDER BY updatedAt DESC")
    fun observeArchivedNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :id")
    fun observeNoteById(id: Long): Flow<NoteEntity?>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getNoteById(id: Long): NoteEntity?

    @Query("SELECT * FROM notes WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getNoteByCloudId(cloudId: String): NoteEntity?

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun observeAllForCloudSync(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE syncDirty = 1 AND (ownerUid = '' OR ownerUid = :ownerUid) ORDER BY updatedAt ASC")
    suspend fun getDirtyNotesForSync(ownerUid: String): List<NoteEntity>

    @Query("SELECT COUNT(*) FROM notes WHERE syncDirty = 1 AND (ownerUid = '' OR ownerUid = :ownerUid)")
    fun observePendingSyncCount(ownerUid: String): Flow<Int>

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    suspend fun getAllForCloudSyncOnce(): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE isTrashed = 0 ORDER BY updatedAt DESC")
    suspend fun getAllNonTrashedOnce(): List<NoteEntity>

    @Query(
        """
        SELECT * FROM notes
        WHERE isTrashed = 0 AND (
            title LIKE '%' || :query || '%' OR
            originalTranscript LIKE '%' || :query || '%' OR
            processedText LIKE '%' || :query || '%' OR
            tagsCsv LIKE '%' || :query || '%' OR
            folder LIKE '%' || :query || '%'
        )
        ORDER BY isPinned DESC, updatedAt DESC
        """
    )
    suspend fun searchNotes(query: String): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: NoteEntity): Long

    @Update
    suspend fun update(note: NoteEntity)

    @Query(
        "UPDATE notes SET ownerUid = :ownerUid, cloudId = :cloudId, syncVersion = :syncVersion, cloudSyncedAt = :syncedAt, syncDirty = 0, lastSyncError = NULL WHERE id = :id"
    )
    suspend fun markCloudSynced(id: Long, ownerUid: String, cloudId: String, syncVersion: Long, syncedAt: Long)

    @Query("UPDATE notes SET lastSyncError = :error WHERE id = :id")
    suspend fun markCloudSyncError(id: Long, error: String?)

    @Query("UPDATE notes SET syncDirty = 1, lastSyncError = NULL WHERE ownerUid = '' OR ownerUid = :ownerUid")
    suspend fun markAllDirtyForUser(ownerUid: String)

    @Query("UPDATE notes SET isTrashed = :trashed, updatedAt = :now, syncVersion = syncVersion + 1, syncDirty = 1 WHERE id = :id")
    suspend fun setTrashed(id: Long, trashed: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE notes SET isArchived = :archived, updatedAt = :now, syncVersion = syncVersion + 1, syncDirty = 1 WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE notes SET isFavorite = :favorite, updatedAt = :now, syncVersion = syncVersion + 1, syncDirty = 1 WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE notes SET isPinned = :pinned, updatedAt = :now, syncVersion = syncVersion + 1, syncDirty = 1 WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean, now: Long = System.currentTimeMillis())

    @Query("SELECT * FROM notes WHERE isTrashed = 1 AND cloudId != ''")
    suspend fun getTrashedWithCloudIdOnce(): List<NoteEntity>

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deletePermanently(id: Long)

    @Query("DELETE FROM notes WHERE isTrashed = 1")
    suspend fun emptyTrash()

    @Query("DELETE FROM notes")
    suspend fun deleteAll()
}

@Dao
interface CloudTombstoneDao {
    @Query("SELECT * FROM cloud_tombstones ORDER BY deletedAt ASC")
    fun observeTombstones(): Flow<List<CloudTombstoneEntity>>

    @Query("SELECT * FROM cloud_tombstones WHERE ownerUid = '' OR ownerUid = :ownerUid ORDER BY deletedAt ASC")
    fun observeTombstonesForUser(ownerUid: String): Flow<List<CloudTombstoneEntity>>

    @Query("SELECT * FROM cloud_tombstones WHERE ownerUid = '' OR ownerUid = :ownerUid ORDER BY deletedAt ASC")
    suspend fun getTombstonesForUserOnce(ownerUid: String): List<CloudTombstoneEntity>

    @Query("SELECT * FROM cloud_tombstones ORDER BY deletedAt ASC")
    suspend fun getTombstonesOnce(): List<CloudTombstoneEntity>

    @Query("SELECT * FROM cloud_tombstones WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getByCloudId(cloudId: String): CloudTombstoneEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tombstone: CloudTombstoneEntity)

    @Query("DELETE FROM cloud_tombstones WHERE cloudId = :cloudId")
    suspend fun deleteByCloudId(cloudId: String)

    @Query("DELETE FROM cloud_tombstones")
    suspend fun deleteAll()
}

@Dao
interface NoteVersionDao {
    @Query("SELECT * FROM note_versions WHERE noteId = :noteId ORDER BY createdAt DESC")
    fun observeVersionsForNote(noteId: Long): Flow<List<NoteVersionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(version: NoteVersionEntity): Long

    @Query("DELETE FROM note_versions WHERE noteId = :noteId")
    suspend fun deleteForNote(noteId: Long)
}

@Dao
interface StyleDao {
    @Query("SELECT * FROM styles ORDER BY isCustom DESC, name ASC")
    fun observeAllStyles(): Flow<List<StyleEntity>>

    @Query("SELECT * FROM styles ORDER BY isCustom DESC, name ASC")
    suspend fun getAllStylesOnce(): List<StyleEntity>

    @Query("SELECT * FROM styles WHERE id = :id")
    suspend fun getStyleById(id: String): StyleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(styles: List<StyleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(style: StyleEntity)

    @Delete
    suspend fun delete(style: StyleEntity)

    @Query("DELETE FROM styles WHERE isCustom = 1 AND id = :id")
    suspend fun deleteCustomById(id: String)
}

@Dao
interface DictionaryDao {
    @Query("SELECT * FROM dictionary_entries ORDER BY term ASC")
    fun observeEntries(): Flow<List<DictionaryEntryEntity>>

    @Query("SELECT * FROM dictionary_entries ORDER BY term ASC")
    suspend fun getEntriesOnce(): List<DictionaryEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: DictionaryEntryEntity): Long

    @Query("DELETE FROM dictionary_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM dictionary_entries")
    suspend fun deleteAll()
}

@Dao
interface SyncQueueDao {
    @Query("SELECT * FROM sync_queue ORDER BY createdAt DESC")
    fun observeQueue(): Flow<List<SyncQueueEntity>>

    @Query("SELECT * FROM sync_queue WHERE status IN ('PENDING', 'RETRY') ORDER BY createdAt ASC")
    suspend fun getPendingOnce(): List<SyncQueueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SyncQueueEntity): Long

    @Update
    suspend fun update(item: SyncQueueEntity)

    @Query("DELETE FROM sync_queue WHERE status = 'DONE'")
    suspend fun clearCompleted()

    @Query("DELETE FROM sync_queue")
    suspend fun deleteAll()
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    fun observeMessages(sessionId: String = "default"): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(msg: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun clearSession(sessionId: String = "default")
}

@Dao
interface LocalModelDao {
    @Query("SELECT * FROM local_models ORDER BY createdAt DESC")
    fun observeModels(): Flow<List<LocalModelEntity>>

    @Query("SELECT * FROM local_models ORDER BY createdAt DESC")
    suspend fun getModelsOnce(): List<LocalModelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(model: LocalModelEntity)

    @Query("UPDATE local_models SET isSelected = (id = :id) WHERE kind = :kind")
    suspend fun selectModel(id: String, kind: String)

    @Query("DELETE FROM local_models WHERE id = :id")
    suspend fun deleteById(id: String)
}
