package com.harissabtulibur.harpalauncher.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

class PackageChangeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pkg = intent.data?.schemeSpecificPart ?: return
        val eventType = when (intent.action) {
            Intent.ACTION_PACKAGE_ADDED -> EventType.ADDED
            Intent.ACTION_PACKAGE_REMOVED -> EventType.REMOVED
            Intent.ACTION_PACKAGE_CHANGED -> EventType.CHANGED
            else -> return
        }
        _events.tryEmit(PackageEvent(pkg, eventType))
    }

    enum class EventType { ADDED, REMOVED, CHANGED }

    data class PackageEvent(val packageName: String, val type: EventType)

    companion object {
        private val _events = MutableSharedFlow<PackageEvent>(extraBufferCapacity = 16)
        val events: SharedFlow<PackageEvent> = _events
    }
}
