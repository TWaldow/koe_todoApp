package com.twaldow.koe.data.repository

import com.twaldow.koe.data.remote.KoeApi
import com.twaldow.koe.data.remote.NetworkModule
import com.twaldow.koe.data.remote.dto.CorrectRequest
import com.twaldow.koe.data.remote.dto.VoiceRequest
import com.twaldow.koe.domain.mapper.toDomain
import com.twaldow.koe.domain.model.CorrectResult
import com.twaldow.koe.domain.model.PlanDay
import com.twaldow.koe.domain.model.SkippedItem
import com.twaldow.koe.domain.model.VoiceResult

class VoiceRepository(
    private val api: KoeApi = NetworkModule.api,
    private val folderRepository: FolderRepository = FolderRepository(api),
) {

    suspend fun send(text: String, folderId: Int?, answer: String? = null, plan: PlanDay? = null): VoiceResult {
        val response = api.createVoiceTodos(VoiceRequest(text = text, folderId = folderId, answer = answer, plan = plan))
        val createdFolders = response.createdFolders.map { it.toDomain() }
        // Ordnernamen fuer die Erfolgsmeldung; schlaegt das fehl, bleibt die Meldung ohne Ordner.
        val folderNames = (runCatching { folderRepository.getFolders() }.getOrDefault(emptyList()) + createdFolders)
            .associate { it.id to it.name }
        return VoiceResult(
            created = response.created.map { it.toDomain() },
            skipped = response.skipped.map { SkippedItem(it.text, it.reason) },
            createdFolders = createdFolders,
            question = response.question,
            folderNames = folderNames,
        )
    }

    suspend fun correct(text: String, folderId: Int?): CorrectResult {
        val response = api.correctVoiceText(CorrectRequest(text = text, folderId = folderId))
        return CorrectResult(correctedText = response.correctedText, changed = response.changed)
    }
}
