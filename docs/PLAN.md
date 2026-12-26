# Koe – Plan

Stack: FastAPI + PostgreSQL (Docker, Pi 5) · Kotlin + Compose · STT auf dem Gerät · ein Claude-Aufruf je Eingabe, nur über das Backend · Bearer-Token + Tailscale · Thin Client.
Regeln: [spec-v1.md](spec-v1.md). Aufbau: [ARCHITECTURE.md](ARCHITECTURE.md). Was geändert wurde: [CHANGELOG.md](../CHANGELOG.md).

## Erledigt

- Backend (Ordner, Todos, Sprache, Settings), Android-App (Liste, Hinzufügen-Button, Aufnahme, Bearbeiten, Ordnerverwaltung), Tailscale-Fernzugriff.
- **v0.3.0:** Themes und Palette (Arctic Mountains), schwebender Look, Kapsel + Hub statt Sidebar, neue Einstellungsseite, Widget-Konfiguration pro Instanz, Motion, Versionierung, Haiku-Korrektur der Spracherkennung, Aufnahme-Widget und App-Shortcut.
- **v0.3.1/0.3.2:** Listen-Widget, Dringend-Widget (+ Fixes).
- **v0.3.3:** lokale Benachrichtigungen. **v0.3.4:** App-Icon. **v0.3.5:** Aufnahme-Polish. **v0.3.6:** Wellen-Rand am Aufnahme-Button.
- **v0.4.0:** Fokus-Ansicht Heute/Morgen. **v0.4.1:** Fokus-Widget, Morgen-Ansicht angepasst.
- **v0.5.0:** Umgebungen prod/dev + Alembic, Profile pro Gerät (Token pro Profil), Erledigt-Heatmap mit Einstellungen, Ordner-Reihenfolge per Ziehen, Einstellungen mit Unterseiten, Widget-Cache bei fehlender Verbindung.

## Als Nächstes

- **v0.5.5 (geplant)**, jeder Punkt später in einem eigenen Branch:
  1. **Heatmap in der App (umgesetzt, Test ausstehend):** Wochentags-Beschriftung links in Zeile 2, 4 und 6 (Di, Do, Sa).
  2. **Heatmap-Widget, Bug (umgesetzt, Test ausstehend):** Beim Breiterziehen (z. B. 4×2) wachsen nur die Monate mit, die Kästchen skalieren nicht, und die neuesten Wochen (z. B. Nov/Dez) liegen außerhalb des sichtbaren Bereichs (wie ein Fenster, das größer als der Bildschirm ist); bei 2×2 sind sie sichtbar. Die aktuelle Woche muss immer rechts sichtbar sein.
  3. **Heatmap-Widget klein (umgesetzt, Test ausstehend):** zusätzlich oder vorerst eine 1×1-Variante testen.
  4. **Dringend-Widget (umgesetzt, Test ausstehend):** Beschriftung „Dringend“ sichtbar, Text größer und auffälliger.
  5. **Unerledigtes automatisch übernehmen (umgesetzt, Test ausstehend):** neuer Schalter pro Profil „Unerledigtes automatisch übernehmen“ (Standard aus). Wenn an, bleiben offene, für heute geplante einmalige Todos nach dem Tageswechsel (`reset_hour`) für den neuen Tag geplant, statt still zurückzufallen; Hinweis „von gestern“ bzw. „seit N Tagen“. Umsetzung im Backend beim Abruf (kein Cron), Einstellung am Profil (Migration). Wenn aus: Verhalten wie bisher (Vorschlag „gestern geplant“).
  6. **Fokus-Modus, Einplanen vs. Abhaken (umgesetzt, Test ausstehend):** Im Morgen-Modus sieht Einplanen aus wie Abhaken (Häkchen) – irritierend. Häkchen nur noch für „erledigt“; Einplanen bekommt ein eigenes Symbol (z. B. Plus → nach dem Tippen gefülltes Kalender-/Stern-Symbol), in beiden Modi einheitlich.
  7. **Widget-Icons in Theme-Farbe (umgesetzt, Test ausstehend):** Mikrofon und andere Icons der Glas-Widgets sind fest blau (`#2E6AC6`/`#75CCFF` aus dem alten Arctic-Theme); sie sollen die Akzentfarbe des aktiven Themes nutzen wie der Rest der Widgets.
  8. **Beobachten:** Taucht in den Widgets trotz Cache (seit v0.5.0) noch der Hinweis „Tailscale verbunden?“ auf? Falls ja → Bug.
  9. **Lizenz:** erledigt (MIT → Copyright).
  10. **Web-Ansicht für den PC (umgesetzt, Test ausstehend):** Lesen und Abhaken unter `/web`, Pi-Deploy nötig.
