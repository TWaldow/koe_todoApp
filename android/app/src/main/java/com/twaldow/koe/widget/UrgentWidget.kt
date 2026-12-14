package com.twaldow.koe.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.twaldow.koe.MainActivity
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.data.settings.WidgetGlassStyle
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.ui.theme.KoeThemeDefinition
import com.twaldow.koe.util.contrastRatio
import com.twaldow.koe.util.needsDarkText

/** Ab dieser Höhe zeigt das Widget die Liste (2x2), darunter nur das dringendste Todo (4x1). */
private val LIST_MIN_HEIGHT = 100.dp

/** Ab dieser Höhe darf der Todo-Text im kompakten Widget zwei Zeilen haben. */
private val COMPACT_TWO_LINES_MIN_HEIGHT = 72.dp

/**
 * Dringend-Widget (spec-v1.md §4 "Widgets"): zeigt dringende Todos, "Alle Ordner" oder ein
 * bestimmter Ordner (pro Instanz konfigurierbar). 4x1: nur das dringendste Todo (+ "+N");
 * 2x2: scrollbare Liste. Lesend - Abhaken gibt es nur in der App; Tippen öffnet die App.
 */
class UrgentWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val style = WidgetSettings.glassStyle(context, appWidgetId)
        val folderFilter = WidgetSettings.urgentFolderId(context, appWidgetId)
        val theme = ThemeSettings.selectedTheme(context)
        val data = loadUrgentData(folderFilter)
        provideContent {
            UrgentContent(context = context, style = style, theme = theme, data = data, folderFilter = folderFilter)
        }
    }
}

/** Farben je Glas-Variante, unabhängig vom App-Hell/Dunkel; Warnfarbe aus dem Theme. */
private class UrgentPalette(
    val primary: Color,
    val muted: Color,
    val warning: Color,
    /** Grundfarbe des Glases (Hex), für die Kontrastprüfung der Ordnerfarbe. */
    val glassBaseHex: String,
)

private fun palette(style: WidgetGlassStyle, theme: KoeThemeDefinition): UrgentPalette = when (style) {
    WidgetGlassStyle.WHITE -> UrgentPalette(
        primary = Color(0xFF1B1F24),
        muted = Color(0xFF6A7078),
        warning = hex(theme.light.warningStrong),
        glassBaseHex = "#FFFFFF",
    )
    WidgetGlassStyle.BLACK -> UrgentPalette(
        primary = Color(0xFFF2F4F7),
        muted = Color(0xFFA3AAB3),
        warning = hex(theme.dark.warning),
        glassBaseHex = "#000000",
    )
}

private fun hex(value: String) = Color(android.graphics.Color.parseColor(value))

/** Öffnet die App, wenn möglich im passenden Ordner (siehe MainActivity.EXTRA_FOLDER_ID). Die
 * data-Uri macht jeden Intent eindeutig (Extras zählen für PendingIntents nicht). */
private fun openApp(context: Context, folderId: Int?): Action {
    val intent = Intent(context, MainActivity::class.java)
    if (folderId != null) {
        intent.putExtra(MainActivity.EXTRA_FOLDER_ID, folderId)
        intent.data = Uri.parse("koe://folder/$folderId")
    }
    return actionStartActivity(intent)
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
    data: UrgentData,
    folderFilter: Int?,
) {
    val p = palette(style, theme)
    val size = LocalSize.current
    val base = GlanceModifier.fillMaxSize().background(ImageProvider(style.backgroundRes()))

    when {
        data is UrgentData.Failed -> CenteredLine(base, data.message, p, openApp(context, folderFilter))
        data is UrgentData.Loaded && data.items.isEmpty() ->
            CenteredLine(base, "Keine dringenden Todos", p, openApp(context, folderFilter))
        data is UrgentData.Loaded && size.height < LIST_MIN_HEIGHT ->
            CompactContent(context, base, data, p, size.height >= COMPACT_TWO_LINES_MIN_HEIGHT)
        data is UrgentData.Loaded -> ListContent(context, base, data, p)
    }
}

