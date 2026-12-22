package com.twaldow.koe.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FolderDto(
    val id: Int,
    val name: String,
    @SerialName("color_family") val colorFamily: String,
    @SerialName("color_shade") val colorShade: Int,
    @SerialName("is_system") val isSystem: Boolean,
    val position: Int,
)

@Serializable
data class FolderCreateRequest(
    val name: String,
    @SerialName("color_family") val colorFamily: String,
    @SerialName("color_shade") val colorShade: Int,
)

@Serializable
data class FolderOrderRequest(@SerialName("folder_ids") val folderIds: List<Int>)

@Serializable
data class FolderUpdateRequest(
    val name: String? = null,
    @SerialName("color_family") val colorFamily: String? = null,
    @SerialName("color_shade") val colorShade: Int? = null,
    val position: Int? = null,
)
