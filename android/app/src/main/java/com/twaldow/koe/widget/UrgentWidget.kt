package com.twaldow.koe.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.data.settings.WidgetGlassStyle
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.ui.theme.KoeThemeDefinition

/** Ab dieser Höhe zeigt das Widget die Liste (2x2), darunter nur das dringendste Todo (4x1). */
private val LIST_MIN_HEIGHT = 100.dp

/** Ab dieser Höhe darf der Todo-Text im kompakten Widget zwei Zeilen haben (3 Zeilen insgesamt). */
private val COMPACT_TWO_LINES_MIN_HEIGHT = 92.dp

/**
 * Dringend-Widget (spec-v1.md §4 "Widgets"): zeigt dringende Todos, "Alle Ordner" oder ein
 * bestimmter Ordner (pro Instanz konfigurierbar). 4x1: nur das dringendste Todo (+ "+N");
 * 2x2: scrollbare Liste. Abhaken direkt im Widget ([CompleteUrgentTodoAction]); Tippen auf
 * den Text öffnet die App.
 */
class UrgentWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        // Nur der Startwert (siehe ListWidget): Veränderliches kommt aus dem Glance-State.
        val state = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        val startFolder = WidgetSettings.urgentFolderId(context, appWidgetId)
        val startKey = startFolder to (state[WidgetKeys.REFRESH] ?: 0L)
        val startData = loadUrgentData(context, startFolder).also(::noteLoaded)
        provideContent {
            val prefs = currentState<Preferences>()
            val refresh = prefs[WidgetKeys.REFRESH] ?: 0L
            val error = prefs[WidgetKeys.ERROR]
            val style = remember(refresh) { WidgetSettings.glassStyle(context, appWidgetId) }
            val folderFilter = remember(refresh) { WidgetSettings.urgentFolderId(context, appWidgetId) }
            val theme = remember(refresh) { ThemeSettings.selectedThemeBlocking(context) }
            val loaded = loadedState(startKey, startData, folderFilter to refresh) {
                loadUrgentData(context, folderFilter).also(::noteLoaded)
            }
            val data = loaded.value.takeIf { loaded.key.first == folderFilter }
            val pending = ListWidgetTransient.pendingDone.keys.toSet()
            UrgentContent(context, style, theme, data, folderFilter, error, pending)
        }
    }

    private fun noteLoaded(data: UrgentData) {
        if (data is UrgentData.Loaded) ListWidgetTransient.prune(data.items.map { it.todo.id }.toSet())
    }
}

private fun deadlineText(days: Int): String = when {
    days < -1 -> "${-days} Tage überfällig"
    days == -1 -> "1 Tag überfällig"
    days == 0 -> "heute"
    days == 1 -> "noch 1 Tag"
    else -> "noch $days Tage"
}

@Composable
private fun UrgentContent(
    context: Context,
    style: WidgetGlassStyle,
    theme: KoeThemeDefinition,
    data: UrgentData?,
    folderFilter: Int?,
    error: String?,
    pending: Set<Int>,
) {
    val p = widgetPalette(style, theme)
    val size = LocalSize.current
    val base = GlanceModifier.fillMaxSize().background(ImageProvider(style.backgroundRes()))

    when {
        data == null -> CenteredLine(base, "Lädt…", p, openApp(context, folderFilter))
        data is UrgentData.Failed -> CenteredLine(base, data.message, p, openApp(context, folderFilter))
        data is UrgentData.Loaded -> {
            // Gerade abgehakte sofort ausblenden: im 4x1 rückt das nächste nach.
            val items = data.items.filter { it.todo.id !in pending }
            when {
                items.isEmpty() -> CenteredLine(
                    base,
                    error ?: buildString {
                        append("Keine dringenden Todos")
                        data.staleSince?.let { append("\n").append(formatStaleStamp(it)) }
                    },
                    p,
                    openApp(context, folderFilter),
                )
                size.height < LIST_MIN_HEIGHT ->
                    CompactContent(context, base, items, p, size.height >= COMPACT_TWO_LINES_MIN_HEIGHT, error, data.staleSince)
                else -> ListContent(context, base, data, items, p, error)
            }
        }
    }
}

/** Abhak-Kreis eines dringenden Todos (gleiche Optik/Aktion-Schema wie im Listen-Widget). */
@Composable
private fun UrgentCheck(todoId: Int, p: WidgetPalette, stale: Boolean, open: androidx.glance.action.Action) {
    // Cache-Stand: nicht abhaken (Server evtl. nicht erreichbar), Tippen öffnet die App.
    CheckCircle(
        action = if (stale) open else actionRunCallback<CompleteUrgentTodoAction>(actionParametersOf(ListWidgetKeys.TODO_ID to todoId)),
        p = p,
        stale = stale,
    )
}

/**
 * Zeile 3: Deadline und ggf. "+N", klein und rechtsbündig; im kompakten Widget links "Stand HH:MM"
 * ([staleLabel]), wenn der Cache gezeigt wird. Leer, wenn es nichts zu zeigen gibt.
 */
