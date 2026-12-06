package com.twaldow.koe.ui.theme

import androidx.compose.ui.graphics.Color

val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)

// Feste Light/Dark-Tokens statt Material-You-Dynamic-Color (siehe Theme.kt), damit die
// Zeilenfarben aus spec-v1.md §4 kontrolliert bleiben, keine Akzentfarbe in v1.
val LightBackground = Color(0xFFFFFFFF)
val LightOnBackground = Color(0xFF1C1B1F)
val LightSurfaceVariant = Color(0xFFF2F0EB) // Off-White, deutlich von LightBackground zu unterscheiden
val LightOnSurfaceVariant = Color(0xFF49454F)

val DarkBackground = Color(0xFF121212)
val DarkOnBackground = Color(0xFFE6E1E5)
val DarkSurfaceVariant = Color(0xFF2A2A2A) // klar heller als DarkBackground
val DarkOnSurfaceVariant = Color(0xFFCAC4D0)