- **v0.5.4 (released):** drei Themes (Arctic Mountains neu, Polar Skies, Volcanic Glow), Farb-Plätze statt Familien (Migration `0005`), App-Icon je Theme (optional), Heatmap-Widget (erledigt). Pi-Deploy nötig.
- Überfällig-Label auf die Theme-Warnfarbe (Bernstein) umstellen; der Code färbt noch Rot (`overdueLabelColorHex`).
- Haiku-`question`: Rückfrage im Backend auslösen und in der UI beantwortbar machen (das Backend setzt `question` bisher nie, TODO in `voice.py`).
- Sperrbildschirm-Aufnahme (Kachel, Keyguard-Widget, Ergebnis-Benachrichtigung).
- **v0.5.0** (released; offen bleibt Punkt 5, verschoben):
  1. **Erledigt:** Umgebungen (prod/dev) + Alembic.
  2. **Erledigt:** Profile pro Gerät: Token pro Profil, Admin-Skript, Profilname in den Einstellungen, Ordnername eindeutig pro Profil, eigenes „Allgemein“ je Profil, Voice-Kontext nur aus dem eigenen Profil. Bestehende Daten und bisheriger Token → Terrys Profil.
  3. **Erledigt:** Tabelle `completions` + Heatmap unter dem Heute/Morgen-Toggle: letzte 3 Monate, pro Profil, Stufen 0 leer (neutraler Ton) / 1–2 / 3–4 / 5 / 6+ in ICE-Abstufungen; später auch als Widget.
  4. **Erledigt:** Ordner-Reihenfolge per Ziehen in der Ordnerverwaltung (`position` existiert bereits).
  5. Offen: Heute-Todos auf dem Sperrbildschirm: erst Recherche-Spike, Rückfall: ruhige Dauer-Benachrichtigung.

## Geplant

- **Web-Ansicht, Anlegen und Bearbeiten:** Todos im Web anlegen, bearbeiten, löschen und einplanen (bisher nur Lesen und Abhaken).
- **v0.5.6:** automatische DB-Backups (täglicher `pg_dump` per Cron, Rotation 7 Tage/4 Wochen, Kopie per Tailscale auf ein zweites Gerät, Restore-Skript + Test, README-Anleitung „Pi ist tot“).
- Heute-Todos auf dem Sperrbildschirm: Fokus-Widget zusätzlich als keyguard-Widget (Android 16 QPR2+, z. B. Pixel); auf Geräten ohne Unterstützung (Samsung One UI) optional stille Dauer-Benachrichtigung „Heute“ – nach dem Release prüfen.
- Einstellungen pro Profil (Dringend-Schwelle, Tagesbeginn, Zeitzone liegen noch global in der `settings`-Zeile).
- Wochenbalken als Widget (die Historie in `completions` gibt es schon).
- „Nächster Termin“-Widget (gekoppelt an das Kalender-Feature).
- Akzentfarbe wählbar.
- Seitentaste: per `activity-alias` (seit v0.5.4 gibt es Launcher-Aliase je Theme, siehe ARCHITECTURE) als Ziel für „Doppeltippen → App öffnen“ (Samsung), siehe unten „Aufnahme per Geste“.
- DB-Backup per Cron; Tests ausbauen.
- Teilen des Aufnahme-Buttons an Ort und Stelle (nebeneinander).
- Ordner-Reihenfolge per Ziehen (jetzt in v0.5.0, siehe „Als Nächstes“).
- Erledigt-Archiv mit Wiederherstellen.
- Offline: Spracheingabe lokal parken und senden, sobald das Backend wieder erreichbar ist (oder ganz lokale Speicherung mit Sync).
- „Neu“-Markierung für neue Todos und Ordner (offen: wann gilt ein Todo als gesehen?).
- Ordner per Sprache anlegen, Farbe setzen; Todos per Sprache einsortieren (Anlegen und Zuordnen funktionieren bereits).
- Unteraufgaben/Checklisten, Bearbeiten/Löschen per Sprache, Wunschliste, Rezeptbuch (eigenes Projekt), weitere Wiederholungsmuster (z. B. bestimmte Wochentage).
- Popup mit Kategorie-Buttons, wenn die KI unsicher ist (dieselbe Idee wie die `question`-Rückfrage).

## Geparkt

- **Heatmap nach Punkten (Version offen):** normales Todo/Routine = 1, „wichtig“ = 2, mit Deadline (auch dringend) = 3; es zählt der höchste Wert, nicht die Summe. Stufen in 5-Punkte-Schritten (1–4 / 5–9 / 10–14 / 15+), in den Heatmap-Einstellungen anpassbar. Die Punkte werden beim Abhaken in `completions` gespeichert (spätere Änderungen am Todo ändern die Historie nicht); Altdaten = 1 Punkt.
- **Heatmap-Details (Version offen):** Antippen eines Kästchens zeigt „N Punkte · M erledigt“ (`/stats/completions` liefert pro Tag `count` und `points`).
- iOS-Version über Kotlin Multiplatform/Compose Multiplatform; Widgets als eigenes Swift/WidgetKit-Projekt; braucht Mac + Apple-Developer-Account.

