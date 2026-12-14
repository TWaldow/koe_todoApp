package com.twaldow.koe.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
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
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.twaldow.koe.MainActivity
import com.twaldow.koe.data.settings.WidgetGlassStyle
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.ui.theme.KoeThemeDefinition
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
)

internal fun widgetPalette(style: WidgetGlassStyle, theme: KoeThemeDefinition): WidgetPalette = when (style) {
    WidgetGlassStyle.WHITE -> WidgetPalette(
        primary = Color(0xFF1B1F24),
        muted = Color(0xFF6A7078),
        warning = hex(theme.light.warningStrong),
        glassBaseHex = "#FFFFFF",
    )
    WidgetGlassStyle.BLACK -> WidgetPalette(
        primary = Color(0xFFF2F4F7),
        muted = Color(0xFFA3AAB3),
        warning = hex(theme.dark.warning),
        glassBaseHex = "#000000",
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

internal const val MIN_FOLDER_TEXT_CONTRAST = 3.0
