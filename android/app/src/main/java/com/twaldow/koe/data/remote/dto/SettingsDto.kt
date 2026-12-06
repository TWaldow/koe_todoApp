package com.twaldow.koe.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SettingsDto(
    val timezone: String,
    @SerialName("reset_hour") val resetHour: Int,
    @SerialName("urgent_days") val urgentDays: Int,
)

@Serializable
data class SettingsUpdateRequest(
    @SerialName("urgent_days") val urgentDays: Int,
)
