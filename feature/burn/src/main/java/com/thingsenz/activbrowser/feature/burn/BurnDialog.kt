package com.thingsenz.activbrowser.feature.burn

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun BurnDialog(onBurn: (siteRules: Boolean, bookmarks: Boolean) -> Unit, onClose: () -> Unit) {
    var siteRules by remember { mutableStateOf(false) }
    var bookmarks by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onClose,
        icon = { Icon(Icons.Default.LocalFireDepartment, null) },
        title = { Text("Burn your data?") },
        text = {
            Column {
                Text(
                    "Closes all tabs and erases history, cookies, logins and site data in both engines. " +
                            "Downloads and the Safe Locker stay. This cannot be undone."
                )
                CheckRow("Also site permissions and rules", siteRules) { siteRules = !siteRules }
                CheckRow("Also bookmarks", bookmarks) { bookmarks = !bookmarks }
            }
        },
        confirmButton = {
            Button(
                onClick = { onClose(); onBurn(siteRules, bookmarks) },
                colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError),
            ) { Text("Burn") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, { onToggle() })
        Text(label)
    }
}

/** Covers the screen while data is erased, which also stops new taps. */
@Composable
fun BurningOverlay() {
    val size = remember { Animatable(0.3f) }
    LaunchedEffect(Unit) { size.animateTo(6f, tween(1200)) }
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(enabled = true) {}, Alignment.Center) {
        Icon(
            Icons.Default.LocalFireDepartment, "Erasing your data",
            Modifier.size(96.dp).scale(size.value), tint = Color(0xFFFF6D00),
        )
    }
}