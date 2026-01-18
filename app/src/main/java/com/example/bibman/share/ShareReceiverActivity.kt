package com.example.bibman.share

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.example.bibman.ui.theme.BibManTheme
import com.example.bibman.db.DatabaseHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.regex.Pattern

class ShareReceiverActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) {
            finish(); return
        }

        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            if (shared.isNullOrBlank()) {
                Toast.makeText(this, "No text to import", Toast.LENGTH_SHORT).show()
                finish(); return
            }

            val url = extractUrl(shared)

            if (url == null) {
                // Treat the shared text as BibTeX (or raw text) and show preview immediately
                val bibText = extractBibtex(shared) ?: shared
                setContent {
                    BibManTheme {
                        ImportPreviewScreen(
                            initialBib = bibText,
                            loading = false,
                            error = null,
                            onImport = { text ->
                                lifecycleScope.launch {
                                    try {
                                        val current = com.example.bibman.SettingsHelper.getCurrentLibrary(this@ShareReceiverActivity)
                                        DatabaseHelper.appendBibtex(
                                            applicationContext,
                                            text,
                                            "default",
                                            remoteLibraryPath = current?.dropboxPath,
                                            sharedLinkUrl = current?.sharedLinkUrl
                                        )
                                        val entries = DatabaseHelper.parseBibtexString(text)
                                        Toast.makeText(this@ShareReceiverActivity, "Imported ${entries.size} entry(ies)", Toast.LENGTH_LONG).show()
                                    } catch (e: Exception) {
                                        Toast.makeText(this@ShareReceiverActivity, "Import failed: ${e.message}", Toast.LENGTH_LONG).show()
                                    } finally {
                                        finish()
                                    }
                                }
                            },
                            onCancel = {
                                finish()
                            }
                        )
                    }
                }
            } else {
                // Fetch content, then show a preview dialog allowing user to import or cancel
                lifecycleScope.launch {
                    var fetchedContent: String? = null
                    var bibText: String? = null
                    var fetchError: String? = null
                    try {
                        fetchedContent = fetchUrl(url)
                        bibText = extractBibtex(fetchedContent)
                        if (bibText == null) {
                            fetchError = "No BibTeX detected at URL"
                        }
                    } catch (e: Exception) {
                        fetchError = e.message ?: "Fetch failed"
                    }

                    // Present UI for preview and import
                    setContent {
                        BibManTheme {
                            ImportPreviewScreen(
                                initialBib = bibText ?: "",
                                loading = (bibText == null && fetchError == null),
                                error = fetchError,
                                onImport = { text ->
                                    lifecycleScope.launch {
                                        try {
                                            val current = com.example.bibman.SettingsHelper.getCurrentLibrary(this@ShareReceiverActivity)
                                            DatabaseHelper.appendBibtex(
                                                applicationContext,
                                                text,
                                                "default",
                                                remoteLibraryPath = current?.dropboxPath,
                                                sharedLinkUrl = current?.sharedLinkUrl
                                            )
                                            val entries = DatabaseHelper.parseBibtexString(text)
                                            Toast.makeText(this@ShareReceiverActivity, "Imported ${entries.size} entry(ies)", Toast.LENGTH_LONG).show()
                                        } catch (e: Exception) {
                                            Toast.makeText(this@ShareReceiverActivity, "Import failed: ${e.message}", Toast.LENGTH_LONG).show()
                                        } finally {
                                            finish()
                                        }
                                    }
                                },
                                onCancel = {
                                    finish()
                                }
                            )
                        }
                    }
                }
            }
        } else {
            finish()
        }
    }

    private fun extractUrl(text: String): String? {
        val matcher = Patterns.WEB_URL.matcher(text)
        return if (matcher.find()) matcher.group() else null
    }

    private suspend fun fetchUrl(urlStr: String): String = withContext(Dispatchers.IO) {
        val url = URL(urlStr)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 15_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "BibMan/1.0")
        }

        try {
            val code = conn.responseCode
            val stream = if (code in 200..399) conn.inputStream else conn.errorStream ?: conn.inputStream
            BufferedReader(InputStreamReader(stream)).use { br ->
                val sb = StringBuilder()
                var line: String?
                while (br.readLine().also { line = it } != null) {
                    sb.append(line).append('\n')
                }
                sb.toString()
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun extractBibtex(content: String): String? {
        // 1. If content-type looked like bibtex it's likely already bibtex
        if (content.contains("@article") || content.contains("@book") || content.contains("@misc") || content.contains("@inproceedings")) {
            // Attempt to extract from first @ to matching brace
            val at = content.indexOf('@')
            if (at >= 0) {
                // try to be generous and return from first @ to end
                return content.substring(at).trim()
            }
        }

        // 2. Try to find bibtex inside <pre> tags
        val prePattern = Pattern.compile("(?s)<pre[^>]*>(.*?)</pre>", Pattern.CASE_INSENSITIVE)
        val m = prePattern.matcher(content)
        while (m.find()) {
            val inside = m.group(1)
            if (inside == null) continue
            if (inside.contains("@article") || inside.contains("@book") || inside.contains("@misc")) {
                return inside.trim()
            }
        }

        // 3. Last resort: look for lines starting with @
        val idx = content.indexOf('\n' + "@")
        if (idx >= 0) return content.substring(idx + 1).trim()

        return null
    }
}
