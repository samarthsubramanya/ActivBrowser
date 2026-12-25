package com.thingsenz.activbrowser

import android.app.ComponentCaller
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import android.graphics.Color
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.thingsenz.activbrowser.core.data.Settings
import com.thingsenz.activbrowser.core.data.ThemeMode
import com.thingsenz.activbrowser.core.data.isWebURL
import com.thingsenz.activbrowser.core.session.BrowserState
import com.thingsenz.activbrowser.core.session.Screen
import com.thingsenz.activbrowser.core.ui.ActivBrowserTheme
import com.thingsenz.activbrowser.core.ui.isDark
import com.thingsenz.activbrowser.feature.browser.BrowserScreen
import com.thingsenz.activbrowser.feature.browser.BrowserViewModel
import com.thingsenz.activbrowser.feature.burn.BurnDialog
import com.thingsenz.activbrowser.feature.burn.BurningOverlay
import com.thingsenz.activbrowser.feature.home.HomePage
import com.thingsenz.activbrowser.feature.home.HomeViewModel
import com.thingsenz.activbrowser.feature.library.LibraryScreen
import com.thingsenz.activbrowser.feature.library.LibraryViewModel
import com.thingsenz.activbrowser.feature.locker.LockerScreen
import com.thingsenz.activbrowser.feature.locker.LockerViewModel
import com.thingsenz.activbrowser.feature.reader.ReaderScreen
import com.thingsenz.activbrowser.feature.settings.SettingsScreen
import com.thingsenz.activbrowser.feature.settings.SettingsViewModel
import com.thingsenz.activbrowser.feature.tabs.TabsScreen
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val app get() = application as App
    private lateinit var browser: BrowserState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        browser = BrowserState(this, app.dao, app.settings, app.adBlocker, app.messages, app.gecko, app.downloads)
        lifecycleScope.launch {
            app.settings.flow.filterNotNull().first()
            browser.start()
            if (savedInstanceState == null) openLink(intent)
        }

        setContent {
            val loaded by app.settings.flow.collectAsStateWithLifecycle()
            val settings = loaded ?: return@setContent
            val dark = settings.isDark() || browser.privateLook

            LaunchedEffect(dark) {
                styleSystemBars(dark)
            }

            val secure = browser.secure
            LaunchedEffect(secure)  {
                window.setFlags(if (secure) FLAG_SECURE else 0, FLAG_SECURE)
            }
            ActivBrowserTheme(settings, incognito = browser.privateLook) {
                Surface(Modifier.fillMaxSize()) {
                    Content(settings)
                }
            }
        }
    }

    /** The map of the app: features do not know each other, they only report back to here. */
    @Composable
    private fun Content(settings: Settings) {
        val toBrowser = {browser.screen = Screen.BROWSER }
        when (browser.screen) {
            Screen.BROWSER -> BrowserScreen(
                browser, viewModel { BrowserViewModel(app.dao,app.settings, app.adBlocker, app.lockerGate, app.messages) },
                settings,
                home = {onType -> HomePage(
                    viewModel { HomeViewModel(app.dao, app.settings) },
                    columns = settings.homeColumns,
                    incognito = browser.current?.incognito == true,
                    onType = onType,
                    onOpen = {browser.open(it)},
                    onOpenInNewTab = {browser.newTab(it)}
                    )}
            )
            Screen.TABS -> TabsScreen(browser)
            Screen.LIBRARY -> LibraryScreen(
                viewModel { LibraryViewModel(app.dao, app.downloads, app.messages, app.lockerGate) },
                onOpen = {browser.open(it)},
                onBack = toBrowser
            )
            Screen.LOCKER -> LockerScreen(
                viewModel { LockerViewModel(app.locker, app.lockerGate, app.messages) },
                onOpenPrivately = { browser.newTab(it, incognito = true) }, // keeps it out of the history
                onBack = toBrowser,
            )
            Screen.READER -> browser.article?.let { article ->
                ReaderScreen(article, settings.textScale, onResize = app.settings::changeTextScale, onBack = toBrowser)
            }
            Screen.SETTINGS -> SettingsScreen(
                viewModel { SettingsViewModel(app.settings,app.dao,app.adBlocker, app.messages, app.gecko::forgetSite) },
                licenses = R.raw.aboutlibraries,
                onBack = toBrowser
            )

        }

        if (browser.burnDialog) BurnDialog(onBurn = browser::burn, onClose = {browser.burnDialog = false})
        if (browser.burning) BurningOverlay()

        val snackbar = remember { SnackbarHostState() }
        LaunchedEffect(Unit) { app.messages.flow.collectLatest { snackbar.showSnackbar(it) } }
        Box(Modifier.fillMaxSize().safeDrawingPadding(), Alignment.BottomCenter) {
            SnackbarHost(snackbar)
        }
    }

    override fun onStart() {
        super.onStart()
        app.lockerGate.onAppVisible()
    }

    override fun onStop() {
        app.lockerGate.onAppHidden()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent, caller: ComponentCaller) {
        super.onNewIntent(intent, caller)
        openLink(intent)
    }

    private fun openLink(intent: Intent) {
        val url = intent.takeIf { it.action == Intent.ACTION_VIEW }?.dataString ?: return
        if (isWebURL(url)) browser.newTab(url, incognito = false)
    }


    private fun styleSystemBars(dark: Boolean) {
        val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        enableEdgeToEdge(style,style)
    }
}

