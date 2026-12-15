# Context

Personal, ADHD-friendly voice todo app. The core bet: capturing a todo
has to be as frictionless as possible, or it won't get used.

**Source of truth for data model, API, completion logic and UI is
[spec-v1.md](spec-v1.md).** Where this file disagrees, the spec wins.

## Device

Samsung Galaxy S23+ (One UI 8.5 / Android 16 QPR2, One UI 9.0 rolling out).
Phone connects via wireless debugging. See
[research-android.md](research-android.md).

## v1 feature set

1. **Voice capture:** hold the add button to record (slide up to lock;
   the button splits into send / cancel), or hold the record widget.
   Speech → text on device → backend → Haiku → todos.
2. **Widgets:** record widget (1x1 done; 2x1/2x2 resizable planned), list widget
   (per folder, no routine view, no urgent todos), urgent widget (across folders).
   Each widget shows its info only once. Later: heatmap, next appointment (with calendar).
3. **Navigation:** "Kapsel als Tor" - the header capsule opens the hub (folder chips,
   Bearbeiten, Einstellungen); no sidebar anymore (see section below).
4. **Theme:** light/dark toggle in Einstellungen, default light, no "System"
   option, stored locally via DataStore.
5. **Check-off** in widget and app; undo by tapping the checkbox again, no snackbar.
6. **Editing** in the app only.
7. **Folders** with color; "Allgemein" is default and not deletable.

The hardware-key trigger is dropped for v1 (nice-to-have later).

## Architecture

- Backend: FastAPI + PostgreSQL in Docker on a Raspberry Pi 5. Done.
- Only the backend holds the Anthropic API key.
- STT on-device; only text goes to the backend. Audio-to-Claude was
  considered (better for names, but pricier, slower, bigger rewrite) and
  deliberately not chosen. Option: let the user edit the text before sending.
- Thin client: no local store, always fetch fresh. Exception: check-off is an
  Optimistic Update (toggle locally first, API call after, roll back + short
  error on failure) so it never shows a loading spinner or reloads the list.
- **Remote access via Tailscale:** the phone runs Tailscale as an always-on
  VPN (no in-app VPN logic needed); the app always talks to the backend
  over the Pi's MagicDNS name (`http://<pi-name>.<tailnet>.ts.net:8000/`),
  on the home network or anywhere else. Tailscale ACL restricts inbound
  traffic to port 8000 on `tag:koe-server` (the Pi).
- Auth: one static bearer token from `.env` plus network perimeter.
- "Done" is computed from `completed_at` against the current period
  (reset hour 04:00), no reset job.
- **Netzwerkfehler app-weit:** zentrale Abbildung Exception/HTTP-Status → feste UI-Texte
  (`util/NetworkErrors.kt`), nie Hostname/URL/Exception-Text in der UI, Details nur per
  `Log.e`. Hauptbildschirm zeigt bei leerem Erstladen einen Fehlerzustand mit "Erneut
  versuchen"/"Tailscale öffnen" statt die ganze Seite zu verdecken, und lädt automatisch
  neu, sobald wieder eine Verbindung (inkl. VPN) da ist (`util/NetworkAvailability.kt`,
  nur im Vordergrund, debounced). `RecordActivity` nutzt dieselbe Abbildung über das
  gemeinsame `VoiceRecordingViewModel`.

## STT correction (not language switch)

A debug screen for switching the on-device `SpeechRecognizer` between German and English
was spiked (branch `spike/stt_language_switch`, dropped, not merged): switching languages
did not fix misheard titles/names, so it brought nothing.

Decision: correct recognition errors with Haiku instead, right before the confirmation
step (`POST /voice-todos/correct`, see [spec-v1.md](spec-v1.md) §3). No glossary, no new
setting - it runs automatically every time. Context given to Haiku: current folder, all
folder names, and the texts of recently created todos (so spellings of titles/names already
in use get picked up without needing a glossary).

## Record widget and app shortcut

Recording entry point outside the app itself (branch `feature/widget_record`): a transparent
`RecordActivity` starts recording immediately on open, runs through the exact same flow as
the add button (shared `VoiceRecordingViewModel`: record → `/voice-todos/correct` → confirm →
`/voice-todos` → brief result, auto-closes after ~2s), always into "Allgemein". Reached via a
1x1 Glance home-screen widget and a dynamic app shortcut (long-press the app icon; toggle in
Einstellungen, default on, kept in sync with the actual shortcut at app start). The list widget
is a separate, not-yet-done step (see PLAN.md).

## Widget glass design (branch `feature/widget_design_fix`)

> **Überholt:** Kreis/56dp/Label und Verläufe sind wieder raus. Aktuell: `fillMaxSize`,
> einfarbige transparente Fläche ohne Verlauf/Rand, Design pro Widget-Instanz. Maßgeblich ist
> spec-v1.md §4 „Widgets“. Text unten nur als Historie.

