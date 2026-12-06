package com.twaldow.koe.data.repository

import com.twaldow.koe.data.remote.KoeApi
import com.twaldow.koe.data.remote.NetworkModule
import com.twaldow.koe.data.remote.dto.SettingsUpdateRequest

class SettingsRepository(private val api: KoeApi = NetworkModule.api) {

    suspend fun getUrgentDays(): Int = api.getSettings().urgentDays

    suspend fun setUrgentDays(days: Int): Int = api.updateSettings(SettingsUpdateRequest(urgentDays = days)).urgentDays
}