/** Leerzustand und Fehler: ein ruhiger, zentrierter, gedämpfter Einzeiler; Tippen öffnet die App. */
@Composable
private fun CenteredLine(base: GlanceModifier, message: String, p: UrgentPalette, onClick: Action) {
    Box(modifier = base.clickable(onClick).padding(16.dp), contentAlignment = Alignment.Center) {
        Text(
            text = message,
            style = TextStyle(color = ColorProvider(p.muted), fontSize = 13.sp, textAlign = TextAlign.Center),
            maxLines = 3,
        )
    }
}

/**
 * 4x1: das dringendste Todo. Lockere Verteilung statt einer Kante: Ordnername links oben, der
 * Todo-Text größer und eingerückt darunter, rechts Deadline (rechtsbündig) und dezent "+N".
 */
@Composable
private fun CompactContent(
    context: Context,
    base: GlanceModifier,
    data: UrgentData.Loaded,
    p: UrgentPalette,
    twoLines: Boolean,
) {
    val first = data.items.first()
    val more = data.items.size - 1
    Box(
        modifier = base.clickable(openApp(context, first.folder.id)).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                FolderLabel(first.folder, p, 12.sp)
                Text(
                    text = first.todo.text,
                    style = TextStyle(color = ColorProvider(p.primary), fontSize = 16.sp),
                    maxLines = if (twoLines) 2 else 1,
                    modifier = GlanceModifier.padding(start = 12.dp),
                )
            }
            Column(modifier = GlanceModifier.padding(start = 8.dp), horizontalAlignment = Alignment.End) {
                first.todo.daysUntilDue?.let { DeadlineLabel(it, p) }
                if (more > 0) {
                    Text(text = "+$more", style = TextStyle(color = ColorProvider(p.muted), fontSize = 11.sp))
                }
            }
        }
    }
}

/**
 * 2x2: scrollbare Liste. Bei "Alle Ordner" trägt jede Zeile ihren Ordnernamen (links) und die
 * Deadline (rechts), der Text sitzt eingerückt darunter; bei einem bestimmten Ordner steht der
 * Name einmal oben als Titel und die Zeilen zeigen Text links, Deadline rechts.
 */
@Composable
private fun ListContent(context: Context, base: GlanceModifier, data: UrgentData.Loaded, p: UrgentPalette) {
    Column(modifier = base.padding(horizontal = 14.dp, vertical = 12.dp)) {
        data.folder?.let {
            FolderLabel(it, p, 13.sp)
            Spacer(modifier = GlanceModifier.height(10.dp))
        }
        LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
            items(data.items, itemId = { it.todo.id.toLong() }) { item ->
                val rowModifier = GlanceModifier.fillMaxWidth().clickable(openApp(context, item.folder.id))
                if (data.folder == null) {
                    Column(modifier = rowModifier.padding(bottom = 14.dp)) {
                        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = GlanceModifier.defaultWeight()) { FolderLabel(item.folder, p, 11.sp) }
                            item.todo.daysUntilDue?.let { DeadlineLabel(it, p) }
                        }
                        Text(
                            text = item.todo.text,
                            style = TextStyle(color = ColorProvider(p.primary), fontSize = 15.sp),
                            maxLines = 2,
                            modifier = GlanceModifier.padding(start = 10.dp),
                        )
                    }
                } else {
                    Row(
                        modifier = rowModifier.padding(bottom = 14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = item.todo.text,
                            style = TextStyle(color = ColorProvider(p.primary), fontSize = 15.sp),
                            maxLines = 2,
                            modifier = GlanceModifier.defaultWeight(),
                        )
                        item.todo.daysUntilDue?.let {
                            Box(modifier = GlanceModifier.padding(start = 8.dp, top = 2.dp)) { DeadlineLabel(it, p) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Ordnername: fett, kleiner als der Todo-Text, in Ordnerfarbe. Reicht der Kontrast der
 * Ordnerfarbe zum Glas nicht (z. B. gelb auf Weiß), sitzt der Name stattdessen auf einer
 * Fläche in Ordnerfarbe mit schwarzer/weißer Schrift (Helligkeitsberechnung, needsDarkText).
 */
@Composable
private fun FolderLabel(folder: Folder, p: UrgentPalette, fontSize: TextUnit) {
    val folderHex = folder.colorHex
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

/** Klein, rechtsbündig; überfällig in der Theme-Warnfarbe, sonst gedämpft. */
@Composable
private fun DeadlineLabel(days: Int, p: UrgentPalette) {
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

private const val MIN_FOLDER_TEXT_CONTRAST = 3.0
