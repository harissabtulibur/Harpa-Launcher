package com.harissabtulibur.harislauncher.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface WhatsAppChatDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(chat: WhatsAppChatEntity)

    @Query(
        """
        SELECT * FROM whatsapp_chats
        WHERE senderLower LIKE '%' || :q || '%'
           OR LOWER(conversationTitle) LIKE '%' || :q || '%'
           OR LOWER(lastMessage) LIKE '%' || :q || '%'
           OR (:q != '' AND phoneDigits LIKE '%' || :q || '%')
        ORDER BY lastTimestamp DESC
        LIMIT :limit
        """
    )
    suspend fun searchChats(q: String, limit: Int = 15): List<WhatsAppChatEntity>

    @Query("SELECT * FROM whatsapp_chats ORDER BY lastTimestamp DESC LIMIT :limit")
    suspend fun getRecentChats(limit: Int = 15): List<WhatsAppChatEntity>

    @Query(
        """
        DELETE FROM whatsapp_chats
        WHERE id NOT IN (
            SELECT id FROM whatsapp_chats ORDER BY lastTimestamp DESC LIMIT :keep
        )
        """
    )
    suspend fun trimOld(keep: Int = 200)
}
