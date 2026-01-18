package com.example.bibman.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.bibman.SettingsHelper
import com.example.bibman.UiScale

@Composable
fun SettingsScreen(
    currentScale: String,
    onScaleChange: (String) -> Unit,
    eInkMode: Boolean,
    onEInkChange: (Boolean) -> Unit,
    onClearOverride: () -> Unit,
    onClose: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))

        Text("Display Scale", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(8.dp))
        val scales = listOf("small", "normal", "large", "larger")
        Column {
            scales.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    RadioButton(selected = (s == currentScale || (s=="normal" && currentScale=="normal")), onClick = { onScaleChange(s) })
                    Spacer(Modifier.width(8.dp))
                    Text(text = when(s) {
                        "small" -> "Small"
                        "normal" -> "Normal"
                        "large" -> "Large"
                        "larger" -> "Larger"
                        else -> s
                    })
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Text("E-ink Mode Override", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Enable override", modifier = Modifier.weight(1f))
            Switch(checked = eInkMode, onCheckedChange = { onEInkChange(it) })
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = { onClearOverride() }) { Text("Clear override (auto-detect)") }

        Spacer(Modifier.height(20.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onClose) { Text("Close") }
        }
    }
}
