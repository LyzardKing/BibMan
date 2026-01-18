package com.example.bibman.utils

/**
 * Simple fuzzy match using Levenshtein distance with a length-based threshold.
 * Returns true if the distance between `text` and `query` is within an allowed threshold.
 * Also returns true if `query` is a substring of `text` for quick hits.
 */
fun fuzzyMatch(text: String?, query: String): Boolean {
    if (text == null) return false
    val t = text.normalizeForSearch()
    val q = query.normalizeForSearch()
    if (q.isEmpty()) return true

    // quick substring hit
    if (t.contains(q)) return true

    // Tokenize both query and text into alphanumeric tokens (order-insensitive matching)
    val tokenRegex = "[^\\p{L}\\p{Nd}]+".toRegex()
    val qTokens = q.split(tokenRegex).filter { it.isNotBlank() }
    val tTokens = t.split(tokenRegex).filter { it.isNotBlank() }

    if (qTokens.isNotEmpty() && tTokens.isNotEmpty()) {
        // For each query token, require at least one matching token in the text
        val allMatch = qTokens.all { qt ->
            tTokens.any { tt ->
                // exact or contains
                if (tt == qt || tt.contains(qt) || qt.contains(tt)) return@any true
                // token-level fuzzy distance (more permissive for short tokens)
                val threshold = maxOf(1, qt.length / 4)
                val d = levenshteinDistanceLimited(tt, qt, threshold)
                d >= 0 && d <= threshold
            }
        }
        if (allMatch) return true
    }

    // Fallback to whole-string Levenshtein with a looser threshold
    val maxLen = maxOf(t.length, q.length)
    val threshold = maxOf(1, maxLen / 6)
    val dist = levenshteinDistanceLimited(t, q, threshold)
    return dist >= 0 && dist <= threshold
}

private fun levenshteinDistanceLimited(a: String, b: String, limit: Int): Int {
    val n = a.length
    val m = b.length
    if (n == 0) return if (m <= limit) m else limit + 1
    if (m == 0) return if (n <= limit) n else limit + 1

    val prev = IntArray(m + 1) { it }
    val cur = IntArray(m + 1)

    for (i in 1..n) {
        cur[0] = i
        var best = cur[0]
        val ai = a[i - 1]
        for (j in 1..m) {
            val cost = if (ai == b[j - 1]) 0 else 1
            val v = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            cur[j] = v
            if (v < best) best = v
        }
        if (best > limit) return limit + 1
        System.arraycopy(cur, 0, prev, 0, m + 1)
    }
    return prev[m]
}
