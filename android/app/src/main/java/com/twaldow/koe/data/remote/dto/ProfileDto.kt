package com.twaldow.koe.data.remote.dto

import kotlinx.serialization.Serializable

/** Antwort von `GET /profiles/me`. */
@Serializable
data class ProfileDto(
    val id: Int,
    val name: String,
)
