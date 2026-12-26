package com.twaldow.koe.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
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
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.twaldow.koe.R
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.data.settings.WidgetGlassStyle
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.domain.model.PlanDay
import com.twaldow.koe.domain.model.carriedHint
import com.twaldow.koe.domain.model.Todo
import com.twaldow.koe.ui.theme.KoeThemeDefinition
import com.twaldow.koe.ui.theme.colorHexIn

/**
 * Fokus-Widget "Heute | Morgen" (spec-v1.md §4 "Widgets"): die eingeplanten, offenen einmaligen
 * Todos des Tages (`GET /todos/planned`), keine Routinen, keine Vorschläge. Umschalten per
 * Chevron unten mittig, die Seite wird pro Instanz im Glance-State gemerkt. Abhaken per Kreis
 * ([CompleteFocusTodoAction]); Tippen auf Zeile oder Kopfzeile öffnet die Fokus-Seite im
 * passenden Modus. Gleicher Zustands-/Lade-Mechanismus wie das Listen-Widget (Zustand schreiben →
 * Daten für genau diese Seite laden → rendern).
 */
class FocusWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        // Nur der Startwert (siehe ListWidget): Veränderliches kommt aus dem Glance-State.
        val state = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        val startPage = state[FocusWidgetKeys.PAGE] ?: 0
        val startKey = startPage to (state[WidgetKeys.REFRESH] ?: 0L)
        val startData = loadFocusData(context, pageOf(startPage)).also(::noteLoaded)
        provideContent {
            val prefs = currentState<Preferences>()
            val page = prefs[FocusWidgetKeys.PAGE] ?: 0
            val refresh = prefs[WidgetKeys.REFRESH] ?: 0L
            val error = prefs[WidgetKeys.ERROR]
            val style = remember(refresh) { WidgetSettings.glassStyle(context, appWidgetId) }
            val theme = remember(refresh) { ThemeSettings.selectedThemeBlocking(context) }
            val loaded = loadedState(startKey, startData, page to refresh) {
                loadFocusData(context, pageOf(page)).also(::noteLoaded)
            }
            // Nur Daten zeigen, die zu genau dieser Seite gehören (kein Zwischenstand der anderen).
            val data = loaded.value.takeIf { loaded.key.first == page }
            // Gelesen bei jeder Komposition (TICK ändert sich bei jedem Abhaken).
            val pending = ListWidgetTransient.pendingDone.keys.toSet()
            FocusContent(context, style, theme, data, pageOf(page), error, pending)
        }
    }

    private fun noteLoaded(data: FocusData) {
        if (data is FocusData.Loaded) ListWidgetTransient.prune(data.open.map { it.id }.toSet())
    }
}

private fun pageOf(value: Int) = if (value == 1) PlanDay.TOMORROW else PlanDay.TODAY

