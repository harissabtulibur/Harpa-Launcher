package com.harissabtulibur.harpalauncher.ui.games

import android.content.Context

object HarpaGamesStore {
    private const val PREFS = "harpa_games_prefs"
    private const val KEY_POINTS = "virtual_points"
    private const val KEY_PINBALL_HIGH = "pinball_high_score"
    private const val DEFAULT_POINTS = 1000L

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
}
