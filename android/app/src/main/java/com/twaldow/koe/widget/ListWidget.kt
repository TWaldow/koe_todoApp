package com.twaldow.koe.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.twaldow.koe.R
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.data.settings.WidgetGlassStyle
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.domain.model.Todo
import com.twaldow.koe.ui.theme.KoeThemeDefinition

/**
 * Listen-Widget (spec-v1.md §4 "Widgets"): offene Todos eines Ordners, Kopfzeile ‹ Ordner ›
 * wechselt den Ordner (Reihenfolge nach `position`, rundum), zwei Seiten "Einmalig" und
 * "Wiederkehrend" (Chevron unten mittig). Dringende gehören dem Dringend-Widget. Abhaken
 * direkt im Widget ([CompleteTodoAction]), Bearbeiten nur in der App (Tippen auf den Text
 * öffnet sie im Ordner). Ordner und Seite werden pro Instanz gemerkt.
 */
class ListWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val style = WidgetSettings.glassStyle(context, appWidgetId)
        val theme = ThemeSettings.selectedTheme(context)
        val data = loadListData(WidgetSettings.listFolderId(context, appWidgetId))
        // Fiel der gemerkte Ordner weg (gelöscht), wird der Ersatz ab jetzt gemerkt.
        if (data is ListData.Loaded) WidgetSettings.setListFolderId(context, appWidgetId, data.folder.id)
        val page = WidgetSettings.listPage(context, appWidgetId)
        val error = ListWidgetTransient.errors.remove(appWidgetId)
        val pending = ListWidgetTransient.pendingDone.toSet()
        provideContent {
            ListContent(context, style, theme, data, page, error, pending)
        }
    }
}

/** Eine Zeile der scrollbaren Liste: Unterüberschrift oder Todo. */
private sealed interface ListRow {
    val itemId: Long

    data class Sub(val title: String, val index: Int) : ListRow {
        override val itemId get() = -1L - index
    }

    data class Item(val todo: Todo) : ListRow {
        override val itemId get() = todo.id.toLong()
    }
}

private fun rowsFor(data: ListData.Loaded, page: Int, pending: Set<Int>): List<ListRow> {
    fun open(list: List<Todo>) = list.filter { it.id !in pending }.map { ListRow.Item(it) }
    return if (page == 0) {
        open(data.open.oneTime)
    } else {
        buildList {
            listOf("Täglich" to data.open.daily, "Wöchentlich" to data.open.weekly, "Monatlich" to data.open.monthly)
                .forEachIndexed { index, (title, todos) ->
                    val items = open(todos)
                    if (items.isNotEmpty()) {
                        add(ListRow.Sub(title, index))
                        addAll(items)
                    }
                }
        }
    }
}

@Composable
private fun ListContent(
    context: Context,
    style: WidgetGlassStyle,
    theme: KoeThemeDefinition,
    data: ListData,
    page: Int,
    error: String?,
    pending: Set<Int>,
) {
    val p = widgetPalette(style, theme)
    val base = GlanceModifier.fillMaxSize().background(ImageProvider(style.backgroundRes()))

    if (data !is ListData.Loaded) {
        CenteredLine(base, (data as ListData.Failed).message, p, openApp(context, null))
        return
    }
    val rows = rowsFor(data, page, pending)
    val folder = data.folder

    Column(modifier = base.padding(horizontal = 10.dp, vertical = 8.dp)) {
        // Kopfzeile: ‹ Ordnername ›
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (data.folders.size > 1) NavArrow(R.drawable.ic_chevron_left, -1, p) else Spacer(GlanceModifier.size(36.dp))
            Box(modifier = GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                FolderLabel(folder, p, 15.sp)
            }
            if (data.folders.size > 1) NavArrow(R.drawable.ic_chevron_right, 1, p) else Spacer(GlanceModifier.size(36.dp))
        }

        if (rows.isEmpty()) {
            Box(modifier = GlanceModifier.defaultWeight().fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Nichts offen",
                    style = TextStyle(color = ColorProvider(p.muted), fontSize = 13.sp, textAlign = TextAlign.Center),
                )
            }
        } else {
            LazyColumn(modifier = GlanceModifier.defaultWeight().fillMaxWidth().padding(horizontal = 4.dp)) {
                items(rows, itemId = { it.itemId }) { row ->
                    when (row) {
                        is ListRow.Sub -> Text(
                            text = row.title,
                            style = TextStyle(color = ColorProvider(p.muted), fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            modifier = GlanceModifier.padding(start = 12.dp, top = if (row.index == 0) 2.dp else 10.dp, bottom = 4.dp),
                        )
                        is ListRow.Item -> TodoRow(context, row.todo, folder.id, folder.colorHex, p)
                    }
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

        // Fuß: Chevron unten mittig, zeigt dezent die aktive Seite.
        Row(modifier = GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = GlanceModifier
                    .clickable(actionRunCallback<TogglePageAction>())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (page == 0) "Einmalig" else "Wiederkehrend",
                    style = TextStyle(color = ColorProvider(p.muted), fontSize = 11.sp),
                )
                Spacer(GlanceModifier.width(4.dp))
                Image(
                    provider = ImageProvider(if (page == 0) R.drawable.ic_chevron_down else R.drawable.ic_chevron_up),
                    contentDescription = if (page == 0) "Zu Wiederkehrend wechseln" else "Zu Einmalig wechseln",
                    modifier = GlanceModifier.size(18.dp),
                    colorFilter = ColorFilter.tint(ColorProvider(p.muted)),
                )
            }
        }
    }
}

@Composable
private fun NavArrow(iconRes: Int, direction: Int, p: WidgetPalette) {
    Box(
        modifier = GlanceModifier
            .size(36.dp)
            .clickable(actionRunCallback<SwitchFolderAction>(actionParametersOf(ListWidgetKeys.DIRECTION to direction))),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(iconRes),
            contentDescription = if (direction < 0) "Vorheriger Ordner" else "Nächster Ordner",
            modifier = GlanceModifier.size(22.dp),
            colorFilter = ColorFilter.tint(ColorProvider(p.muted)),
        )
    }
}

/** Abhak-Kreis + Todo-Text (Hauptschrift); wichtig = schmaler Balken in Ordnerfarbe wie in der App. */
@Composable
private fun TodoRow(context: Context, todo: Todo, folderId: Int, folderHex: String, p: WidgetPalette) {
    Row(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(
            GlanceModifier
                .width(3.dp)
                .height(22.dp)
                .background(ColorProvider(if (todo.important) hex(folderHex) else Color.Transparent)),
        )
        Box(
            modifier = GlanceModifier
                .size(40.dp)
                .clickable(actionRunCallback<CompleteTodoAction>(actionParametersOf(ListWidgetKeys.TODO_ID to todo.id))),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_check_circle_outline),
                contentDescription = "Abhaken",
                modifier = GlanceModifier.size(24.dp),
                colorFilter = ColorFilter.tint(ColorProvider(p.muted)),
            )
        }
        Text(
            text = todo.text,
            style = TextStyle(color = ColorProvider(p.primary), fontSize = 15.sp),
            maxLines = 2,
            modifier = GlanceModifier.defaultWeight().clickable(openApp(context, folderId)).padding(vertical = 6.dp),
        )
    }
}
