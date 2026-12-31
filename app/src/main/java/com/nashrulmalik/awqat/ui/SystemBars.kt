package com.nashrulmalik.awqat.ui

import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge

/** Lets the app's own colours reach the edges. Android would lay a pale strip under the three buttons, if there are any. */
fun ComponentActivity.fillScreen() {
    enableEdgeToEdge()
    window.isNavigationBarContrastEnforced = false
}
