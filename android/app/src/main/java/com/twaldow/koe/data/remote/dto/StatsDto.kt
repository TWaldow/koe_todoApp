package com.twaldow.koe.data.remote.dto

import kotlinx.serialization.Serializable

/** Spiegelt `schemas.CompletionDay`: Erledigungen an einem logischen Tag (`day` als ISO-Datum). */
@Serializable
data class CompletionDayDto(val day: String, val count: Int)
