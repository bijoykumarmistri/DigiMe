package com.bijoy.digime

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bijoy.digime.domain.model.AppSettings
import com.bijoy.digime.ui.navigation.DigiMeApp
import com.bijoy.digime.ui.theme.DigiMeTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as DigiMeApplication).container

        setContent {
            val settings by appContainer.preferencesRepository.appSettings
                .collectAsStateWithLifecycle(initialValue = AppSettings())

            DigiMeTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColorEnabled
            ) {
                DigiMeApp(appContainer = appContainer)
            }
        }
    }
}
