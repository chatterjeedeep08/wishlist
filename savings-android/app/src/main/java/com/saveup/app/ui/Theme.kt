package com.saveup.app.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Light = lightColorScheme(
    primary = Color(0xFF1F7A5C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBFEBD8),
    onPrimaryContainer = Color(0xFF002117),
    secondary = Color(0xFFB8860B),
    surface = Color(0xFFF8FBF9),
    background = Color(0xFFF8FBF9),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF5FD3A6),
    onPrimary = Color(0xFF003828),
    primaryContainer = Color(0xFF00513A),
    onPrimaryContainer = Color(0xFFBFEBD8),
    secondary = Color(0xFFFFD54F),
)

/** Gold used when a goal is fully funded. */
val ReachedColor = Color(0xFFB8860B)

@Composable
fun SaveUpTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(LocalContext.current) else dynamicLightColorScheme(LocalContext.current)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
