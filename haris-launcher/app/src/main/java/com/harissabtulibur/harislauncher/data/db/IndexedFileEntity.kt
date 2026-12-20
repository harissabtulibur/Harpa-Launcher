package com.harissabtulibur.harislauncher.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "indexed_files",
    indices = [
        Index(value = ["path"], unique = true),
        Index(value = ["name"]),
        Index(value = ["category"])
    ]
)
data class IndexedFileEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val path: String,
    val mimeType: String,
    val extension: String,
    val category: String,
    val sizeBytes: Long,
    val dateModified: Long,
    val folderName: String,
    val contentUri: String
)
