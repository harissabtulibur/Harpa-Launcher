package com.harissabtulibur.harislauncher.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

/**
 * Konverter satuan dan mata uang estimasi offline untuk Unified Search.
 * Contoh: "10 km to m", "25 c ke f", "2 gb to mb", "50 usd to idr".
 */
object QuickConvertHelper {

    data class ConvertResult(
        val expression: String,
        val formattedResult: String,
        val note: String? = null
    )

    private val PATTERN = Regex("^(-?\\d+(?:[.,]\\d+)?)\\s*([a-z]+)\\s+(?:to|ke|in|=)\\s*([a-z]+)$")

    private val LENGTH_MAP = mapOf(
        "mm" to 0.001,
        "cm" to 0.01,
        "m" to 1.0,
        "km" to 1000.0,
        "in" to 0.0254,
        "ft" to 0.3048,
        "mi" to 1609.344
    )

    private val WEIGHT_MAP = mapOf(
        "mg" to 0.001,
        "g" to 1.0,
        "kg" to 1000.0,
        "oz" to 28.3495,
        "lb" to 453.592
    )

    private val DATA_MAP = mapOf(
        "b" to 1.0,
        "kb" to 1024.0,
        "mb" to 1024.0 * 1024.0,
        "gb" to 1024.0 * 1024.0 * 1024.0,
        "tb" to 1024.0 * 1024.0 * 1024.0 * 1024.0
    )

    private val CURRENCY_MAP = mapOf(
        "idr" to 1.0,
        "rp" to 1.0,
        "usd" to 16000.0,
        "eur" to 17300.0,
        "sgd" to 11900.0,
        "jpy" to 105.0,
        "myr" to 3600.0
    )

    fun evaluate(raw: String): ConvertResult? {
        val match = PATTERN.matchEntire(raw.trim().lowercase(Locale.ROOT)) ?: return null
        val value = match.groupValues[1].replace(",", ".").toDoubleOrNull() ?: return null
        val from = match.groupValues[2]
        val to = match.groupValues[3]
        if (from == to || value.isNaN() || value.isInfinite()) return null

        val tempUnits = setOf("c", "f", "k")
        if (from in tempUnits && to in tempUnits) {
            val celsius = when (from) {
                "c" -> value
                "f" -> (value - 32.0) * 5.0 / 9.0
                else -> value - 273.15
            }
            val out = when (to) {
                "c" -> celsius
                "f" -> celsius * 9.0 / 5.0 + 32.0
                else -> celsius + 273.15
            }
            val label = when (to) {
                "c" -> "°C"
                "f" -> "°F"
                else -> "K"
            }
            return ConvertResult(
                expression = raw.trim(),
                formattedResult = "${formatNumber(out, 2)} $label"
            )
        }

        val tables = listOf(
            Triple(LENGTH_MAP, null, 4),
            Triple(WEIGHT_MAP, null, 4),
            Triple(DATA_MAP, null, 4),
            Triple(CURRENCY_MAP, "Kurs estimasi offline", 2)
        )

        for ((map, note, maxFrac) in tables) {
            val fromFactor = map[from]
            val toFactor = map[to]
            if (fromFactor != null && toFactor != null) {
                val out = (value * fromFactor) / toFactor
                val unit = if (to == "rp") "IDR" else to.uppercase(Locale.ROOT)
                return ConvertResult(
                    expression = raw.trim(),
                    formattedResult = "${formatNumber(out, maxFrac)} $unit",
                    note = note
                )
            }
        }

        return null
    }

    private fun formatNumber(value: Double, maxFractionDigits: Int): String {
        val clean = if (abs(value) < 1e-12) 0.0 else value
        val symbols = DecimalFormatSymbols(Locale("id", "ID"))
        val pattern = if (maxFractionDigits <= 2) "#,##0.##" else "#,##0.####"
        return DecimalFormat(pattern, symbols).format(clean)
    }
}
