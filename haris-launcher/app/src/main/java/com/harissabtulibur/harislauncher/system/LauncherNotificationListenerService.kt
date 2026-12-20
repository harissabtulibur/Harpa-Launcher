package com.harissabtulibur.harislauncher.system

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class LauncherNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        publishActive()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        publishActive()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        publishActive()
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
    }

    companion object {
        private val _activePackages = MutableStateFlow<List<String>>(emptyList())
        val activePackages: StateFlow<List<String>> = _activePackages.asStateFlow()

        private val _activeCount = MutableStateFlow(0)
        val activeCount: StateFlow<Int> = _activeCount.asStateFlow()
    }
}
