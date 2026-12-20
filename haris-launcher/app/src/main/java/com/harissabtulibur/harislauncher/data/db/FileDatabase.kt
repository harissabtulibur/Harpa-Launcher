package com.harissabtulibur.harislauncher.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        IndexedFileEntity::class,
        IndexedActivityEntity::class,
        WhatsAppChatEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class FileDatabase : RoomDatabase() {

    abstract fun fileDao(): FileDao
    abstract fun activityDao(): ActivityDao
    abstract fun whatsAppChatDao(): WhatsAppChatDao

    companion object {
        private const val DB_NAME = "haris_launcher_files.db"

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
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
