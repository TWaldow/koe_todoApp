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
    /** Ordner-Id -> Name, um zu sagen, wo die Todos gelandet sind (leer, falls nicht ladbar). */
    val folderNames: Map<Int, String> = emptyMap(),
) {
    /** "1 Todo in Einkaufsliste angelegt" bzw. "3 Todos in Allgemein, Arbeit angelegt";
     * ohne bekannte Ordnernamen nur "N Todos angelegt". Null, wenn nichts angelegt wurde. */
    val createdSummary: String?
        get() {
            if (created.isEmpty()) return null
            val noun = if (created.size == 1) "Todo" else "Todos"
            val names = created.mapNotNull { folderNames[it.folderId] }.distinct()
            return if (names.isEmpty()) "${created.size} $noun angelegt"
            else "${created.size} $noun in ${names.joinToString(", ")} angelegt"
        }
}

data class CorrectResult(
    val correctedText: String,
    val changed: Boolean,
)
