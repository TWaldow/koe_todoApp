package com.twaldow.koe.domain.model

import androidx.compose.runtime.Immutable

/**
 * [colorSlot] (1-6) + [colorShade] (1-5) sind ein Palettenverweis; den Hex-Wert löst das aktive
 * Theme auf (siehe ui/theme/FolderColor.kt).
 */
@Immutable
data class Folder(
    val id: Int,
    val name: String,
    val colorSlot: Int,
    val colorShade: Int,
    val isSystem: Boolean,
    val position: Int,
)
