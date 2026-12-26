package com.twaldow.koe.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Antwort von `GET /profiles/me`. */
@Serializable
data class ProfileDto(
    val id: Int,
    val name: String,
    @SerialName("auto_carry_over") val autoCarryOver: Boolean = false,
)

/** `PATCH /profiles/me`. */
@Serializable
data class ProfileUpdateRequest(
    @SerialName("auto_carry_over") val autoCarryOver: Boolean,
)