### Beschreibung pro Todo
- Optionales Beschreibungsfeld je Todo, von Haiku aus der Sprachaufnahme befüllt, wenn genug Informationen da sind. Grundlage für Benachrichtigungen und den Assistenten-Charakter.

### Termine / Kalender (Stand 14.12.2026)
- Termine gehören in den Kalender, nicht in die Todo-Liste. Keine eigene Termin-Liste in Koe.
- Tendenz: Koe schreibt per `CalendarContract` direkt in den Kalender, sonst als Rückfall ein vorausgefüllter Kalender-Intent. Kein Zugriff auf Google-/Samsung-Konten, der Sync läuft über die Kalender-App. Noch nicht final entschieden.
- Erster Schritt: Titel, ganztägig oder Datum + Uhrzeit (nur Start genannt → 1 h). Ort, Notizen, Videokonferenz, Anhänge später.
- Offen: Wie unterscheidet die App sichtbar zwischen Task (bis Datum erledigen) und Termin (fester Tag/Uhrzeit)? Welcher Kalender wird beschrieben (Auswahl in den Einstellungen)? Das „Nächster Termin“-Widget liest lokal (`READ_CALENDAR`).
- Stand heute: `fixed` wird erkannt und unter `skipped` zurückgegeben; `/calendar/events` ist ein 501-Stub.

### Design-Overhaul (eigener Branch, eher eigener MINOR-Schritt)
- Ziel: intuitiver, moderner, dynamischer, mit Spaß, aber ADHS-tauglich (ruhig, Bewegung nur bei Zustandswechseln). Grundlage: [M3 Motion](https://m3.material.io/styles/motion/overview/how-it-works) (Physics, Springs).
- Ideen: beim Abhaken die ganze Zeile animieren; echter Container-Transform beim Hub; Kapsel als Signature-Element; klarere Hierarchie und Typografie; Leerzustände.
- Vorbereitung: Refs als kurze Aufnahmen/GIFs in `docs/refs/inspo/motion/` mit einer Zeile, was gefällt; Tabelle „Komponente → Effekt → Gefühl“ (z. B. Todo-Zeile / Abhaken / „befriedigend, kurz“).
- Quellen: Mobbin, Dribbble/Behance („task complete animation“, „todo micro interaction“, „ADHD planner app“), Google-Pixel-Apps (M3 Expressive), Things 3, Tiimo, Structured, Finch, Streaks, Rive/LottieFiles.
- Material3 1.5.0-alpha prüfen (`MotionScheme.expressive`, `LoadingIndicator` öffentlich).

### Theme-Charakter (erst wenn die UI steht)
Kleiner Anime-Assistent pro Theme (Arctic: weiße Haare, blaue Augen). Er bewegt sich animiert durch die App, erinnert an offene Todos und könnte selbst der Aufnahme-Button sein: antippen und mit ihm sprechen. Möglicher Aufhänger fürs Marketing.
- Keine echten Unterhaltungen mit dem Assistenten; er spricht von sich aus kurze Erinnerungen wie „Hey, denkst du noch an …?“.
- Ausbaustufen:
  1. Animierte Figur auf dem Bildschirm mit Sprechblasen und vorgefertigten Texten.
  2. Stimme mit vorgefertigten Texten (eingesprochen oder Text-to-Speech) – reicht als Start.
  3. Upgrade: „Freestyle“-Sprüche, die aus Todo und Beschreibung abgeleitet werden (z. B. Todo „Mama ein Geschenk besorgen“, Beschreibung „überlege X oder Y“ → „Weißt du schon, ob du X oder Y für deine Mutter besorgen willst?“). Braucht das Beschreibungsfeld (siehe „Beschreibung pro Todo“) und einen KI-Aufruf pro Spruch.

### Aufnahme per Geste
Prüfen, ob sich die Aufnahme über eine System-Geste starten lässt (One UI: Seitentaste, Gesten, Good Lock). Ein ähnlicher Versuch mit Bitwarden hat bisher nicht geklappt. Hintergrund: [ADR-0001](adr/0001-trigger-method.md), [research-android.md](research-android.md).

## Außerhalb von v1
Unteraufgaben, Bearbeiten/Löschen per Sprache, Wunschliste/Rezeptbuch, Kalender-Termine (`fixed` wird nicht gespeichert), Offline-Sync, „Neu“-Markierung, Hardware-Tasten-Auslöser.
