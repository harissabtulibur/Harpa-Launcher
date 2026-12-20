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
        // Index existing WhatsApp notifications once on connect
        runCatching { activeNotifications?.forEach { indexWhatsAppNotificationIfApplicable(it) } }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        // If a brand new notification arrives for a package, un-dismiss its key so badge shows immediately
        sbn?.let {
            openedKeys.remove(it.key)
            indexWhatsAppNotificationIfApplicable(it)
        }
        publishActive()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        sbn?.let { openedKeys.remove(it.key) }
        publishActive()
    }

    private fun indexWhatsAppNotificationIfApplicable(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return

        val extras = sbn.notification?.extras ?: return
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val convTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

        if (rawTitle.isBlank() ||
            rawTitle.equals("WhatsApp", ignoreCase = true) ||
            rawTitle.equals("WhatsApp Business", ignoreCase = true) ||
            (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        ) {
            return
        }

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
                dao.trimOld(150)
            }
        }
    }

    private fun publishActive() {
        val current = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        val valid = current.filter { sbn ->
            !sbn.isOngoing &&
                (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 &&
                (sbn.notification.flags and Notification.FLAG_ONGOING_EVENT) == 0
        }
        lastActiveByPackage = valid.groupBy { it.packageName }.mapValues { (_, list) ->
            list.map { it.key }.toSet()
        }
        _activePackages.value = valid.map { it.packageName }.distinct().take(6)
        _activeCount.value = valid.size

        val counts = HashMap<String, Int>(lastActiveByPackage.size)
        for ((pkg, keys) in lastActiveByPackage) {
            val unread = keys.count { it !in openedKeys }
            if (unread > 0) counts[pkg] = unread
        }
        _unreadCounts.value = counts
    }

    companion object {
        private val openedKeys = java.util.Collections.synchronizedSet(mutableSetOf<String>())
        @Volatile
        private var lastActiveByPackage: Map<String, Set<String>> = emptyMap()

        private val _activePackages = MutableStateFlow<List<String>>(emptyList())
        val activePackages: StateFlow<List<String>> = _activePackages.asStateFlow()

        private val _activeCount = MutableStateFlow(0)
        val activeCount: StateFlow<Int> = _activeCount.asStateFlow()

        private val _unreadCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
        val unreadCounts: StateFlow<Map<String, Int>> = _unreadCounts.asStateFlow()

        /**
         * Marks current active notification keys for this package as opened so the green
         * unread badge clears immediately when the user opens the app.
         */
        fun markPackageOpened(packageName: String) {
            val keys = lastActiveByPackage[packageName] ?: return
            if (keys.isEmpty()) return
            openedKeys.addAll(keys)
            val next = _unreadCounts.value.toMutableMap()
            if (next.remove(packageName) != null) {
                _unreadCounts.value = next
            }
        }
    }
}
