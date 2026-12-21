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
        private const val DB_NAME = "haris_launcher_files.db"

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

        fun getInstance(context: Context): FileDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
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
