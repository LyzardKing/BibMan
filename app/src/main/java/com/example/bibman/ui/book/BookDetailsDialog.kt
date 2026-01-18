package com.example.bibman.ui.book

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.util.Log
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import com.example.bibman.UiScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.bibman.model.Library
import com.example.bibman.dropbox.DropboxFileProvider
import com.example.bibman.db.BibEntry
import com.example.bibman.dropbox.DropboxHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.provider.MediaStore
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.net.Uri
import android.os.Build
import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.app.Notification
import androidx.compose.material.icons.automirrored.filled.OpenInNew

import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri

@SuppressLint("UseKtx")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookDetailsDialog(
    book: BibEntry,
    library: Library,
    onDismissRequest: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val libraryPath = library.dropboxPath

    val scaleFactor = UiScale.scale

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val baseDensity = LocalDensity.current
        val scaledDensity = remember(baseDensity, scaleFactor) {
            Density(density = baseDensity.density * scaleFactor, fontScale = baseDensity.fontScale * scaleFactor)
        }

        CompositionLocalProvider(LocalDensity provides scaledDensity) {
            Card(
                modifier = Modifier.fillMaxWidth(0.9f).padding(vertical = 24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                shape = MaterialTheme.shapes.extraLarge
        ) {
            Column(modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState())) {
                // Title and Authors
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                book.authors?.let {
                    Text(
                            text = it,
                            style = MaterialTheme.typography.bodyLarge,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.secondary
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

                // Metadata Section - show all BibEntry fields
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = "Metadata",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(text = "ID: ${book.id}", style = MaterialTheme.typography.bodySmall)
                    Text(text = "Path: ${book.path}", style = MaterialTheme.typography.bodySmall)
                    // Show all parsed BibTeX fields
                    book.fields.entries.sortedBy { it.key }.forEach { (k, v) ->
                        val keyLabel = k.replaceFirstChar { it.uppercase() }
                        when (k.lowercase()) {
                            "url" -> {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = "$keyLabel:", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    Text(text = v, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(3f))
                                    IconButton(onClick = {
                                        try {
                                            val intent = Intent(Intent.ACTION_VIEW).apply { data =
                                                v.trim().toUri() }
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "Could not open URL", Toast.LENGTH_SHORT).show()
                                        }
                                    }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open URL") }
                                }
                            }
                            "doi" -> {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = "$keyLabel:", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    Text(text = v, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(3f))
                                    IconButton(onClick = {
                                        try {
                                            val doiVal = v.trim().trim('{', '}')
                                            val doiUrl = if (doiVal.startsWith("http")) doiVal else "https://doi.org/${doiVal}"
                                            val intent = Intent(Intent.ACTION_VIEW).apply { data =
                                                doiUrl.toUri() }
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "Could not open DOI", Toast.LENGTH_SHORT).show()
                                        }
                                    }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open DOI") }
                                }
                            }
                            "file" -> {
                                // state for file chooser dialog
                                var showFileDialog by remember { mutableStateOf(false) }
                                var fileDialogOptions by remember { mutableStateOf<List<String>>(emptyList()) }
                                var fileDialogSharedLink by remember { mutableStateOf<String?>(null) }

                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = "$keyLabel:", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    Text(text = v, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(3f))
                                    IconButton(onClick = {
                                        // Parse common JabRef file field formats and open via Dropbox provider
                                        val fileNames = com.example.bibman.utils.FileFieldParser.parseFileFieldValue(v)
                                        fileDialogOptions = fileNames
                                        fileDialogSharedLink = null
                                        if (fileNames.size == 1) {
                                            val fileName = fileNames.first()
                                            val ext = fileName.substringAfterLast('.', "pdf")
                                            try {
                                                openFileWithIntent(context, libraryPath, fileName, ext, null, scope)
                                            } catch (e: Exception) {
                                                Toast.makeText(context, "Could not open file", Toast.LENGTH_SHORT).show()
                                            }
                                        } else if (fileNames.isNotEmpty()) {
                                            showFileDialog = true
                                        } else {
                                            Toast.makeText(context, "No PDF file found in entry", Toast.LENGTH_SHORT).show()
                                        }
                                    }) { Icon(Icons.Default.Download, contentDescription = "Open file") }
                                }

                                if (showFileDialog) {
                                    AlertDialog(
                                        onDismissRequest = { showFileDialog = false },
                                        title = { Text("Choose file to open") },
                                        text = {
                                            Column {
                                                fileDialogOptions.forEach { fname ->
                                                    TextButton(onClick = {
                                                        val ext = fname.substringAfterLast('.', "pdf")
                                                        try {
                                                            openFileWithIntent(context, libraryPath, fname, ext, fileDialogSharedLink, scope)
                                                        } catch (e: Exception) {
                                                            Toast.makeText(context, "Could not open file", Toast.LENGTH_SHORT).show()
                                                        }
                                                        showFileDialog = false
                                                    }) { Text(fname) }
                                                }
                                            }
                                        },
                                        confirmButton = {
                                            TextButton(onClick = { showFileDialog = false }) { Text("Cancel") }
                                        }
                                    )
                                }
                            }
                            else -> {
                                Text(text = "$keyLabel: $v", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Bottom Action
                Button(
                        onClick = onDismissRequest,
                        modifier = Modifier.align(Alignment.End),
                        contentPadding = PaddingValues(horizontal = 24.dp)
                ) { Text("Close") }
}
            }
        }
    }
}

private fun openFileWithIntent(
    context: Context,
    dropboxPath: String,
    fileName: String,
    extension: String,
    sharedLinkUrl: String?,
    scope: CoroutineScope
) {
    try {
        // Better MimeType detection using Android standard MimeTypeMap
        val mimeType =
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                        ?: "application/octet-stream"

        // Create a content URI using the DropboxFileProvider
        // The actual download will happen when the user selects an app and it tries to read the file
        val contentUri = DropboxFileProvider.createUri(
            authority = context.packageName,
            dropboxPath = dropboxPath,
            fileName = fileName,
            format = extension,
            mimeType = mimeType,
            sharedLinkUrl = sharedLinkUrl
        )

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = ClipData.newRawUri("", contentUri)
        }

        // Grant URI permission to all resolved activities so external apps can open the provider URI
        try {
            val pm = context.packageManager
            val res = pm.queryIntentActivities(intent, 0)
            for (ri in res) {
                try {
                    context.grantUriPermission(ri.activityInfo.packageName, contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) { }
            }
        } catch (_: Exception) { }

        val chooser = Intent.createChooser(intent, "Read with...")
        chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(chooser)
        } catch (e: ActivityNotFoundException) {
            Log.w("BookDetails", "No app found to open file, saving to Downloads instead: ${e.message}")
            scope.launch {
                saveFileToDownloads(context, dropboxPath, fileName, extension, sharedLinkUrl, mimeType)
            }
        } catch (e: Exception) {
            Log.e("BookDetails", "Error launching chooser: ${e.message}")
            Toast.makeText(context, "Could not open file: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    } catch (e: Exception) {
        Log.e("BookDetails", "Error opening file: ${e.message}")
        Toast.makeText(context, "Could not open file: ${e.localizedMessage}", Toast.LENGTH_LONG)
                .show()
    }
}

private suspend fun saveFileToDownloads(
        context: Context,
        dropboxPath: String,
        fileName: String,
        extension: String,
        sharedLinkUrl: String?,
        mimeType: String
) {
    val displayName = "${fileName}.${extension.lowercase()}"
    val resolver = context.contentResolver
    val channelId = "bibmanbox_downloads"
    val notificationId = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
    var savedUri: Uri? = null
    try {
        // Show an indeterminate downloading notification
        withContext(Dispatchers.Main) {
            val name = "Downloads"
            val chan = NotificationChannel(channelId, name, NotificationManager.IMPORTANCE_LOW)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(chan)

            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Downloading $displayName")
                .setOnlyAlertOnce(true)
                .setProgress(0, 0, true)

            notifyWithPermission(context, notificationId, builder.build())
        }

        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }

            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values)
            savedUri = uri

            if (uri == null) {
                throw Exception("Failed to create download entry")
            }

            resolver.openOutputStream(uri).use { out ->
                if (out == null) throw Exception("Could not open output stream for Downloads")
                if (sharedLinkUrl != null) {
                    DropboxHelper.downloadFileFromSharedLink(context, sharedLinkUrl, dropboxPath, out)
                } else {
                    DropboxHelper.downloadFile(context, dropboxPath, out)
                }
            }

            // Mark as not pending
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
        }
        // Update notification to completed and add tap action to open file
        withContext(Dispatchers.Main) {
            val openIntent = if (savedUri != null) {
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(savedUri, mimeType)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else null

            val pending = if (openIntent != null) {
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                PendingIntent.getActivity(context, notificationId, openIntent, flags)
            } else null

            val doneBuilder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Download complete")
                .setContentText(displayName)
                .setOnlyAlertOnce(true)
                .setProgress(0, 0, false)

            if (pending != null) doneBuilder.setContentIntent(pending)

            notifyWithPermission(context, notificationId, doneBuilder.build())

            Toast.makeText(context, "Saved to Downloads: $displayName", Toast.LENGTH_LONG).show()
        }
    } catch (e: Exception) {
        Log.e("BookDetails", "Failed to save to Downloads: ${e.message}", e)
        withContext(Dispatchers.Main) {
            val failBuilder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("Download failed")
                .setContentText(displayName)
                .setOnlyAlertOnce(true)
            notifyWithPermission(context, notificationId, failBuilder.build())

            Toast.makeText(context, "Could not save file: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }
}

private fun notifyWithPermission(context: Context, id: Int, notification: Notification) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                NotificationManagerCompat.from(context).notify(id, notification)
            } else {
                Log.w("BookDetails", "POST_NOTIFICATIONS permission not granted; skipping notification")
            }
        } else {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    } catch (e: SecurityException) {
        Log.w("BookDetails", "Notification failed due to missing permission: ${e.message}")
    }

}

// Parser moved to `com.example.bibman.utils.FileFieldParser` for reuse and testing.
// Parser moved to `com.example.bibman.utils.FileFieldParser` for reuse and testing.

