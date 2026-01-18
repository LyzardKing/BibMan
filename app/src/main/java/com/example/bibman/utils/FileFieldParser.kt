package com.example.bibman.utils

/**
 * Parse JabRef/BibTeX `file` field values.
 * Returns a pair of (list of PDF filenames/paths, optional shared link URL).
 */
object FileFieldParser {
    fun parseFileFieldValue(raw: String): ArrayList<String> {
        val trimmed = raw.trim()
        val parts = ArrayList<String>()
        val sb = StringBuilder()
        var i = 0
        while (i < trimmed.length) {
            val c = trimmed[i]
            if (c == '\\' && i + 1 < trimmed.length) {
                // Unescape next character (handles \\: \/, \: etc.)
                sb.append(trimmed[i + 1])
                i += 2
                continue
            }
            if (c == ':' || c == ';') {
                val token = sb.toString().trim()
                if (token.isNotEmpty()) parts.add(token)
                sb.clear()
                i++
                continue
            }
            sb.append(c)
            i++
        }
        val last = sb.toString().trim()
        if (last.isNotEmpty()) parts.add(last)

        val pdfFiles = ArrayList<String>()

        for (p in parts) {
            val t = p.trim().trim('{', '}')
            val lower = t.lowercase()
            val idx = lower.lastIndexOf(".pdf")
            if (idx >= 0) {
                var candidate = t.substring(0, idx + 4).trim()
                if (candidate.isNotEmpty() && candidate.lowercase().endsWith(".pdf")) {
                    // Escape forward slashes in output so downstream consumers
                    // can treat '/' safely in single-token filenames
                    candidate = candidate.replace("/", "\\/")
                    if (!pdfFiles.contains(candidate)) pdfFiles.add(candidate)
                }
            }
        }

        return pdfFiles
    }
}
