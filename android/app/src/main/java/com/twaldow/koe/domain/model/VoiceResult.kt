package com.twaldow.koe.domain.model

data class SkippedItem(
    val text: String,
    val reason: String,
)

data class VoiceResult(
    val created: List<Todo>,
    val skipped: List<SkippedItem>,
    val createdFolders: List<Folder>,
    val question: String?,
)

data class CorrectResult(
    val correctedText: String,
    val changed: Boolean,
)
