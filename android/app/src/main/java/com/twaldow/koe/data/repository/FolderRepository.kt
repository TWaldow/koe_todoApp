package com.twaldow.koe.data.repository

import com.twaldow.koe.data.remote.KoeApi
import com.twaldow.koe.data.remote.NetworkModule
import com.twaldow.koe.data.remote.dto.FolderCreateRequest
import com.twaldow.koe.data.remote.dto.FolderOrderRequest
import com.twaldow.koe.data.remote.dto.FolderUpdateRequest
import com.twaldow.koe.domain.mapper.toDomain
import com.twaldow.koe.domain.model.Folder

class FolderRepository(private val api: KoeApi = NetworkModule.api) {

    suspend fun getFolders(): List<Folder> = api.getFolders().map { it.toDomain() }

    suspend fun createFolder(name: String, colorFamily: String, colorShade: Int): Folder =
        api.createFolder(
            FolderCreateRequest(name = name, colorFamily = colorFamily, colorShade = colorShade)
        ).toDomain()

    suspend fun updateFolder(
        id: Int,
        name: String? = null,
        colorFamily: String? = null,
        colorShade: Int? = null,
        position: Int? = null,
    ): Folder = api.updateFolder(
        id,
        FolderUpdateRequest(name = name, colorFamily = colorFamily, colorShade = colorShade, position = position)
    ).toDomain()

    /** Setzt die Reihenfolge (`PUT /folders/order`); [ids] muss alle Ordner des Profils enthalten. */
    suspend fun reorderFolders(ids: List<Int>): List<Folder> =
        api.reorderFolders(FolderOrderRequest(ids)).map { it.toDomain() }

    suspend fun deleteFolder(id: Int, todos: String = "move") = api.deleteFolder(id, todos)
}
