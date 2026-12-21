package com.harissabtulibur.harpalauncher.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        IndexedFileEntity::class,
        IndexedActivityEntity::class,
        WhatsAppChatEntity::class,
        QuickNoteEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class FileDatabase : RoomDatabase() {

    abstract fun fileDao(): FileDao
    abstract fun activityDao(): ActivityDao
    abstract fun whatsAppChatDao(): WhatsAppChatDao
    abstract fun quickNoteDao(): QuickNoteDao

    companion object {
        private const val LEGACY_DB_NAME = "haris_launcher_files.db"
        private const val DB_NAME = "harpa_launcher_files.db"

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quick_notes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: FileDatabase? = null

        private fun migrateLegacyDbIfNeeded(context: Context) {
            runCatching {
                val targetDb = context.getDatabasePath(DB_NAME)
                val legacyDb = context.getDatabasePath(LEGACY_DB_NAME)
                if (!targetDb.exists() && legacyDb.exists()) {
                    targetDb.parentFile?.mkdirs()
                    legacyDb.copyTo(targetDb, overwrite = false)
                    listOf("-wal", "-shm").forEach { suffix ->
                        val legacySide = java.io.File(legacyDb.path + suffix)
                        val targetSide = java.io.File(targetDb.path + suffix)
                        if (legacySide.exists() && !targetSide.exists()) {
                            legacySide.copyTo(targetSide, overwrite = false)
                        }
                    }
                }
            }
        }

        fun getInstance(context: Context): FileDatabase {
            return instance ?: synchronized(this) {
                instance ?: run {
                    val appContext = context.applicationContext
                    migrateLegacyDbIfNeeded(appContext)
                    Room.databaseBuilder(
                        appContext,
                        FileDatabase::class.java,
                        DB_NAME
                    )
                        .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                        .addMigrations(MIGRATION_3_4)
                        .fallbackToDestructiveMigration()
                        .build()
                        .also { instance = it }
                }
            }
        }
    }
}
