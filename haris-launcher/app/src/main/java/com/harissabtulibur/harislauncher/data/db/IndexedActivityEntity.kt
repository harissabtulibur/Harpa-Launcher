package com.harissabtulibur.harislauncher.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "indexed_activities",
    indices = [
        Index(value = ["packageName", "activityName"], unique = true),
        Index(value = ["packageName"]),
        Index(value = ["appLabelLower"]),
        Index(value = ["activityLabelLower"]),
        Index(value = ["shortNameLower"]),
        Index(value = ["exported"])
    ]
)
data class IndexedActivityEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val appLabel: String,
    val appLabelLower: String,
    val activityLabel: String,
    val activityLabelLower: String,
    val packageName: String,
    val activityName: String,
    val shortNameLower: String,
    val exported: Boolean,
    val totalActivitiesInPackage: Int
)
