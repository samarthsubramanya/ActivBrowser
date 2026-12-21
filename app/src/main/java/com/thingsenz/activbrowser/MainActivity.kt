package com.thingsenz.activbrowser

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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thingsenz.activbrowser.core.data.ThemeMode
import com.thingsenz.activbrowser.core.ui.ActivBrowserTheme
import com.thingsenz.activbrowser.core.ui.isDark

class MainActivity : ComponentActivity() {

    private val app get() = application as App

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val loaded by app.settings.flow.collectAsStateWithLifecycle()
            val settings = loaded ?: return@setContent

            val dark = settings.isDark()
            LaunchedEffect(dark) {
                styleSystemBars(dark)
            }

            ActivBrowserTheme(settings) {
                Scaffold { padding ->
                    Column(Modifier.padding(padding)) {
                        Text("Theme: ${settings.themeMode.label}")
                        Button(onClick = {
                            app.settings.update { it.copy(themeMode = ThemeMode.entries[(it.themeMode.ordinal+1)%3]) }
                        }) {
                            Text("Next theme")
                        }
                    }
                }
            }
        }
    }

    private fun styleSystemBars(dark: Boolean) {
        val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(style,style)
    }
}

