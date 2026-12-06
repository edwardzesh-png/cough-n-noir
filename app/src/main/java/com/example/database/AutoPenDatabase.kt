package com.example.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        NoteEntity::class,
        NoteVersionEntity::class,
        StyleEntity::class,
        DictionaryEntryEntity::class,
        SyncQueueEntity::class,
        ChatMessageEntity::class,
        LocalModelEntity::class,
        CloudTombstoneEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AutoPenDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun noteVersionDao(): NoteVersionDao
    abstract fun styleDao(): StyleDao
    abstract fun dictionaryDao(): DictionaryDao
    abstract fun syncQueueDao(): SyncQueueDao
    abstract fun chatDao(): ChatDao
    abstract fun localModelDao(): LocalModelDao
    abstract fun cloudTombstoneDao(): CloudTombstoneDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN cloudId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notes ADD COLUMN syncVersion INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE notes ADD COLUMN cloudSyncedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cloud_tombstones` (`cloudId` TEXT NOT NULL, `deletedAt` INTEGER NOT NULL, PRIMARY KEY(`cloudId`))"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN ownerUid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notes ADD COLUMN syncDirty INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE notes ADD COLUMN lastSyncError TEXT")
                db.execSQL("UPDATE notes SET syncDirty = 0 WHERE cloudId != '' AND cloudSyncedAt >= updatedAt")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_cloudId` ON `notes` (`cloudId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_ownerUid` ON `notes` (`ownerUid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_syncDirty` ON `notes` (`syncDirty`)")
                db.execSQL("ALTER TABLE cloud_tombstones ADD COLUMN ownerUid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cloud_tombstones ADD COLUMN syncVersion INTEGER NOT NULL DEFAULT 1")
            }
        }

        fun build(context: Context): AutoPenDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AutoPenDatabase::class.java,
                "autopen.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .fallbackToDestructiveMigration(true)
                .build()
    }
}
