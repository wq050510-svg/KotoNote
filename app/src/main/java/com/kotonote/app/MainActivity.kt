package com.kotonote.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotonote.app.data.local.AppSettings
import com.kotonote.app.domain.model.ThemeMode
import com.kotonote.app.ui.navigation.KotoNoteNavGraph
import com.kotonote.app.ui.theme.KotoNoteTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as KotoNoteApplication).container
        setContent {
            val settings by appContainer.settingsDataStore.settingsFlow
                .collectAsStateWithLifecycle(initialValue = AppSettings())
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            KotoNoteTheme(darkTheme = darkTheme) {
                KotoNoteNavGraph(appContainer = appContainer)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        (application as KotoNoteApplication).container.audioPlayer.stop()
    }
}