@Composable
private fun MetaRow(days: Int?, more: Int, p: WidgetPalette, staleLabel: String? = null) {
    if (days == null && more <= 0 && staleLabel == null) return
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        staleLabel?.let {
            Text(text = it, style = TextStyle(color = ColorProvider(p.muted), fontSize = 10.sp), maxLines = 1)
        }
        Spacer(GlanceModifier.defaultWeight())
        days?.let { DeadlineLabel(it, p) }
        if (more > 0) {
            Text(
                text = if (days != null) "  +$more" else "+$more",
                style = TextStyle(color = ColorProvider(p.muted), fontSize = 11.sp),
            )
        }
    }
}

/** Ruhiger Einzeiler bei einem Fehler (Todo bleibt sichtbar). */
@Composable
private fun ErrorLine(error: String?, p: WidgetPalette) {
    error?.let {
        Text(
            text = it,
            style = TextStyle(color = ColorProvider(p.muted), fontSize = 11.sp),
            maxLines = 1,
            modifier = GlanceModifier.fillMaxWidth(),
        )
    }
}

/**
 * 4x1: das dringendste Todo in drei Zeilen: Ordnername (fett, links), Abhak-Kreis + Todo-Text
 * in voller Breite, darunter rechtsbündig Deadline und ggf. "+N". Die Deadline nimmt dem Text
 * so keinen Platz mehr weg.
 */
@Composable
private fun CompactContent(
    context: Context,
    base: GlanceModifier,
    items: List<UrgentItem>,
    p: WidgetPalette,
    twoLines: Boolean,
    error: String?,
    staleSince: Long?,
) {
    val first = items.first()
    val open = openApp(context, first.folder.id)
    Column(
        modifier = base.padding(start = 8.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = GlanceModifier.padding(start = 8.dp).clickable(open)) { UrgentHeading(p, first.folder, 12.sp) }
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            UrgentCheck(first.todo.id, p, staleSince != null, open)
            Text(
                text = first.todo.text,
                style = TextStyle(color = ColorProvider(p.primary), fontSize = 18.sp, fontWeight = FontWeight.Medium),
                maxLines = if (twoLines) 2 else 1,
                modifier = GlanceModifier.defaultWeight().clickable(open),
            )
        }
        Box(modifier = GlanceModifier.fillMaxWidth().clickable(open)) {
            MetaRow(first.todo.daysUntilDue, items.size - 1, p, staleSince?.let(::formatStaleStamp))
        }
        ErrorLine(error, p)
    }
}

/**
 * 2x2: scrollbare Liste, pro Eintrag dasselbe Drei-Zeilen-Schema (Ordnername nur bei "Alle
 * Ordner", sonst einmal oben als Titel; Abhak-Kreis + Text; Deadline rechtsbündig darunter).
 */
@Composable
private fun ListContent(
    context: Context,
    base: GlanceModifier,
    data: UrgentData.Loaded,
    items: List<UrgentItem>,
    p: WidgetPalette,
    error: String?,
) {
    Column(modifier = base.padding(horizontal = 10.dp, vertical = 12.dp)) {
        Box(modifier = GlanceModifier.padding(start = 6.dp)) { UrgentHeading(p, data.folder, 13.sp) }
        Spacer(modifier = GlanceModifier.height(6.dp))
        ErrorLine(error, p)
        LazyColumn(modifier = GlanceModifier.defaultWeight().fillMaxWidth()) {
            items(items, itemId = { it.todo.id.toLong() }) { item ->
                val open = openApp(context, item.folder.id)
                Column(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    if (data.folder == null) {
                        Box(modifier = GlanceModifier.padding(start = 6.dp).clickable(open)) { FolderLabel(item.folder, p, 11.sp) }
                    }
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        UrgentCheck(item.todo.id, p, data.staleSince != null, open)
                        Text(
                            text = item.todo.text,
                            style = TextStyle(color = ColorProvider(p.primary), fontSize = 17.sp, fontWeight = FontWeight.Medium),
                            maxLines = 2,
                            modifier = GlanceModifier.defaultWeight().clickable(open),
                        )
                    }
                    Box(modifier = GlanceModifier.fillMaxWidth().padding(end = 6.dp).clickable(open)) {
                        MetaRow(item.todo.daysUntilDue, 0, p)
                    }
                }
            }
        }
        data.staleSince?.let { StaleFooter(it, p) }
    }
}

/**
 * Überschrift "Dringend" in der Theme-Warnfarbe, damit klar ist, was das Widget zeigt. Optional
 * gefolgt von einem Ordnernamen (4x1: Ordner des dringendsten Todos, 2x2: gewählter Ordner).
 */
@Composable
private fun UrgentHeading(p: WidgetPalette, folder: Folder?, folderSize: TextUnit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Dringend",
            style = TextStyle(color = ColorProvider(p.warning), fontSize = 13.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
        if (folder != null) {
            Text(text = "  ·  ", style = TextStyle(color = ColorProvider(p.muted), fontSize = folderSize))
            FolderLabel(folder, p, folderSize)
        }
    }
}

/** Klein, rechtsbündig; überfällig in der Theme-Warnfarbe, sonst gedämpft. */
@Composable
private fun DeadlineLabel(days: Int, p: WidgetPalette) {
    Text(
        text = deadlineText(days),
        style = TextStyle(
            color = ColorProvider(if (days < 0) p.warning else p.muted),
            fontSize = 11.sp,
            textAlign = TextAlign.End,
        ),
        maxLines = 1,
    )
}
