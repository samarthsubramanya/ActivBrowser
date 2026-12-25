package com.thingsenz.activbrowser.feature.settings

import android.app.role.RoleManager
import androidx.annotation.RawRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Https
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thingsenz.activbrowser.core.data.EngineKind
import com.thingsenz.activbrowser.core.data.SearchEngine
import com.thingsenz.activbrowser.core.data.SiteFeature
import com.thingsenz.activbrowser.core.data.SiteRule
import com.thingsenz.activbrowser.core.data.TEXT_SCALES
import com.thingsenz.activbrowser.core.data.ThemeMode
import com.thingsenz.activbrowser.core.data.ToolbarAction
import com.thingsenz.activbrowser.core.data.decision
import com.thingsenz.activbrowser.core.ui.IconAction
import com.thingsenz.activbrowser.core.ui.MenuItem
import com.thingsenz.activbrowser.core.ui.MenuSwitch
import com.thingsenz.activbrowser.core.ui.ScreenFrame
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, @RawRes licenses: Int, onBack: () -> Unit) {
    val loaded by viewModel.settings.collectAsStateWithLifecycle()
    val settings = loaded ?: return
    val siteRules by viewModel.siteRules.collectAsStateWithLifecycle()
    val update = viewModel::update

    val context = LocalContext.current
    val roles = remember { context.getSystemService(RoleManager::class.java) }
    var isDefault by remember { mutableStateOf(roles.isRoleHeld(RoleManager.ROLE_BROWSER)) }
    val askForRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = roles.isRoleHeld(RoleManager.ROLE_BROWSER)
    }

    val scroll = rememberScrollState() // up here, so that coming back from About keeps your place
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    if (aboutOpen) {
        AboutScreen(licenses, onBack = { aboutOpen = false })
        return
    }

    ScreenFrame("Settings", onBack = onBack) {
        Column(Modifier.verticalScroll(scroll)) {
            if (!isDefault && roles.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                MenuItem(Icons.Default.Public, "Make this your default browser") {
                    askForRole.launch(roles.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
                }
            }
            Section("Engine")
            Choice("Engine for new tabs", EngineKind.entries, settings.engine, { it.label }) { e -> update { it.copy(engine = e) } }
            Choice("Search engine", SearchEngine.entries, settings.search, { it.label }) { e -> update { it.copy(search = e) } }

            Section("Look")
            Choice("Theme", ThemeMode.entries, settings.themeMode, { it.label }) { m -> update { it.copy(themeMode = m) } }
            MenuSwitch(Icons.Default.DarkMode, "Pure black", settings.amoled, "In dark theme; saves power on OLED screens") {
                update { it.copy(amoled = !it.amoled) }
            }
            MenuSwitch(Icons.Default.Palette, "Colours from wallpaper", settings.dynamicColor, "Android 12 and newer") {
                update { it.copy(dynamicColor = !it.dynamicColor) }
            }
            if (!settings.dynamicColor) {
                Box(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(12.dp)
                        .background(Brush.horizontalGradient((0..360 step 30).map { Color.hsl(it.toFloat(), .7f, .55f) }), CircleShape)
                )
                Amount("Accent colour", settings.accentHue, 0f..360f, { "${it.roundToInt()}°" }) { v -> update { it.copy(accentHue = v) } }
            }
            Amount("Corner roundness", settings.cornerRadius.toFloat(), 0f..28f, { "${it.roundToInt()}" }) { v ->
                update { it.copy(cornerRadius = v.roundToInt()) }
            }
            Amount("Home page columns", settings.homeColumns.toFloat(), 3f..6f, { "${it.roundToInt()}" }, steps = 2) { v ->
                update { it.copy(homeColumns = v.roundToInt()) }
            }

            Section("Toolbar")
            MenuSwitch(Icons.Default.VerticalAlignBottom, "Address bar at the bottom", settings.barAtBottom) {
                update { it.copy(barAtBottom = !it.barAtBottom) }
            }
            ToolbarButtons(settings.toolbar) { action ->
                update { it.copy(toolbar = if (action in it.toolbar) it.toolbar - action else it.toolbar + action) }
            }

            Section("Pages")
            Amount("Text size", settings.textScale.toFloat(), TEXT_SCALES.first.toFloat()..TEXT_SCALES.last.toFloat(), { "${it.roundToInt()}%" }) { v ->
                update { it.copy(textScale = v.roundToInt()) }
            }

            Section("Privacy")
            MenuSwitch(Icons.Default.Block, "Block ads and trackers", settings.adBlock) { update { it.copy(adBlock = !it.adBlock) } }
            MenuItem(Icons.Default.Update, "Update the block list") { viewModel.updateBlockList() }
            MenuSwitch(Icons.Default.Https, "Always use secure connections", settings.httpsOnly) {
                update { it.copy(httpsOnly = !it.httpsOnly) }
            }
            MenuSwitch(Icons.Default.LocalFireDepartment,"Burn at every start", settings.burnOnStart, "Erases tabs, history and site data each time the app starts fresh") {
                update {it.copy(burnOnStart = !it.burnOnStart)}
            }

            if (siteRules.isNotEmpty()) Section("Sites")
            siteRules.forEach { SiteRuleRow(it, onReset = { viewModel.deleteSiteRule(it.host) }) }

            Section("About")
            MenuItem(Icons.Default.Info, "About ActivBrowser", "Version, permissions and licenses") { aboutOpen = true }
        }
    }
}

@Composable
internal fun Section(title: String) = Text(
    title, Modifier.padding(start = 16.dp, top = 24.dp, bottom = 4.dp),
    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
)

@Composable
private fun <T> Choice(title: String, options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(title)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { FilterChip(it == selected, { onPick(it) }, { Text(label(it)) }) }
        }
    }
}

/** Saves only when you let go, instead of writing to disk for every pixel of movement. */
@Composable
private fun Amount(
    title: String, value: Float, range: ClosedFloatingPointRange<Float>, label: (Float) -> String,
    steps: Int = 0, onChange: (Float) -> Unit,
) {
    var dragged by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(title)
            Text(label(dragged), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(dragged, { dragged = it }, valueRange = range, steps = steps, onValueChangeFinished = { onChange(dragged) })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolbarButtons(selected: Set<ToolbarAction>, onToggle: (ToolbarAction) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Buttons next to the address")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolbarAction.entries.forEach { FilterChip(it in selected, { onToggle(it) }, { Text(it.label) }) }
        }
    }
}

@Composable
private fun SiteRuleRow(rule: SiteRule, onReset: () -> Unit) {
    val parts = buildList {
        if (rule.adBlockOff) add("ads allowed")
        SiteFeature.entries.forEach { feature ->
            rule.decision(feature)?.let { add("${feature.label} ${if (it) "allowed" else "blocked"}") }
        }
    }
    ListItem(
        headlineContent = { Text(rule.host) },
        supportingContent = { Text(parts.joinToString(", ").ifEmpty { "No special rules" }) },
        trailingContent = { IconAction(Icons.Default.Delete, "Reset", onClick = onReset) },
    )
}