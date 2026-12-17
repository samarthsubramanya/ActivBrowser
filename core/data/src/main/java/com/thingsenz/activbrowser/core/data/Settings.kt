package com.thingsenz.activbrowser.core.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.enums.enumEntries

enum class EngineKind(val label: String) {
    WEBVIEW("WebView"),
    GECKO("GeckoView")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class SearchEngine(val label: String, val queryUrl: String) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q="),
    GOOGLE("Google", "https://www.google.com/search?q="),
    BRAVE("Brave", "https://search.brave.com/search?q="),
    STARTPAGE("Startpage", "https://www.startpage.com/do/search?q="),
    BING("Bing", "https://www.bing.com/search?q="),
}

enum class ToolbarAction(val label: String) {
    BACK("Back"),
    FORWARD("Forward"),
    RELOAD("Reload"),
    HOME("Home"),
    READER("Reader"),
    BURN("Burn")
}


data class Settings(
    val engine: EngineKind = EngineKind.WEBVIEW,
    val search: SearchEngine = SearchEngine.DUCKDUCKGO,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val amoled: Boolean = false,
    val dynamicColor: Boolean = false,
    val accentHue: Float = 260f,
    val cornerRadius: Int = 16,
    val barAtBottom: Boolean = true,
    val toolbar: Set<ToolbarAction> = setOf(ToolbarAction.HOME),
    val homeColumns: Int = 4,
    val adBlock: Boolean = true,
    val httpsOnly: Boolean = true,
    val burnOnStart: Boolean = false,
    val forceDark: Boolean = false,
    val textScale: Int = 100
)

val TEXT_SCALES = 80..200

private val Context.dataStore by preferencesDataStore("settings")

private inline fun <reified T: Enum<T>> enumOr(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default

private object Keys {
    val engine = stringPreferencesKey("engine")
    val search = stringPreferencesKey("search")
    val themeMode = stringPreferencesKey("theme_mode")
    val amoled = booleanPreferencesKey("amoled")
    val dynamicColor = booleanPreferencesKey("dynamic_color")
    val accentHue = floatPreferencesKey("accent_hue")
    val cornerRadius = intPreferencesKey("corner_radius")
    val barAtBottom = booleanPreferencesKey("bar_at_bottom")
    val toolbar = stringSetPreferencesKey("toolbar")
    val homeColumns = intPreferencesKey("home_columns")
    val adBlock = booleanPreferencesKey("ad_block")
    val httpsOnly = booleanPreferencesKey("https_only")
    val burnOnStart = booleanPreferencesKey("burn_on_start")
    val forceDark = booleanPreferencesKey("force_dark")
    val textScale = intPreferencesKey("text_scale")
    val blockedTotal = longPreferencesKey("blocked_total")
}

private fun Preferences.toSettings(): Settings {

    val d = Settings()
    return Settings(
        engine = enumOr(this[Keys.engine], d.engine),
        search = enumOr(this[Keys.search], d.search),
        themeMode = enumOr(this[Keys.themeMode], d.themeMode),
        amoled = this[Keys.amoled] ?: d.amoled,
        dynamicColor = this[Keys.dynamicColor] ?: d.dynamicColor,
        accentHue = this[Keys.accentHue] ?: d.accentHue,
        cornerRadius = this[Keys.cornerRadius] ?: d.cornerRadius,
        barAtBottom = this[Keys.barAtBottom] ?: d.barAtBottom,
        toolbar = this[Keys.toolbar]?.mapNotNull { name -> ToolbarAction.entries.firstOrNull { it.name == name } }
            ?.toSet() ?: d.toolbar,
        homeColumns = this[Keys.homeColumns] ?: d.homeColumns,
        adBlock = this[Keys.adBlock] ?: d.adBlock,
        httpsOnly = this[Keys.httpsOnly] ?: d.httpsOnly,
        burnOnStart = this[Keys.burnOnStart] ?: d.burnOnStart,
        forceDark = this[Keys.forceDark] ?: d.forceDark,
        textScale = this[Keys.textScale] ?: d.textScale
    )

}


class SettingsStore(private val context: Context, private val scope: CoroutineScope) {

    val flow: StateFlow<Settings?> = context.dataStore.data
        .map { it.toSettings() }.stateIn(scope, SharingStarted.Eagerly, null)

    val now: Settings get() = flow.value ?: Settings()

    val blockedTotal: StateFlow<Long> = context.dataStore.data
        .map { it[Keys.blockedTotal] ?: 0L }
        .stateIn(scope, SharingStarted.Eagerly, 0L)

    fun update(change: (Settings) -> Settings) {
        scope.launch {
            context.dataStore.edit { prefs ->
                val s = change(prefs.toSettings())
                prefs[Keys.engine] = s.engine.name
                prefs[Keys.search] = s.search.name
                prefs[Keys.themeMode] = s.themeMode.name
                prefs[Keys.amoled] = s.amoled
                prefs[Keys.dynamicColor] = s.dynamicColor
                prefs[Keys.accentHue] = s.accentHue
                prefs[Keys.cornerRadius] = s.cornerRadius
                prefs[Keys.barAtBottom] = s.barAtBottom
                prefs[Keys.toolbar] = s.toolbar.map { it.name }.toSet()
                prefs[Keys.homeColumns] = s.homeColumns
                prefs[Keys.adBlock] = s.adBlock
                prefs[Keys.httpsOnly] = s.httpsOnly
                prefs[Keys.burnOnStart] = s.burnOnStart
                prefs[Keys.forceDark] = s.forceDark
                prefs[Keys.textScale] = s.textScale
            }
        }
    }

    fun changeTextScale(by: Int) = update {
        it.copy(textScale = (it.textScale+by).coerceIn(TEXT_SCALES))
    }

    fun addBlocked(count: Int) {
        scope.launch {
            context.dataStore.edit {
                it[Keys.blockedTotal] = (it[Keys.blockedTotal] ?: 0L)+count
            }
        }
    }

}