@Composable
private fun FocusContent(
    context: Context,
    style: WidgetGlassStyle,
    theme: KoeThemeDefinition,
    data: FocusData?,
    page: PlanDay,
    error: String?,
    pending: Set<Int>,
) {
    val p = widgetPalette(style, theme)
    val base = GlanceModifier.fillMaxSize().background(ImageProvider(style.backgroundRes()))
    val open = openFocus(context, page)

    if (data is FocusData.Failed) {
        CenteredLine(base, data.message, p, open)
        return
    }
    val loaded = data as? FocusData.Loaded
    val rows = loaded?.open?.filter { it.id !in pending }
    // Gerade abgehakte zählen sofort als erledigt (Fortschritt "2 von 5").
    val justDone = loaded?.open?.count { it.id in pending } ?: 0

    Column(modifier = base.padding(horizontal = 10.dp, vertical = 8.dp)) {
        // Kopfzeile: "Heute" / "Morgen" fett, Fortschritt, rechts das Datum des logischen Tages.
        Row(
            modifier = GlanceModifier.fillMaxWidth().clickable(open).padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (page == PlanDay.TODAY) "Heute" else "Morgen",
                style = TextStyle(color = ColorProvider(p.primary), fontSize = 16.sp, fontWeight = FontWeight.Bold),
            )
            if (loaded != null && page == PlanDay.TODAY && loaded.totalToday > 0) {
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    text = "${loaded.doneToday + justDone} von ${loaded.totalToday}",
                    style = TextStyle(color = ColorProvider(p.muted), fontSize = 11.sp),
                )
            }
            Spacer(GlanceModifier.defaultWeight())
            loaded?.let {
                Text(
                    text = formatFocusDate(it.date),
                    style = TextStyle(color = ColorProvider(p.muted), fontSize = 12.sp),
                )
            }
        }

        if (rows == null || rows.isEmpty()) {
            Box(
                modifier = GlanceModifier.defaultWeight().fillMaxWidth().clickable(open),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = when {
                        rows == null -> "Lädt…"
                        page == PlanDay.TOMORROW -> "Noch nichts für morgen"
                        loaded.totalToday > 0 -> "Alles geschafft"
                        else -> "Nichts geplant – tippen zum Planen"
                    },
                    style = TextStyle(color = ColorProvider(p.muted), fontSize = 13.sp, textAlign = TextAlign.Center),
                    modifier = GlanceModifier.padding(horizontal = 12.dp),
                )
            }
        } else {
            LazyColumn(modifier = GlanceModifier.defaultWeight().fillMaxWidth().padding(horizontal = 4.dp)) {
                items(rows, itemId = { it.id.toLong() }) { todo ->
                    FocusRow(todo, loaded.folders[todo.folderId], p, open, loaded.staleSince != null)
                }
            }
        }

        error?.let {
            Text(
                text = it,
                style = TextStyle(color = ColorProvider(p.muted), fontSize = 11.sp, textAlign = TextAlign.Center),
                modifier = GlanceModifier.fillMaxWidth().padding(bottom = 2.dp),
                maxLines = 2,
            )
        }

        loaded?.staleSince?.let { StaleFooter(it, p) }

        // Fuß: Chevron unten mittig, zeigt dezent die aktive Seite (wie im Listen-Widget).
        Row(modifier = GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = GlanceModifier
                    .clickable(actionRunCallback<ToggleFocusPageAction>())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (page == PlanDay.TODAY) "Heute" else "Morgen",
                    style = TextStyle(color = ColorProvider(p.muted), fontSize = 11.sp),
                )
                Spacer(GlanceModifier.width(4.dp))
                Image(
                    provider = ImageProvider(if (page == PlanDay.TODAY) R.drawable.ic_chevron_down else R.drawable.ic_chevron_up),
                    contentDescription = if (page == PlanDay.TODAY) "Zu Morgen wechseln" else "Zu Heute wechseln",
                    modifier = GlanceModifier.size(18.dp),
                    colorFilter = ColorFilter.tint(ColorProvider(p.muted)),
                )
            }
        }
    }
}

/**
 * Abhak-Kreis (Tippfläche 44 dp) + Todo-Text, darunter klein der Ordnername in Ordnerfarbe;
 * wichtig = schmaler Balken in Ordnerfarbe. Tippen auf den Text öffnet die Fokus-Seite.
 */
@Composable
private fun FocusRow(
    todo: Todo,
    folder: com.twaldow.koe.domain.model.Folder?,
    p: WidgetPalette,
    open: androidx.glance.action.Action,
    stale: Boolean,
) {
    Row(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(
            GlanceModifier
                .width(3.dp)
                .height(28.dp)
                .background(ColorProvider(if (todo.important && folder != null) hex(folder.colorHexIn(p.theme)) else Color.Transparent)),
        )
        CheckCircle(
            // Cache-Stand: nicht abhaken (Server evtl. nicht erreichbar), Tippen öffnet die App.
            action = if (stale) open else actionRunCallback<CompleteFocusTodoAction>(actionParametersOf(ListWidgetKeys.TODO_ID to todo.id)),
            p = p,
            box = 44.dp,
            stale = stale,
        )
        Column(modifier = GlanceModifier.defaultWeight().clickable(open).padding(vertical = 4.dp)) {
            Text(
                text = todo.text,
                style = TextStyle(color = ColorProvider(p.primary), fontSize = 15.sp),
                maxLines = 2,
            )
            if (folder != null) FolderLabel(folder, p, 10.sp)
            todo.carriedHint()?.let {
                Text(text = it, style = TextStyle(color = ColorProvider(p.muted), fontSize = 10.sp), maxLines = 1)
            }
        }
    }
}

/** Chevron unten mittig: zwischen Heute und Morgen umschalten (atomar im State, dann Laden). */
class ToggleFocusPageAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        FocusWidget().touch(context, glanceId) { prefs ->
            prefs.remove(WidgetKeys.ERROR)
            prefs[FocusWidgetKeys.PAGE] = 1 - (prefs[FocusWidgetKeys.PAGE] ?: 0)
        }
    }
}

/**
 * Abhak-Kreis: wie im Listen-Widget (sofort ausblenden, `POST /todos/{id}/complete`, danach
 * Fokus-, Listen- und Dringend-Widgets neu laden; bei Fehler erscheint das Todo wieder).
 */
class CompleteFocusTodoAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val todoId = parameters[ListWidgetKeys.TODO_ID] ?: return
        completeFromWidget(context, glanceId, FocusWidget(), todoId, "FocusWidget")
    }
}

object FocusWidgetKeys {
    /** Aktive Seite dieser Instanz: 0 = Heute, 1 = Morgen. */
    val PAGE = intPreferencesKey("focus_page")
}
