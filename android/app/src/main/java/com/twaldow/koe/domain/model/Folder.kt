package com.twaldow.koe.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class Folder(
    val id: Int,
    val name: String,
    val color: String,
    val isSystem: Boolean,
    val position: Int,
)
