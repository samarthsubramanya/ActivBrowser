package com.thingsenz.activbrowser.feature.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.annotation.RawRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.mikepenz.aboutlibraries.ui.compose.android.produceLibraries
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import com.thingsenz.activbrowser.core.ui.IconAction
import com.thingsenz.activbrowser.core.ui.ScreenFrame

@Composable
internal fun AboutScreen(@RawRes licenses: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    var licensesOpen by rememberSaveable { mutableStateOf(false) }
    if (licensesOpen) {
        ScreenFrame("Open source licenses", onBack = { licensesOpen = false }) {
            val libraries by produceLibraries(licenses)
            LibrariesContainer(libraries, Modifier.fillMaxSize())
        }
        return
    }

    val logo = remember { context.packageManager.getApplicationIcon(context.packageName).toBitmap(384, 384).asImageBitmap() }
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }

    ScreenFrame("About", onBack = onBack, actions = {
        IconAction(Icons.Default.Info, "App info") {
            val uri = Uri.fromParts("package", context.packageName, null)
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
        }
    }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(logo, null, Modifier.padding(top = 32.dp, bottom = 16.dp).size(96.dp))
            Text("ActivBrowser", style = MaterialTheme.typography.headlineSmall)
            Text("Version $version", color = MaterialTheme.colorScheme.onSurfaceVariant)

            Column(Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 16.dp)) {
                Section("Optional permissions")
                Text(
                    "ActivBrowser works without these. It asks only when a website wants to use them.",
                    Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Permission(Icons.Default.PhotoCamera, "Camera", "For websites you allow, such as video calls")
                Permission(Icons.Default.Mic, "Microphone", "For websites you allow to record sound")
                Permission(Icons.Default.LocationOn, "Location", "For websites you allow to know where you are, such as maps")
            }
            TextButton(onClick = { licensesOpen = true }, Modifier.padding(bottom = 24.dp)) { Text("Open source licenses") }
        }
    }
}

@Composable
private fun Permission(icon: ImageVector, name: String, reason: String) = ListItem(
    headlineContent = { Text(name) },
    supportingContent = { Text(reason) },
    leadingContent = { Icon(icon, null) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
)
