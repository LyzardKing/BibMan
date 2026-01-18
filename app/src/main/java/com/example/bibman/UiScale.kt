package com.example.bibman

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Global UI scale state. Set this once (from Activity) and read from anywhere.
 */
object UiScale {
    var scale by mutableStateOf(1f)
}
