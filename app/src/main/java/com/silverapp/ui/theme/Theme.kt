package com.silverapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = WarmOrange,
    onPrimary = Color.White,
    primaryContainer = WarmOrangeDark,
    background = SoftCream,
    onBackground = DeepBrown,
    surface = SoftCream,
    onSurface = DeepBrown,
    error = Amplify,
)

private val DarkColors = darkColorScheme(
    primary = WarmOrange,
    onPrimary = Color.Black,
    error = Amplify,
)

@Composable
fun SilverAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = SilverTypography,
        content = content,
    )
}
