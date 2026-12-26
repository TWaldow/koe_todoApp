package com.twaldow.koe.data.repository

import com.twaldow.koe.data.remote.KoeApi
import com.twaldow.koe.data.remote.NetworkModule
import com.twaldow.koe.data.remote.dto.HealthDto
import com.twaldow.koe.data.remote.dto.ProfileUpdateRequest
import com.twaldow.koe.data.remote.dto.SettingsDto
import com.twaldow.koe.data.remote.dto.SettingsUpdateRequest

class SettingsRepository(private val api: KoeApi = NetworkModule.api) {

    suspend fun getSettings(): SettingsDto = api.getSettings()

    suspend fun setUrgentDays(days: Int): SettingsDto =
        api.updateSettings(SettingsUpdateRequest(urgentDays = days))

    suspend fun setResetHour(hour: Int): SettingsDto =
        api.updateSettings(SettingsUpdateRequest(resetHour = hour))

    /**
     * Liest die Server-Settings und gleicht die Zeitzone an [deviceZone] an, falls sie abweicht
     * (spec-v1.md §1 "Settings": Zeitzone kommt automatisch vom Gerät). Liefert den Stand nach
     * dem Abgleich. Wirft bei Netzwerkfehlern - der Aufrufer entscheidet, ob er sie meldet.
     */
    suspend fun getSettingsSyncingTimezone(deviceZone: String): SettingsDto {
        val settings = api.getSettings()
        if (settings.timezone == deviceZone) return settings
        return api.updateSettings(SettingsUpdateRequest(timezone = deviceZone))
    }

    suspend fun getAutoCarryOver(): Boolean = api.getProfile().autoCarryOver

    suspend fun setAutoCarryOver(enabled: Boolean): Boolean =
        api.updateProfile(ProfileUpdateRequest(enabled)).autoCarryOver

    suspend fun getHealth(): HealthDto = api.getHealth()
}
