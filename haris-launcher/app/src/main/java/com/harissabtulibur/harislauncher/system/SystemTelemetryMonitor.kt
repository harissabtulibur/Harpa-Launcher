package com.harissabtulibur.harislauncher.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.os.BatteryManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

data class TelemetrySnapshot(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val speedLabel: String = "0 KB/s"
)

class SystemTelemetryMonitor(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(TelemetrySnapshot())
    val state: StateFlow<TelemetrySnapshot> = _state.asStateFlow()

    private var speedJob: Job? = null
    private var receiverRegistered = false
    private var lastTotalBytes: Long = 0L
    private var lastTimestampMs: Long = 0L

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            intent ?: return
            updateBatteryFromIntent(intent)
        }
    }

    fun start() {
        if (!receiverRegistered) {
            val sticky = context.registerReceiver(
                batteryReceiver,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )
            receiverRegistered = true
            if (sticky != null) updateBatteryFromIntent(sticky)
        }

        if (speedJob?.isActive == true) return
        lastTotalBytes = readTotalBytes()
        lastTimestampMs = System.currentTimeMillis()
        speedJob = scope.launch {
            while (isActive) {
                delay(1200L)
                val nowBytes = readTotalBytes()
                val nowMs = System.currentTimeMillis()
                val elapsedSec = ((nowMs - lastTimestampMs).coerceAtLeast(1L)) / 1000.0
                val delta = (nowBytes - lastTotalBytes).coerceAtLeast(0L)
                val bytesPerSec = (delta / elapsedSec).toLong()
                lastTotalBytes = nowBytes
                lastTimestampMs = nowMs

                _state.value = _state.value.copy(speedLabel = formatSpeed(bytesPerSec))
            }
        }
    }

    fun stop() {
        speedJob?.cancel()
        speedJob = null
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(batteryReceiver) }
            receiverRegistered = false
        }
    }

    private fun updateBatteryFromIntent(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else _state.value.batteryPercent
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        _state.value = _state.value.copy(batteryPercent = pct, isCharging = charging)
    }

    private fun readTotalBytes(): Long {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        val safeRx = if (rx == TrafficStats.UNSUPPORTED.toLong()) 0L else rx
        val safeTx = if (tx == TrafficStats.UNSUPPORTED.toLong()) 0L else tx
        return safeRx + safeTx
    }

    companion object {
        fun formatSpeed(bytesPerSec: Long): String {
            return when {
                bytesPerSec >= 1_048_576L -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / 1_048_576.0)
                bytesPerSec >= 1024L -> "${bytesPerSec / 1024L} KB/s"
                else -> "$bytesPerSec B/s"
            }
        }
    }
}
