package com.harissabtulibur.harislauncher.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface FileDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(files: List<IndexedFileEntity>)

    @Query(
        """
        SELECT * FROM indexed_files
        WHERE LOWER(name) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(folderName) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(extension) LIKE '%' || LOWER(:query) || '%'
        ORDER BY dateModified DESC
        LIMIT :limit
        """
    )
    suspend fun searchFiles(query: String, limit: Int = 60): List<IndexedFileEntity>

    @Query(
        """
        SELECT * FROM indexed_files
        WHERE category = :category
          AND (LOWER(name) LIKE '%' || LOWER(:query) || '%'
               OR LOWER(folderName) LIKE '%' || LOWER(:query) || '%')
        ORDER BY dateModified DESC
        LIMIT :limit
        """
    )
    suspend fun searchFilesByCategory(
        query: String,
        category: String,
        limit: Int = 60
    ): List<IndexedFileEntity>

    @Query("SELECT * FROM indexed_files ORDER BY dateModified DESC LIMIT :limit")
    suspend fun getRecentFiles(limit: Int = 40): List<IndexedFileEntity>

    @Query("SELECT COUNT(*) FROM indexed_files")
    suspend fun countFiles(): Int

    @Query("DELETE FROM indexed_files WHERE path = :path")
    suspend fun deleteByPath(path: String)

    @Query("UPDATE indexed_files SET name = :newName, path = :newPath WHERE path = :oldPath")
    suspend fun renameByPath(oldPath: String, newName: String, newPath: String)

    @Query("DELETE FROM indexed_files")
    suspend fun clearAll()
}
