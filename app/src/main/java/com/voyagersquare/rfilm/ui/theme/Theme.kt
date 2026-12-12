package com.voyagersquare.rfilm.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object RFilmColors {
    val Obsidian = Color(0xFF0A0A0A)
    val XiaomiBlack = Color(0xFF000000)
    val XiaomiSheet = Color(0xEE1E1E21)
    val XiaomiSheetBorder = Color(0x28FFFFFF)
    val XiaomiCircleTile = Color(0xFF2D2D31)
    val XiaomiGold = Color(0xFFF5A623)
    val BodyMatte = Color(0xFF141414)
    val ControlDeck = Color(0xFF1B1B1B)
    val Hairline = Color(0xFF2B2B2B)
    val SilverCream = Color(0xFFEDEAE2)
    val MutedAluminum = Color(0xFF8C8A84)
    val KodakAmber = Color(0xFFE5A93C)
    val KodakAmberDim = Color(0xFF5C4317)
    val MeterAlert = Color(0xFFD9534F)
}

private val RFilmColorScheme = darkColorScheme(
    primary = RFilmColors.KodakAmber,
    onPrimary = RFilmColors.Obsidian,
    background = RFilmColors.Obsidian,
    onBackground = RFilmColors.SilverCream,
    surface = RFilmColors.BodyMatte,
    onSurface = RFilmColors.SilverCream,
    surfaceVariant = RFilmColors.ControlDeck,
    onSurfaceVariant = RFilmColors.MutedAluminum,
    outline = RFilmColors.Hairline
)

@Composable
fun RFilmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RFilmColorScheme,
        content = content
    )
}
