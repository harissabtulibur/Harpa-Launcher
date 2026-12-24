package com.harissabtulibur.harpalauncher.ui.games

import android.content.Context
import kotlin.math.abs

object HarpaGamesStore {
    const val CURRENCY = "hpoint"
    const val DEFAULT_POINTS = 1_000_000L
    const val RENTAL_COST_12H = 8_640L
    const val RENTAL_RATE_PER_MIN = 12L
    const val RENTAL_DURATION_MS = 12L * 60L * 60L * 1000L
    private const val RENTAL_MINUTE_MS = 60_000L

    private const val PREFS = "harpa_games_prefs"
    private const val KEY_POINTS = "hpoint_balance"
    private const val KEY_PINBALL_HIGH = "pinball_high_score"
    private const val KEY_AUDIO_MUTED = "audio_muted"
    private const val KEY_RENTAL_ACTIVE = "rental_active"
    private const val KEY_RENTAL_END_MS = "rental_end_ms"
    private const val KEY_RENTAL_LAST_DEDUCT_MS = "rental_last_deduct_ms"

    data class RentalTickResult(
        val active: Boolean,
        val deducted: Long,
        val remainingMs: Long,
        val endedReason: String? = null
    )

    fun getPoints(context: Context): Long {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!sp.contains(KEY_POINTS)) {
            sp.edit().putLong(KEY_POINTS, DEFAULT_POINTS).apply()
            return DEFAULT_POINTS
        }
        return sp.getLong(KEY_POINTS, DEFAULT_POINTS).coerceAtLeast(0L)
    }

    fun addPoints(context: Context, delta: Long): Long {
        if (delta <= 0L) return getPoints(context)
        val next = (getPoints(context) + delta).coerceAtLeast(0L)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_POINTS, next)
            .apply()
        return next
    }

    fun spendPoints(context: Context, amount: Long): Boolean {
        if (amount <= 0L) return false
        val current = getPoints(context)
        if (current < amount) return false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_POINTS, current - amount)
            .apply()
        return true
    }

    fun getPinballHighScore(context: Context): Long {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_PINBALL_HIGH, 0L)
    }

    fun updatePinballHighScore(context: Context, score: Long): Long {
        val prev = getPinballHighScore(context)
        if (score > prev) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_PINBALL_HIGH, score)
                .apply()
            return score
        }
        return prev
    }

    fun isAudioMuted(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUDIO_MUTED, false)
    }

    fun setAudioMuted(context: Context, muted: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUDIO_MUTED, muted)
            .apply()
    }

    fun isRentalActive(context: Context): Boolean {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return sp.getBoolean(KEY_RENTAL_ACTIVE, false) &&
            sp.getLong(KEY_RENTAL_END_MS, 0L) > System.currentTimeMillis()
    }

    fun getRentalRemainingMs(context: Context, nowMs: Long = System.currentTimeMillis()): Long {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!sp.getBoolean(KEY_RENTAL_ACTIVE, false)) return 0L
        return (sp.getLong(KEY_RENTAL_END_MS, 0L) - nowMs).coerceAtLeast(0L)
    }

    fun startRental(context: Context): Boolean {
        if (getPoints(context) < RENTAL_RATE_PER_MIN) return false
        val now = System.currentTimeMillis()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_RENTAL_ACTIVE, true)
            .putLong(KEY_RENTAL_END_MS, now + RENTAL_DURATION_MS)
            .putLong(KEY_RENTAL_LAST_DEDUCT_MS, now)
            .apply()
        return true
    }

    fun stopRental(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_RENTAL_ACTIVE, false)
            .putLong(KEY_RENTAL_END_MS, 0L)
            .putLong(KEY_RENTAL_LAST_DEDUCT_MS, 0L)
            .apply()
    }

    fun tickRental(context: Context, nowMs: Long = System.currentTimeMillis()): RentalTickResult {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!sp.getBoolean(KEY_RENTAL_ACTIVE, false)) {
            return RentalTickResult(active = false, deducted = 0L, remainingMs = 0L)
        }
        val endMs = sp.getLong(KEY_RENTAL_END_MS, 0L)
        val lastMs = sp.getLong(KEY_RENTAL_LAST_DEDUCT_MS, nowMs).coerceAtLeast(0L)
        val effectiveNow = nowMs.coerceAtMost(endMs)
        val elapsedMin = ((effectiveNow - lastMs) / RENTAL_MINUTE_MS).coerceAtLeast(0L)

        var totalDeducted = 0L
        var endedReason: String? = null
        var newLastMs = lastMs

        if (elapsedMin > 0L) {
            val needPoints = elapsedMin * RENTAL_RATE_PER_MIN
            val current = getPoints(context)
            if (current >= needPoints) {
                spendPoints(context, needPoints)
                totalDeducted = needPoints
                newLastMs = lastMs + elapsedMin * RENTAL_MINUTE_MS
            } else {
                val affordableMin = current / RENTAL_RATE_PER_MIN
                val actualDeduct = affordableMin * RENTAL_RATE_PER_MIN
                if (actualDeduct > 0L) {
                    spendPoints(context, actualDeduct)
                    totalDeducted = actualDeduct
                }
                stopRental(context)
                return RentalTickResult(
                    active = false,
                    deducted = totalDeducted,
                    remainingMs = 0L,
                    endedReason = "Saldo hpoint habis — sewa games dihentikan."
                )
            }
        }

        if (nowMs >= endMs) {
            stopRental(context)
            endedReason = "Waktu sewa 12 jam selesai."
            return RentalTickResult(active = false, deducted = totalDeducted, remainingMs = 0L, endedReason = endedReason)
        }

        if (newLastMs != lastMs) {
            sp.edit().putLong(KEY_RENTAL_LAST_DEDUCT_MS, newLastMs).apply()
        }
        return RentalTickResult(
            active = true,
            deducted = totalDeducted,
            remainingMs = (endMs - nowMs).coerceAtLeast(0L)
        )
    }

    fun formatDuration(ms: Long): String {
        val totalMin = (ms / 60_000L).coerceAtLeast(0L)
        val hours = totalMin / 60L
        val mins = totalMin % 60L
        return if (hours > 0L) "${hours}j ${mins}m" else "${mins}m"
    }

    fun formatNumber(amount: Long): String {
        val sign = if (amount < 0L) "-" else ""
        val digits = abs(amount).toString()
        val sb = StringBuilder(digits.length + digits.length / 3)
        for (i in digits.indices) {
            if (i > 0 && (digits.length - i) % 3 == 0) {
                sb.append('.')
            }
            sb.append(digits[i])
        }
        return sign + sb.toString()
    }

    fun formatHpoint(amount: Long): String = "${formatNumber(amount)} $CURRENCY"
}
