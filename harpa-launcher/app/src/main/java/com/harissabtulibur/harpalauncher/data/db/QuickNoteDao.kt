package com.harissabtulibur.harpalauncher.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface QuickNoteDao {

    @Query("SELECT * FROM quick_notes ORDER BY updatedAt DESC")
    fun observeAllNotes(): Flow<List<QuickNoteEntity>>

    @Query("SELECT * FROM quick_notes ORDER BY updatedAt DESC")
    suspend fun getAllNotes(): List<QuickNoteEntity>

    @Query("SELECT * FROM quick_notes WHERE id = :id LIMIT 1")
    suspend fun getNoteById(id: Long): QuickNoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: QuickNoteEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(notes: List<QuickNoteEntity>)

    @Query("DELETE FROM quick_notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM quick_notes")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(notes: List<QuickNoteEntity>) {
        clearAll()
        if (notes.isNotEmpty()) {
            insertAll(notes)
        }
    }
}
