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
        WHERE appLabelLower LIKE '%' || :q || '%'
           OR LOWER(packageName) LIKE '%' || :q || '%'
           OR shortNameLower LIKE '%' || :q || '%'
           OR LOWER(activityName) LIKE '%' || :q || '%'
        ORDER BY exported DESC,
                 CASE WHEN appLabelLower LIKE :q || '%' THEN 0 ELSE 1 END,
                 appLabelLower ASC
        LIMIT :limit
        """
    )
    suspend fun searchActivities(q: String, limit: Int = 25): List<IndexedActivityEntity>

    @Query(
        """
        SELECT * FROM indexed_activities
        WHERE exported = 1
        ORDER BY appLabelLower ASC
        LIMIT :limit
        """
    )
    suspend fun getExportedSample(limit: Int = 25): List<IndexedActivityEntity>

    @Query("SELECT COUNT(*) FROM indexed_activities")
    suspend fun count(): Int

    @Query("DELETE FROM indexed_activities WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("DELETE FROM indexed_activities")
    suspend fun clearAll()
}
