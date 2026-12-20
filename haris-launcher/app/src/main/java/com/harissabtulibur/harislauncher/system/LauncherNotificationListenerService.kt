package com.harissabtulibur.harislauncher.system

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.harissabtulibur.harislauncher.HarisLauncherApp
import com.harissabtulibur.harislauncher.data.db.WhatsAppChatEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

class LauncherNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        publishActive()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        publishActive()
        sbn?.let { indexWhatsAppNotificationIfApplicable(it) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        publishActive()
    }

    private fun indexWhatsAppNotificationIfApplicable(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return

        val extras = sbn.notification?.extras ?: return
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val convTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

        // Ignore generic summary notifications like "3 messages from 2 chats"
        if (rawTitle.isBlank() ||
            rawTitle.equals("WhatsApp", ignoreCase = true) ||
            rawTitle.equals("WhatsApp Business", ignoreCase = true) ||
            (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        ) {
            return
        }

        // In group chats, Android often sets EXTRA_TITLE to "GroupName: Sender"
        val sender = if (convTitle.isNotBlank() && rawTitle.startsWith("$convTitle:")) {
            rawTitle.substringAfter(":").trim()
        } else {
            rawTitle
        }
        val displayTitle = if (convTitle.isNotBlank()) convTitle else sender
        val digits = sender.filter { it.isDigit() }
        val key = "$pkg:${displayTitle.lowercase(Locale.ROOT)}:${sender.lowercase(Locale.ROOT)}"

        val app = applicationContext as? HarisLauncherApp ?: return
        app.applicationScope.launch {
            runCatching {
                val dao = app.fileDatabase.whatsAppChatDao()
                dao.upsert(
                    WhatsAppChatEntity(
                        chatKey = key,
                        packageName = pkg,
                        senderName = sender,
                        senderLower = sender.lowercase(Locale.ROOT),
                        conversationTitle = displayTitle,
                        phoneDigits = if (digits.length >= 7) digits else "",
                        lastMessage = rawText.take(140),
                        lastTimestamp = sbn.postTime
                    )
                )
                dao.trimOld(200)
            }
        }
    }

    private fun publishActive() {
        val current = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        val uniquePackages = current
            .filterNot { it.isOngoing }
            .map { it.packageName }
            .distinct()
            .take(6)
        _activePackages.value = uniquePackages
        _activeCount.value = current.count { !it.isOngoing }
        current.forEach { indexWhatsAppNotificationIfApplicable(it) }
    }

    companion object {
        private val _activePackages = MutableStateFlow<List<String>>(emptyList())
        val activePackages: StateFlow<List<String>> = _activePackages.asStateFlow()

        private val _activeCount = MutableStateFlow(0)
        val activeCount: StateFlow<Int> = _activeCount.asStateFlow()
    }
}
