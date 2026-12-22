package com.twaldow.koe.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.layout.size
import com.twaldow.koe.R
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.twaldow.koe.MainActivity
import com.twaldow.koe.data.settings.WidgetGlassStyle
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.domain.model.PlanDay
import com.twaldow.koe.ui.theme.KoeThemeDefinition
import com.twaldow.koe.ui.theme.colorHexIn
import com.twaldow.koe.util.contrastRatio
import com.twaldow.koe.util.needsDarkText

// Gemeinsame Optik/Logik der Daten-Widgets (Dringend, Liste): Farben je Glas-Variante,
// Ordnername mit Kontrastregel, "App öffnen"-Aktion, ruhiger Einzeiler.

/** Farben je Glas-Variante, unabhängig vom App-Hell/Dunkel; Warnfarbe aus dem Theme. */
internal class WidgetPalette(
    val primary: Color,
    val muted: Color,
    val warning: Color,
    /** Grundfarbe des Glases (Hex), für die Kontrastprüfung der Ordnerfarbe. */
    val glassBaseHex: String,
    /** Aktives Theme, löst Ordnerfarben (Platz + Stufe) auf. */
    val theme: KoeThemeDefinition,
)

internal fun widgetPalette(style: WidgetGlassStyle, theme: KoeThemeDefinition): WidgetPalette = when (style) {
    WidgetGlassStyle.WHITE -> WidgetPalette(
        primary = Color(0xFF1B1F24),
        muted = Color(0xFF6A7078),
        warning = hex(theme.light.warningStrong),
        glassBaseHex = "#FFFFFF",
        theme = theme,
    )
    WidgetGlassStyle.BLACK -> WidgetPalette(
        primary = Color(0xFFF2F4F7),
        muted = Color(0xFFA3AAB3),
        warning = hex(theme.dark.warning),
        glassBaseHex = "#000000",
        theme = theme,
    )
}

internal fun hex(value: String) = Color(android.graphics.Color.parseColor(value))

/** Öffnet die App, wenn möglich im passenden Ordner (siehe MainActivity.EXTRA_FOLDER_ID). Die
 * data-Uri macht jeden Intent eindeutig (Extras zählen für PendingIntents nicht). */
internal fun openApp(context: Context, folderId: Int?): Action {
    val intent = Intent(context, MainActivity::class.java)
    if (folderId != null) {
        intent.putExtra(MainActivity.EXTRA_FOLDER_ID, folderId)
        intent.data = Uri.parse("koe://folder/$folderId")
    }
    return actionStartActivity(intent)
}

/** Öffnet die App auf der Fokus-Seite im Modus [day] (siehe MainActivity.EXTRA_FOCUS). */
internal fun openFocus(context: Context, day: PlanDay): Action {
    val intent = Intent(context, MainActivity::class.java)
        .putExtra(MainActivity.EXTRA_FOCUS, day.key)
    intent.data = Uri.parse("koe://focus/${day.key}")
    return actionStartActivity(intent)
}

/** Leerzustand und Fehler: ein ruhiger, zentrierter, gedämpfter Einzeiler; Tippen öffnet die App. */
@Composable
internal fun CenteredLine(base: GlanceModifier, message: String, p: WidgetPalette, onClick: Action) {
    Box(modifier = base.clickable(onClick).padding(16.dp), contentAlignment = Alignment.Center) {
        Text(
            text = message,
            style = TextStyle(color = ColorProvider(p.muted), fontSize = 13.sp, textAlign = TextAlign.Center),
            maxLines = 3,
        )
    }
}

/**
 * Ordnername: fett, kleiner als der Todo-Text, in Ordnerfarbe. Reicht der Kontrast der
 * Ordnerfarbe zum Glas nicht (z. B. gelb auf Weiß), sitzt der Name stattdessen auf einer
 * Fläche in Ordnerfarbe mit schwarzer/weißer Schrift (Helligkeitsberechnung, needsDarkText).
 */
