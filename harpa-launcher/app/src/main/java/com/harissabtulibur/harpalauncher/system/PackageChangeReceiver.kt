package com.harissabtulibur.harpalauncher.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * BroadcastReceiver untuk mendeteksi aplikasi yang baru diinstall (PACKAGE_ADDED),
 * dihapus (PACKAGE_REMOVED), atau diubah (PACKAGE_CHANGED) secara real-time.
 * Wajib didaftarkan secara dinamis pada Activity agar bekerja di Android 8+.
 */
class PackageChangeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pkg = intent.data?.schemeSpecificPart ?: return
        val isReplacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
        val eventType = when (intent.action) {
            Intent.ACTION_PACKAGE_ADDED -> EventType.ADDED
            Intent.ACTION_PACKAGE_REMOVED -> {
                // Jangan hapus ikon aplikasi saat sedang update (EXTRA_REPLACING = true)
                if (isReplacing) return
                EventType.REMOVED
            }
            Intent.ACTION_PACKAGE_CHANGED -> EventType.CHANGED
            else -> return
        }
        _events.tryEmit(PackageEvent(pkg, eventType, isReplacing))
    }

    enum class EventType { ADDED, REMOVED, CHANGED }

    data class PackageEvent(
        val packageName: String,
        val type: EventType,
        val isReplacing: Boolean = false
    )

    companion object {
        private val _events = MutableSharedFlow<PackageEvent>(extraBufferCapacity = 32)
        val events: SharedFlow<PackageEvent> = _events

        fun registerDynamic(context: Context): PackageChangeReceiver {
            val receiver = PackageChangeReceiver()
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addDataScheme("package")
            }
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            return receiver
        }

        fun unregisterDynamic(context: Context, receiver: PackageChangeReceiver?) {
            if (receiver == null) return
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
}
