package com.warpbender.attitudeindicator.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val InstrumentDarkColors = darkColorScheme(
    primary = InstrumentMarking,
    background = Color.Black,
    surface = InstrumentBezel
)

@Composable
fun AttitudeIndicatorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = InstrumentDarkColors,
        typography = Typography,
        content = content
    )
}
