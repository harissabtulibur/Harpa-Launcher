package com.harissabtulibur.harislauncher.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ActivityDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<IndexedActivityEntity>)

    @Query(
        """
        SELECT * FROM indexed_activities
        WHERE activityLabelLower LIKE '%' || :q || '%'
           OR appLabelLower LIKE '%' || :q || '%'
           OR LOWER(packageName) LIKE '%' || :q || '%'
           OR shortNameLower LIKE '%' || :q || '%'
           OR LOWER(activityName) LIKE '%' || :q || '%'
        ORDER BY
                 CASE
                     WHEN activityLabelLower = :q THEN 0
                     WHEN activityLabelLower LIKE :q || '%' THEN 1
                     WHEN shortNameLower LIKE :q || '%' THEN 2
                     WHEN appLabelLower LIKE :q || '%' THEN 3
                     ELSE 4
                 END,
                 exported DESC,
                 activityLabelLower ASC
        LIMIT :limit
        """
    )
    suspend fun searchActivities(q: String, limit: Int = 30): List<IndexedActivityEntity>

    @Query(
        """
        SELECT * FROM indexed_activities
        WHERE exported = 1
        ORDER BY appLabelLower ASC, activityLabelLower ASC
        LIMIT :limit
        """
    )
    suspend fun getExportedSample(limit: Int = 30): List<IndexedActivityEntity>

    @Query("SELECT COUNT(*) FROM indexed_activities")
    suspend fun count(): Int

    @Query("DELETE FROM indexed_activities WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("DELETE FROM indexed_activities")
    suspend fun clearAll()
}
