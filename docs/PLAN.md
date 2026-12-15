# Plan

## v1 scope

- Voice capture via in-app add button (hold to record, slide up to lock)
  and a home widget with a long-press record button
- Speech → text on-device (Android `SpeechRecognizer`) → backend → Claude
  Haiku parses into one or more todos
- Folders with color ("Allgemein" is the default and not deletable);
  Routine is a view, not a folder
- Home screen widgets: record widget (1x1, 2x1, 2x2, resizable), list widget
  (per folder, check-off in place, no routine view, no urgent todos), urgent widget
- Edit todos in-app only
- Self-hosted backend in Docker on a Raspberry Pi 5, reachable over
  Tailscale (always-on VPN on the phone)

Details: [spec-v1.md](spec-v1.md).

## Stack (settled)

FastAPI + PostgreSQL in Docker on a Pi 5 · Kotlin + Jetpack Compose ·
on-device STT · one Claude call per input, backend only · static bearer
token from `.env` + Tailscale · thin client, no local store.

## Slices

| Slice | Status |
|---|---|
| Hardware-key trigger spike | Dropped for v1 |
| Backend: folders, todos, voice-todos, Claude parsing | Done, merged to `main` |
| Android app: folders, todo list, add button with recording | Built, first test run done (21.10.) |
| Fixes from first test run (see CONTEXT.md) | Done |
| UI v0.2: colored header, rounded list sheet, hamburger + sidebar (Settings, manage folders) | Done |
| UI v0.2: light/dark theme toggle, row colors (surfaceVariant, complementary overdue label) | Done |
| UI v0.2: animations (add-button drag/split, press highlight, swipe color blend) | Done |
| Record widget + app shortcut (RecordActivity, shared recording ViewModel) | Done |
| Widget glass design fix (shared `WidgetGlass.kt` base, white/black variants, fixed-size circle + label, Settings) | Done |
| Backend: implement Haiku `question` + answerable "Rückfrage" UI in record screen/add button | Open (small follow-up; backend never sets `question` yet, see TODO in `voice.py`) |
| List widget (per folder / routine) | Next (siehe unten) |
| Remote access via Tailscale (always-on VPN on the phone) | Done |
| UI v0.3: list polish (check-off without snackbar/undo via re-tap, optimistic update, important-row bar instead of full color, sort important-first + done-last) | Done |
| Spec decisions (server settings, urgent area, folder delete dialog) | Done |
| STT language-switch spike | Dropped, not merged |
| STT correction via Haiku (`/voice-todos/correct`, no glossary/setting) | Done |
| Polish: accent color | Later |
| UI-Themes: Palette + Theme-System (`ui/theme/`, Arctic Mountains) | Done |
| UI-Themes: Datenmodell (Ordnerfarbe als Familie+Stufe, Backend+App) | Done (Migration bewusst zurückgestellt bis Phase 6 Merge, dann ein sauberer Deploy) |
| UI-Themes: schwebender Look (kein Rand, weiche Schatten) | Done |
| UI-Themes: Theme-Auswahl in Einstellungen | Done |
| UI-Themes: Merge + Widgets ans Theme anpassen | Done |
| Versionierung (VERSION, Android/Backend lesen daraus, CHANGELOG.md) | Done |
| UI v0.3 "Kapsel als Tor": Sidebar weg, Kapsel-Gesten (Tippen/Pull/Long-Press), Hub (Ordner-Chips, Einstellungen-Link) | Done |
| UI v0.3: Einstellungsseite neu bauen (Gruppen, Zeitzone automatisch, Server-Status, Labor) + Kapsel immer sichtbar | Done |
| UI v0.3: Widget-Konfiguration (Design pro Instanz) + Expressive Motion | Done |
| Slice ui_v0.3 insgesamt: nach `main` gemergt, als v0.3.0 released und getaggt (Branch gelöscht) | Done |
| Pi: v0.3.0 deployen + `migrate_folder_colors.py` (Trockenlauf, dann `--apply`) | Zu prüfen |
| Überfällig-Label auf Theme-Warnfarbe umstellen (Code färbt noch Rot, siehe spec §4) | Open |
| Aufnahme-Widget 2x1 + 2x2, per Ziehen skalierbar | **Next** |
| Dringend-Widget (ordnerübergreifend, 4x1 + 2x2) | Open |
| Listen-Widget (Ordner ◀ ▶, Einmalig/Wiederkehrend per Chevron, ohne Dringende, 3x2–4x4, `WidgetConfigScaffold`) | Open |
| Widget-Fixes (v0.3.2): Listen-Widget Zustand/Laden, Dringend-Widget Abhaken + 3 Zeilen | Done |
| Lokale Benachrichtigungen (Dringend morgens/mittags, Planen, Morgen steht an; WorkManager) – v0.3.3 | Done, Pi-Deploy für `within_days` nötig |
| v0.3.5 erledigt: Aufnahme-Polish (Schwarzes Glas lesbar, Pausen im Button, Wischen-zum-Verwerfen, bubbly Teilen, mitwandernde Blase, ruhiger Ordnerwechsel) | Done |
| v0.3.6 erledigt: Wellen-Rand des Aufnahme-Buttons | Done |
| v0.4.0: Fokus-Ansicht „Heute \| Morgen“ (`planned_for`, Planungsmodus, Vorschläge, Benachrichtigungen planen ein) | Done, Pi-Deploy nötig (neue Spalte + Endpunkte) |
| v0.4.1: Morgen-Ansicht angepasst (Heute-Geplantes aus Vorschlägen/„Alle offenen“ raus, eigener Abschnitt „Schon für heute geplant“, übernommene zuerst) + Fokus-Widget „Heute \| Morgen“ | Done, Pi-Deploy nötig (`/todos/suggestions`, `/todos/open`, `carried_over`) |
| Später: Abschluss-Historie im Backend (→ Heatmap/Wochenbalken), Termine per Kalender-Intent + „Nächster Termin“-Widget, Seitentaste via activity-alias, DB-Backup per Cron, Tests, ~~eigenes App-Icon~~ (vorläufig erledigt in v0.3.4: 声) | Later |

