package com.harissabtulibur.harpalauncher.util

import java.util.Locale

data class DirectUrlResult(
    val displayUrl: String,
    val fullUrl: String
)

object FuzzySearchHelper {

    private val DIRECT_URL_REGEX = Regex(
        pattern = "^(?:https?://)?([a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+)(:\\d{1,5})?(/\\S*)?$",
        option = RegexOption.IGNORE_CASE
    )

    fun detectDirectUrl(raw: String): DirectUrlResult? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.contains(' ')) return null
        if (!DIRECT_URL_REGEX.matches(trimmed)) return null

        val withoutProto = trimmed
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("HTTPS://")
            .removePrefix("HTTP://")
        val host = withoutProto.substringBefore('/').substringBefore('?').substringBefore(':')
        val tld = host.substringAfterLast('.', "")
        if (tld.length < 2 || tld.all { it.isDigit() }) return null

        val fullUrl = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return DirectUrlResult(displayUrl = withoutProto, fullUrl = fullUrl)
    }

    fun fuzzyScore(query: String, target: String): Int {
        val q = query.trim().lowercase(Locale.ROOT)
        val t = target.lowercase(Locale.ROOT)
        if (q.isEmpty()) return 1
        if (t == q) return 100
        if (t.startsWith(q)) return 90
        if (t.contains(q)) return 75

        // Ordered subsequence match (e.g., "whtsp" -> "whatsapp")
        var qi = 0
        var ti = 0
        var consecutive = 0
        var bonus = 0
        while (qi < q.length && ti < t.length) {
            if (q[qi] == t[ti]) {
                if (consecutive > 0) bonus += 4
                consecutive++
                qi++
            } else {
                consecutive = 0
            }
            ti++
        }
        if (qi == q.length) {
            return (40 + bonus - (t.length - q.length).coerceAtMost(20)).coerceAtLeast(20)
        }

        // Small typo tolerance per word
        if (q.length >= 3) {
            val maxDist = if (q.length <= 4) 1 else 2
            val words = t.split(Regex("[\\s._-]+"))
            for (w in words) {
                if (w.isEmpty()) continue
                val d = levenshtein(q, w.take(q.length + maxDist))
                if (d <= maxDist) {
                    return 35 - d * 10
                }
            }
        }
        return 0
    }

    fun fuzzyMatch(query: String, target: String): Boolean = fuzzyScore(query, target) > 0

    private fun levenshtein(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        if (m == 0) return n
        if (n == 0) return m
        val prev = IntArray(n + 1) { it }
        val curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
            }
            curr.copyInto(prev)
        }
        return prev[n]
    }
}
