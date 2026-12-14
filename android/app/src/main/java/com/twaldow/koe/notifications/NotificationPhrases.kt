package com.twaldow.koe.notifications

import android.content.Context
import com.twaldow.koe.data.settings.NotificationSettings

/**
 * Sprüche-Pools (freundlich, ohne Schuldgefühle). Pro Pool wird rotiert: zufällig, aber nie
 * derselbe Spruch zweimal hintereinander. In den Dringend-Vorlagen steht `%s` für den Todo-Text.
 */
internal object NotificationPhrases {
    val URGENT_MORNING = listOf(
        "Denkst du heute an: %s?",
        "Guten Morgen! Kleiner Anstoß: %s",
        "Vielleicht ist heute der Tag für: %s?",
        "Ein Schritt nach dem anderen – als Erstes vielleicht: %s",
        "Hast du %s schon auf dem Schirm?",
        "Sanfte Erinnerung für heute: %s",
    )
    val URGENT_NOON = listOf(
        "Denkst du noch an: %s?",
        "Kurze Mittags-Erinnerung: %s",
        "Falls du gerade eine Lücke hast: %s",
        "Noch offen, ganz entspannt: %s",
        "Na, wäre jetzt ein guter Moment für: %s?",
        "Nur ein Stups: %s",
    )
    val PLAN = listOf(
        "Ist dein Tag für morgen schon geplant?",
        "Zeit für einen kurzen Blick auf morgen?",
        "Was soll morgen unbedingt klappen?",
        "Magst du kurz sammeln, was morgen ansteht?",
        "Schon alles für morgen festgehalten?",
        "Hast du morgen alles im Kopf oder in Koe?",
    )
    val TOMORROW_TITLE = listOf(
        "Morgen steht an",
        "Ein Blick auf morgen",
        "Das wartet morgen auf dich",
        "Dein Morgen im Überblick",
        "Gut vorbereitet in den Morgen",
        "Morgen, ganz übersichtlich",
    )

    /** Wählt einen Spruch des Pools, nie denselben wie beim letzten Mal. */
    fun pick(context: Context, poolName: String, pool: List<String>): String {
        val last = NotificationSettings.lastPhraseIndex(context, poolName)
        val candidates = pool.indices.filter { it != last }
        val index = candidates.random()
        NotificationSettings.setLastPhraseIndex(context, poolName, index)
        return pool[index]
    }
}
