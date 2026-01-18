package com.example.bibman.db

import android.content.Context
import android.util.Log
import com.example.bibman.dropbox.DropboxHelper
import com.example.bibman.utils.NetworkUtils
import java.io.File
import java.io.FileOutputStream

data class BibEntry(
    val id: Long,
    val title: String,
    val path: String = "",
    val fields: Map<String, String> = emptyMap()
) {
    val authors: String?
        get() = fields["author"] ?: fields["editor"]

    val comment: String?
        get() = fields["abstract"] ?: fields["note"] ?: fields["comment"]
}

object DatabaseHelper {
    // Local cache file prefix for downloaded .bib files
    private const val FILE_PREFIX = "library_"

    suspend fun init(context: Context, path: String, sharedLinkUrl: String? = null, libraryId: String = "default") {
        val appContext = context.applicationContext
        val localFile = File(appContext.filesDir, "$FILE_PREFIX$libraryId.bib")
        
        // If file exists, we're good for now (cache)
        if (localFile.exists()) return

        // If not connected and no cache, we can't do anything
        if (!NetworkUtils.isOnline(appContext)) {
            throw Exception("No internet connection and no local cache available.")
        }

        downloadLibrary(appContext, path, sharedLinkUrl, libraryId)
    }

    private suspend fun downloadLibrary(context: Context, path: String, sharedLinkUrl: String?, libraryId: String) {
        val localFile = File(context.filesDir, "$FILE_PREFIX$libraryId.bib")
        val remotePath = if (path.trim().endsWith(".bib", ignoreCase = true)) path.trim() else path.trimEnd('/') + "/bibliography.bib"

        try {
            FileOutputStream(localFile).use { out ->
                if (sharedLinkUrl != null) {
                    DropboxHelper.downloadFileFromSharedLink(context, sharedLinkUrl, remotePath, out)
                } else {
                    DropboxHelper.downloadFile(context, remotePath, out)
                }
            }
        } catch (e: Exception) {
            if (localFile.exists()) localFile.delete()
            throw e
        }
    }

    suspend fun reDownloadDatabase(context: Context, path: String, sharedLinkUrl: String? = null, libraryId: String = "default") {
        if (!NetworkUtils.isOnline(context)) {
            throw Exception("Cannot refresh: No internet connection.")
        }
        downloadLibrary(context, path, sharedLinkUrl, libraryId)
    }

    fun clearDatabase(context: Context, libraryId: String?) {
        if (libraryId == null) {
            context.filesDir.listFiles()?.forEach { f ->
                if (f.name.startsWith(FILE_PREFIX)) f.delete()
            }
        } else {
            val localFile = File(context.filesDir, "$FILE_PREFIX${libraryId}.bib")
            if (localFile.exists()) localFile.delete()
        }
    }

    fun getBooks(context: Context, libraryId: String): List<BibEntry> {
        val localFile = File(context.filesDir, "$FILE_PREFIX$libraryId.bib")
        if (!localFile.exists()) return emptyList()

        return try {
            val text = localFile.readText()
            parseBibtex(text)
        } catch (e: Exception) {
            Log.e("DatabaseHelper", "Error reading local bib file", e)
            emptyList()
        }
    }

    fun parseBibtexString(bib: String): List<BibEntry> = parseBibtex(bib)

    private fun parseBibtex(bib: String): List<BibEntry> {
        val entries = mutableListOf<BibEntry>()

        var p = 0
        val total = bib.length
        while (p < total) {
            val at = bib.indexOf('@', p)
            if (at < 0) break
            p = at + 1

            while (p < total && bib[p].isWhitespace()) p++
            while (p < total && bib[p].isLetter()) p++

            while (p < total && bib[p] != '{') p++
            if (p >= total) break
            p++ 

            val keyStart = p
            while (p < total && bib[p] != ',') p++
            if (p >= total) break
            val key = bib.substring(keyStart, p).trim()
            p++ 

            var depth = 1
            val bodyStart = p
            while (p < total && depth > 0) {
                val ch = bib[p]
                if (ch == '{') depth++
                else if (ch == '}') depth--
                p++
            }
            val bodyEnd = p - 1
            if (bodyEnd < bodyStart) continue
            val body = bib.substring(bodyStart, bodyEnd)

            val fieldMap = mutableMapOf<String, String>()
            var i = 0
            val len = body.length
            while (i < len) {
                while (i < len && (body[i].isWhitespace() || body[i] == ',')) i++
                if (i >= len) break
                val nameStart = i
                while (i < len && (body[i].isLetterOrDigit() || body[i] == '_' || body[i] == '-')) i++
                if (i >= len) break
                val name = body.substring(nameStart, i).trim().lowercase()
                while (i < len && body[i] != '=') i++
                if (i >= len) break
                i++ 
                while (i < len && body[i].isWhitespace()) i++
                if (i >= len) break

                var value: String
                when (body[i]) {
                    '{' -> {
                        var d = 0
                        val vStart = i
                        while (i < len) {
                            if (body[i] == '{') d++
                            else if (body[i] == '}') {
                                d--
                                if (d == 0) { i++; break }
                            }
                            i++
                        }
                        value = body.substring(vStart, i).trim()
                        if (value.startsWith("{") && value.endsWith("}")) value = value.substring(1, value.length - 1)
                    }
                    '"' -> {
                        val vStart = i
                        i++
                        while (i < len) {
                            if (body[i] == '"') { i++; break }
                            if (body[i] == '\\' && i + 1 < len) i += 2 else i++
                        }
                        value = body.substring(vStart, i).trim()
                        if (value.startsWith("\"") && value.endsWith("\"")) value = value.substring(1, value.length - 1)
                    }
                    else -> {
                        val vStart = i
                        while (i < len && body[i] != ',') i++
                        value = body.substring(vStart, i).trim()
                    }
                }

                if (name.isNotBlank()) fieldMap[name] = value
            }

            val title = fieldMap["title"] ?: key
            val cleanTitle = title.replace("{", "").replace("}", "")
            val id = key.hashCode().toLong() and 0xffffffffL
            val entry = BibEntry(id = id, title = cleanTitle, path = "", fields = fieldMap.toMap())
            entries.add(entry)
        }

        return entries
    }
}
