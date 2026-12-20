package com.harissabtulibur.harislauncher.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "whatsapp_chats",
    indices = [
        Index(value = ["chatKey"], unique = true),
        Index(value = ["senderLower"]),
        Index(value = ["phoneDigits"]),
        Index(value = ["lastTimestamp"])
    ]
)
data class WhatsAppChatEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val chatKey: String,
    val packageName: String,
    val senderName: String,
    val senderLower: String,
    val conversationTitle: String,
    val phoneDigits: String,
    val lastMessage: String,
    val lastTimestamp: Long
)