## Out of scope for v1

Subtasks, voice edit/delete, wishlist/recipe book, calendar events
(`fixed` is recognized but not stored), offline sync, "new" badges,
hardware-key trigger. Wochenfortschritt als Balken
und ein Kalender im GitHub-Heatmap-Stil (ungenutzte Palettenfarben aus dem UI-Theme). Weitere
Farbthemen mit eigenen Paletten.

## Decisions (spec section 5)

All open decisions from spec section 5 are resolved; see spec-v1.md section 5.

## Geparkt: Design-Overhaul (eigener Branch, nicht v0.3.2, eher eigener MINOR-Schritt)

Ziel: Die UI soll intuitiver, moderner und dynamischer werden und Spaß machen, nicht nur
morphen. Grundlage: M3 Motion (Physics, Springs, https://m3.material.io/styles/motion/overview/how-it-works),
trotzdem ADHS-tauglich (ruhig, wenig Ablenkung, Bewegung nur bei Zustandswechseln).
Bisherige Ideen: Beim Abhaken wird die ganze Zeile animiert, nicht nur die Checkbox. Echter
Container-Transform statt Ausklappen beim Hub. Kapsel als Signature-Element. Klarere
Hierarchie und Typografie, Leerzustände.

Vorbereitung (hilft beim Planen der Prompts):
- Refs als kurze Bildschirmaufnahmen/GIFs, nicht als Screenshots, in `docs/refs/inspo/motion/`,
  pro Ref eine Zeile, was daran gefällt.
- Eine Tabelle „Komponente → gewünschter Effekt → Gefühl“ (z. B. Todo-Zeile / Abhaken /
  „befriedigend, kurz“). Lücken füllen wir gemeinsam.
- Quellen: Mobbin, Dribbble/Behance („task complete animation“, „todo micro interaction“,
  „spring physics UI“, „ADHD planner app“), Google-Pixel-Apps (M3 Expressive), Things 3,
  Tiimo, Structured, Finch, Streaks, Rive/LottieFiles.
- Material3 1.5.0-alpha prüfen (MotionScheme.expressive, LoadingIndicator öffentlich).

## Zukunftsmusik: Theme-Charakter (erst wenn die UI steht)

Kleiner Anime-Assistent pro Theme (Arctic: weiße Haare, blaue Augen). Er bewegt sich animiert
durch die App, erinnert an offene Todos und könnte selbst der Aufnahme-Button sein: antippen und
mit ihm sprechen. Wäre auch ein möglicher Aufhänger fürs Marketing.

## Geparkt: Termine / Kalender (Stand 14.12.2026)

- Termine gehören in den Kalender, nicht in die Todo-Liste. Keine eigene Termin-Liste in Koe.
- Tendenz: Koe schreibt per Android-Kalenderschnittstelle (CalendarContract) direkt in den
  Kalender, wenn die Berechtigung erteilt ist. Ohne Berechtigung als Rückfall ein Kalender-Intent
  (vorausgefüllt, Nutzer speichert selbst). Kein Zugriff auf Google-/Samsung-Konten, der Sync läuft
  über die Kalender-App. Noch nicht final entschieden.
- v1 eines Termins: Titel, ganztägig oder Datum + Uhrzeit (nur Start genannt → 1 h Dauer).
  Ort, Notizen, Videokonferenz, Anhänge erst später.
- Offen: Wie unterscheidet die App sichtbar zwischen Task (bis zu einem Datum erledigen) und
  Termin (fest an Tag/Uhrzeit)? Welcher Kalender wird beschrieben (Auswahl in den
  Einstellungen)? „Nächster Termin“-Widget liest lokal (READ_CALENDAR).
- Backend: `fixed` wird bisher erkannt und unter `skipped` zurückgegeben, `/calendar/events` ist ein 501-Stub.

## Fokus-Ansicht „Heute | Morgen“ (umgesetzt in v0.4.0, 15.12.2026; Details: spec-v1.md §4)

- Neues Feld `planned_for` (Datum, nullable) am Todo. Ein Todo ist entweder heute, morgen oder
  gar nicht eingeplant. Wird etwas, das schon für heute geplant ist, für morgen gewählt, wird es
  überschrieben.
- Eigene Seite links vom ersten Ordner (neutrale Kapsel) + Chip „Heute“ vorne im Hub. Startansicht
  bleibt der erste Ordner. Die 20-Uhr-Benachrichtigung „Planen“ öffnet direkt „Morgen“.
- Umschalter oben „Heute | Morgen“. Heute: eingeplante Todos, Routinen oben eingeklappt.
  Morgen: Routinen nur blass als Hinweis (werden nicht gewählt), Vorschläge (Deadline ≤ 7 Tage,
  max. 10, Sortierung dringend+wichtig → dringend → wichtig → normal), darunter „Alle offenen“
  (nur einmalige, gruppiert nach Ordner, vorerst keine Suche). Ab 5 Einträgen einmal sanft nachfragen.
- Aufnahme in dieser Ansicht plant automatisch ein. Im Bearbeiten-Formular Schalter
  „Für heute/morgen einplanen“.
- Nicht Geschafftes fällt still zurück in den Ordner und taucht abends wieder als Vorschlag auf.
- Umgesetzt wie in spec-v1.md beschrieben (weiches Limit beim 6. Todo statt „ab 5“; Schalter im Formular als Auswahl „– | Heute | Morgen“).
- Widget „Heute | Morgen“ umgesetzt in v0.4.1 (umschaltbar wie das Listen-Widget, nur eingeplante, ohne Routinen); dabei Grundregel: Heute-Geplantes taucht in Morgen nur im Abschnitt „Schon für heute geplant“ auf.
- Reihenfolge: 1. Fokus-Ansicht, 2. Widget dafür (beides erledigt), 3. Sperrbildschirm-Aufnahme
  (Kachel, keyguard-Widget, Ergebnis-Benachrichtigung).
- Ebenfalls gesammelt: Teilen des Buttons an Ort und Stelle (nebeneinander), Ordner-Reihenfolge per
  Ziehen, Erledigt-Archiv mit Wiederherstellen.

## Geparkt: Aufnahme per Geste

Prüfen und recherchieren, ob sich die Aufnahme über eine System-Geste starten lässt (One UI,
z. B. Seitentaste/Gesten/Good Lock). Ähnlicher Versuch mit Bitwarden hat bisher nicht geklappt.
