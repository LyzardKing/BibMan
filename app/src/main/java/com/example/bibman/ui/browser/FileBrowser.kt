package com.example.bibman.ui.browser

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dropbox.core.v2.files.FolderMetadata
import com.dropbox.core.v2.files.Metadata
import com.example.bibman.dropbox.DropboxHelper
import kotlinx.coroutines.launch

@Composable
fun FileBrowser(
    modifier: Modifier = Modifier,
    onPathSelected: (String) -> Unit
) {
    var currentPath by remember { mutableStateOf("") }
    var files by remember { mutableStateOf<List<Metadata>>(emptyList()) }
    var selectedFilePath by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(currentPath) {
        scope.launch {
            val result = DropboxHelper.listFolder(currentPath)
            // Show only folders and .bib files in the picker
            files = result?.entries?.filter {
                it is FolderMetadata || it.name.endsWith(".bib", ignoreCase = true)
            } ?: emptyList()
            // Auto-select the only .bib file if exactly one exists and nothing selected
            val bibs = files.filter { it.name.endsWith(".bib", ignoreCase = true) }
            if (bibs.size == 1 && selectedFilePath == null) {
                selectedFilePath = bibs.first().pathDisplay ?: bibs.first().name
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (currentPath.isNotEmpty()) {
                IconButton(onClick = {
                    currentPath = currentPath.substringBeforeLast("/", "")
                    selectedFilePath = null
                }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
            Text(text = currentPath.ifEmpty { "/" }, style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.weight(1f))
            Button(onClick = { selectedFilePath?.let { onPathSelected(it) } }, enabled = selectedFilePath != null) {
                Icon(Icons.Default.Check, contentDescription = "Select File")
                Spacer(modifier = Modifier.width(4.dp))
                Text("Select")
            }
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(files) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (it is FolderMetadata) {
                                currentPath = it.pathDisplay ?: ""
                                selectedFilePath = null
                            } else if (it.name.endsWith(".bib", ignoreCase = true)) {
                                selectedFilePath = it.pathDisplay ?: it.name
                            }
                        }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (it is FolderMetadata) Icons.Default.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(text = it.name)
                }
            }
        }
    }
}
