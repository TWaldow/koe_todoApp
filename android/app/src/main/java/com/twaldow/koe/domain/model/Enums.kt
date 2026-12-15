package com.twaldow.koe.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Recurrence {
    @SerialName("none") NONE,
    @SerialName("daily") DAILY,
    @SerialName("weekly") WEEKLY,
    @SerialName("monthly") MONTHLY,
}

/** Fokus-Ansicht: für welchen logischen Tag ein einmaliges Todo eingeplant ist (spec-v1.md §3). */
@Serializable
enum class PlanDay(val key: String) {
    @SerialName("today") TODAY("today"),
    @SerialName("tomorrow") TOMORROW("tomorrow");

    companion object {
        fun fromKey(key: String?): PlanDay? = entries.firstOrNull { it.key == key }
    }
}

@Serializable
enum class DueType {
    @SerialName("deadline") DEADLINE,
    @SerialName("fixed") FIXED,
}