@Composable
internal fun FolderLabel(folder: Folder, p: WidgetPalette, fontSize: TextUnit) {
    val folderHex = folder.colorHexIn(p.theme)
    if (contrastRatio(folderHex, p.glassBaseHex) >= MIN_FOLDER_TEXT_CONTRAST) {
        Text(
            text = folder.name,
            style = TextStyle(color = ColorProvider(hex(folderHex)), fontSize = fontSize, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
    } else {
        Box(
            modifier = GlanceModifier
                .background(ColorProvider(hex(folderHex)))
                .cornerRadius(6.dp)
                .padding(horizontal = 6.dp, vertical = 1.dp),
        ) {
            Text(
                text = folder.name,
                style = TextStyle(
                    color = ColorProvider(if (needsDarkText(folderHex)) Color.Black else Color.White),
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }
    }
}

internal const val MIN_FOLDER_TEXT_CONTRAST = 3.0

/** Glance-State-Schlüssel, die alle Daten-Widgets teilen. */
internal object WidgetKeys {
    /** Ändert sich bei jedem Neuladen (Daten): Teil des Schlüssels der Lade-Effekte. */
    val REFRESH = longPreferencesKey("refresh")

    /** Ändert sich bei jeder Zustandsänderung, die nur neu zeichnen soll (kein Neuladen). */
    val TICK = longPreferencesKey("tick")

    /** Ruhiger Fehler-Einzeiler dieser Instanz; wird beim nächsten Neuladen gelöscht. */
    val ERROR = stringPreferencesKey("error")
}

/**
 * Zustandsänderung + Neuzeichnen einer Instanz. Im Glance-Session-Modell lädt `update()` allein
 * nicht neu und zeichnet bei unverändertem State auch nicht zuverlässig - deshalb läuft jede
 * Änderung über den (atomaren) Glance-State, den die Komposition liest.
 */
internal suspend fun GlanceAppWidget.touch(context: Context, glanceId: GlanceId, block: (MutablePreferences) -> Unit = {}) {
    updateAppWidgetState(context, glanceId) {
        it[WidgetKeys.TICK] = System.nanoTime()
        block(it)
    }
    update(context, glanceId)
}

/** Wie [touch], lässt die Instanz aber zusätzlich ihre Daten neu laden (und löscht den Fehler). */
internal suspend fun GlanceAppWidget.reload(context: Context, glanceId: GlanceId) {
    touch(context, glanceId) {
        it[WidgetKeys.REFRESH] = System.nanoTime()
        it.remove(WidgetKeys.ERROR)
    }
}

/** [reload] für alle Instanzen dieses Widget-Typs. */
internal suspend fun GlanceAppWidget.reloadAll(context: Context) {
    GlanceAppWidgetManager(context).getGlanceIds(this::class.java).forEach { reload(context, it) }
}

/** Ergebnis eines Ladevorgangs samt Schlüssel (Ordner, Refresh), für den er gilt. */
internal class LoadedFor<K, T>(val key: K, val value: T)

/**
 * Lädt Daten in der Komposition: neu bei jedem Wechsel von [key] (eine laufende Ladung wird
 * abgebrochen, schnelles Mehrfachtippen kann also keinen veralteten Stand setzen). Der vor
 * `provideContent` geladene Startwert verhindert ein "Lädt…"-Flackern beim Sessionstart.
 */
@Composable
internal fun <K, T> loadedState(initialKey: K, initial: T, key: K, load: suspend () -> T): LoadedFor<K, T> {
    var current by remember { mutableStateOf(LoadedFor(initialKey, initial)) }
    LaunchedEffect(key) {
        if (key == current.key) return@LaunchedEffect
        current = LoadedFor(key, load())
    }
    return current
}

/**
 * "Stand HH:MM" für einen Cache-Stand von heute, sonst "Stand dd.MM." (Gerätezeit; der Cache ist
 * ein Anzeigehinweis, kein logischer Tag).
 */
internal fun formatStaleStamp(savedAt: Long): String {
    val time = java.time.Instant.ofEpochMilli(savedAt).atZone(java.time.ZoneId.systemDefault())
    return if (time.toLocalDate() == java.time.LocalDate.now()) {
        "Stand " + java.time.format.DateTimeFormatter.ofPattern("HH:mm").format(time)
    } else {
        "Stand " + java.time.format.DateTimeFormatter.ofPattern("dd.MM.").format(time)
    }
}

/** Kleine, gedämpfte Fußzeile "Stand HH:MM" unter angezeigten Cache-Daten. */
@Composable
internal fun StaleFooter(savedAt: Long, p: WidgetPalette) {
    Text(
        text = formatStaleStamp(savedAt),
        style = TextStyle(color = ColorProvider(p.muted), fontSize = 10.sp, textAlign = TextAlign.Center),
        modifier = GlanceModifier.fillMaxWidth().padding(bottom = 2.dp),
        maxLines = 1,
    )
}

/**
 * Abhak-Kreis (wie im Listen-Widget) mit großer Tippfläche; [action] führt das Abhaken aus.
 * Bei [stale] (Cache-Stand) ist der Kreis gedimmt und [action] sollte "App öffnen" sein.
 */
@Composable
internal fun CheckCircle(action: Action, p: WidgetPalette, box: Dp = 40.dp, stale: Boolean = false) {
    Box(modifier = GlanceModifier.size(box).clickable(action), contentAlignment = Alignment.Center) {
        Image(
            provider = ImageProvider(R.drawable.ic_check_circle_outline),
            contentDescription = "Abhaken",
            modifier = GlanceModifier.size(24.dp),
            colorFilter = ColorFilter.tint(ColorProvider(if (stale) p.muted.copy(alpha = 0.35f) else p.muted)),
        )
    }
}
