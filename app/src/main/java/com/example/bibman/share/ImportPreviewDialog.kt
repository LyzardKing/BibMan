package com.example.bibman.share

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun ImportPreviewScreen(
    initialBib: String,
    loading: Boolean,
    error: String?,
    onImport: (String) -> Unit,
    onCancel: () -> Unit
) {
    var bibText by remember { mutableStateOf(initialBib) }
    var importing by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(modifier = Modifier.fillMaxWidth(0.9f).padding(vertical = 24.dp)) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(text = "Import Preview", style = MaterialTheme.typography.headlineSmall)
                Spacer(modifier = Modifier.height(12.dp))

                if (loading) {
                    Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (error != null) {
                    Text(text = "Error: $error", color = MaterialTheme.colorScheme.error)
                } else {
                    Column(modifier = Modifier
                        .heightIn(min = 120.dp, max = 360.dp)
                        .verticalScroll(rememberScrollState())) {
                        Text(text = bibText.ifBlank { "(No BibTeX detected)" }, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onCancel, enabled = !importing) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = {
                        importing = true
                        onImport(bibText)
                    }, enabled = !loading && !importing) { Text("Import") }
                }
            }
        }
    }
}
