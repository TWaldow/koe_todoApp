package com.twaldow.koe.data.repository

import com.twaldow.koe.data.remote.KoeApi
import com.twaldow.koe.data.remote.NetworkModule
import com.twaldow.koe.data.remote.dto.ProfileDto
import com.twaldow.koe.data.settings.ProfileStore

class ProfileRepository(private val api: KoeApi = NetworkModule.api) {

    /** Prüft einen eingegebenen Profil-Code gegen den Server (wirft HttpException 401 bei falschem Code). */
    suspend fun verify(token: String): ProfileDto = api.getMe("Bearer $token")

    /** Prüft den Code und speichert ihn samt Profilname. */
    suspend fun signIn(token: String): ProfileDto {
        val profile = verify(token)
        ProfileStore.save(token, profile.name)
        return profile
    }
}
