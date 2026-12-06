package com.bijoy.digime.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext
import com.bijoy.digime.domain.model.ThemeMode

@Composable
fun DigiMeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DigiMeDarkColorScheme
        else -> DigiMeLightColorScheme
    }

    CompositionLocalProvider(LocalDigiMeSpacing provides DigiMeSpacing()) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DigiMeTypography,
            content = content
        )
    }
}

object DigiMeTheme {
    val spacing: DigiMeSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalDigiMeSpacing.current
}