First pass (`widget_glass_background.xml`, blue, `fillMaxSize`) looked flat and blue, turned
oval on tall grid cells, and was smaller than an app icon - fixed by rebuilding the glass look
as a shared base (`widget/WidgetGlass.kt` + `widget_glass_white.xml`/`widget_glass_black.xml`),
used by a fixed-size (56dp), centered circle instead of `fillMaxSize`, with an optional
"Aufnahme" label below. No real blur/elevation is possible in a widget, so the 3D look is
faked with layered radial gradients (light glint top-left, darker edge bottom-right) over a
translucent base + thin rim stroke - see spec-v1.md §4 "Widgets". Two variants ("Weißes
Glas"/"Schwarzes Glas", no blue), chosen in Einstellungen independent of the app theme;
`RecordActivity`'s card now uses the same chosen variant (was: light/dark by app theme). The
static widget-picker preview (`widget_record_preview.xml`) can't reflect the chosen variant or
a hidden label live - it always shows the white-glass default.

## Navigation "Kapsel als Tor" (branch `feature/ui_v0.3`)

Sidebar (Hamburger-Icon, `ModalNavigationDrawer`) ist weg. Die Header-Kapsel
(`MainScreen.kt`) ist jetzt der einzige Zugang zu allem außer der Liste selbst: ein eigener
Pointer-Event-Loop auf ihr unterscheidet Tippen/Nach-unten-Ziehen (öffnet den Hub) von langem
Halten (bearbeitet den aktuellen Ordner) - horizontales Wischen bleibt unverändert Sache des
`HorizontalPager` darunter, nicht der Kapsel selbst. Der Hub wächst aus der Kapsel
(`AnimatedVisibility` mit `expandVertically`/`shrinkVertically` + Fade statt der im Prompt als
Beispiel genannten `SharedTransitionLayout`/`sharedBounds`-API - stabile, deutlich weniger
riskante Bausteine für denselben "wächst aus der Kapsel"-Effekt, Spring-Motion inklusive,
Fade-only wenn `ValueAnimator.areAnimatorsEnabled()` false ist). Inhalt: Ordner-Chips (Tippen
wechselt + schließt, langes Drücken bearbeitet, "+" legt an, "Bearbeiten ›" zur bestehenden
Ordnerverwaltung) und "Einstellungen ›". Bearbeiten-/Anlegen-Dialog ist derselbe wie in
`FolderManagementScreen.kt` (`FolderEditDialog`, dafür nicht mehr `private`) - keine Logik
dupliziert. Debounce (`NAV_DEBOUNCE_MS`) gegen das alte Hamburger-Doppel-Navigations-Problem
(weißer Screen). Rückblick/Heatmap bewusst nicht angefasst (später, siehe PLAN.md "Out of scope").
Die Kapsel wird immer gezeigt: ohne Ordnerdaten (Fehler/offline) als neutrale "Koe"-Kapsel, der
Hub enthält dann nur Fehlerhinweis ("Erneut versuchen") und "Einstellungen ›" - so ist der
Server-Status immer erreichbar.

## Einstellungsseite neu (branch `feature/ui_v0.3`)

`ui/settings/SettingsScreen.kt` komplett neu: `LargeTopAppBar`, Gruppen Aussehen / Aufnahme / Tag &
Fristen (Server) / Widgets / Verbindung & Info, Bausteine in `SettingsComponents.kt` (alles
`ListItem` mit `trailingContent`). Server-Settings (Dringend-Schwelle, `reset_hour`, Zeitzone) und
der `/health`-Check leben in `viewmodel/SettingsViewModel.kt`; Zeitzone kommt automatisch vom Gerät
(Abgleich per `PATCH /settings` beim App-Start in `MainViewModel` und beim Öffnen der Seite).
Versteckter Bereich "Labor" (7× auf die Versionszeile, `data/settings/LabSettings.kt`) enthält
"Hintergrund weichzeichnen". `KoeTheme` blendet Theme-Wechsel weich über. Widget-Design bleibt
vorerst unter "Widgets" (wandert im nächsten Schritt in die Widget-Konfiguration).

## Palette fix + long-press drag removal (branch `feature/widget_design_fix`)

The folder color picker (`FolderManagementScreen.kt`) locked most swatches: it reused
`isUnsafeOnBackground` (meant only for text/icon contrast decisions) to gray out and disable
any shade with too little contrast against the current theme background, so most of the 5x5
grid wasn't tappable. Fixed by dropping that check from the picker entirely - all 25 shades
are selectable now; contrast still only drives text/icon color via `needsDarkText`, same as
everywhere else. Took the opportunity to redo the palette itself (shade 1 = the exact base
color in every family, see spec-v1.md §1) and drop the default-folder Königsblau (`#4169E1`)
leftover in favor of `steel`/1.

Also removed the row drag/scroll gesture that `Modifier.floatingPress` (see UI v0.3 above)
allowed during a long-press - unintended, not spec'd. The modifier now only does a brief
press-scale (0.98x) that springs back on release; tap/long-press semantics (toggle complete /
open edit) are unchanged.

## Feedback from first test run (21.10.)

- **Bug:** edit form can't change the folder (needs a dropdown). Fixed.
- After releasing the button (hold and slide-up), show the recognized text
  for confirmation ("Send" / "Cancel") before calling `/voice-todos`.
  Ideally editable, since STT misses names (e.g. anime/series titles). Fixed
  (optional "edit after recording" setting; off by default).
- Create folders by voice (extends "Folders by voice" below).
- ~~Polish later: swipe transition for header/dots, button press highlight,
  slide-up position animation and split into two circles.~~ Done (UI v0.2):
  header/dots blend proportionally to swipe progress, add button follows the
  finger up and springs into two circles at the lock threshold, press
  highlight on the button.

## Later ideas

- **Offline:** park voice input locally and send when the API is back, or
  full local storage with sync.
- **"New" marking:** highlight new todos and folders containing them.
  Open: when does a todo count as seen?
- **Folders by voice:** create folders and set color by recording, name the
  target folder when adding. Assigning to an existing folder already works.
- Subtasks, voice editing/deleting, wishlist, recipe book.


## Widget-Konfiguration und Motion (ui_v0.3)

Widget-Design pro Instanz über optionale Konfig-Activity (Widget lange drücken → Einstellungen), wiederverwendbar für Listen-/Dringend-Widget. Motion zentral in `ui/common/Motion.kt`; Expressive-APIs erst mit Material3 1.5.0-alpha öffentlich. Details: spec-v1.md §4.
