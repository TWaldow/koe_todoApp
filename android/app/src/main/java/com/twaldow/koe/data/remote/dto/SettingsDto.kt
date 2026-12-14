package com.twaldow.koe.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SettingsDto(
    val timezone: String,
    @SerialName("reset_hour") val resetHour: Int,
    @SerialName("urgent_days") val urgentDays: Int,
)

/** Teil-Update: nicht gesetzte Felder (null) werden nicht gesendet (`encodeDefaults` ist aus). */
@Serializable
data class SettingsUpdateRequest(
    val timezone: String? = null,
    @SerialName("reset_hour") val resetHour: Int? = null,
    @SerialName("urgent_days") val urgentDays: Int? = null,
)

/** `version` fehlt bei älteren Backends (vor v0.3.0). */
@Serializable
data class HealthDto(
    val status: String = "",
    val version: String? = null,
)
