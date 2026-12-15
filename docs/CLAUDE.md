# Koe - Todo

Personal, ADHD-friendly voice todo app for Android (Kotlin + Jetpack Compose)
with a FastAPI + PostgreSQL backend on a Raspberry Pi 5.

## Read first

- [CONTEXT.md](CONTEXT.md) — shared understanding: device, features,
  architecture, feedback, later ideas.
- [PLAN.md](PLAN.md) — slices and current status.
- [spec-v1.md](spec-v1.md) — source of truth for data model, API,
  completion logic and UI. If a file disagrees with it, the spec wins.

## Versionierung

Aktuelle Version: **v0.4.1** (released, Tag `v0.4.1`; nächster Standardschritt **v0.4.2**). Einzige Quelle: `VERSION` im Repo-Root, genau "0.4.1" ohne "v".
Android liest sie in `android/app/build.gradle.kts` (`versionName`/`versionCode`, letzterer
als MAJOR*10000 + MINOR*100 + PATCH berechnet). Backend bekommt sie beim Image-Build als
`KOE_VERSION` rein (siehe `scripts/deploy.sh`/`backend/dockerfile`), `app/version.py` liest
sie zur Laufzeit (Fallback `"dev"` ohne Docker), `GET /health` liefert sie, eine Logzeile
"Koe Backend vX.Y.Z" erscheint beim Start (sichtbar in Dozzle).

Schema: Semantic Versioning (`MAJOR.MINOR.PATCH`, Tag mit `v`-Präfix, z. B. `v0.3.0`). Ein
neuer Feature-Block erhöht MINOR, Fixes/kleine Änderungen PATCH. Ohne genannte Nummer wird
PATCH erhöht.

**Regel: bei JEDEM Merge/Push auf `main`:**
1. `VERSION` erhöhen (PATCH, außer eine Nummer wurde genannt oder es ist ein neuer
   Feature-Block → MINOR).
2. `CHANGELOG.md` um einen Eintrag ergänzen.
3. Release-Commit `release: vX.Y.Z – <kurz>` erstellen.
4. Annotierten Tag `vX.Y.Z` setzen und mit `git push --follow-tags` pushen.

**Deploy auf dem Pi:** `git pull` (auf `main`), dann `./scripts/deploy.sh` (liest `VERSION`
im Repo-Root, baut und startet das Backend über `backend/docker-compose.yml` mit dem
passenden Image-Tag `koe-backend:vX.Y.Z`). Version prüfen: `curl .../health` (Feld
`version`) oder die Startup-Logzeile in Dozzle.

`CLAUDE.md`/`CONTEXT.md`/`PLAN.md` sind per `.gitignore` (`*.md` außer `README.md`/
`CHANGELOG.md`) nicht im Repo - rein lokale Arbeitsdokumente. Die Versionierungsregel steht
deshalb zusätzlich kurz in `README.md`, damit sie versioniert mit im Repo liegt.

## Aktueller Stand (15.12.2026)

- v0.4.1: Fokus-Widget „Heute | Morgen“ + Morgen-Ansicht angepasst (Status 19).
- v0.4.0: Fokus-Ansicht Heute/Morgen (Status 18).
- v0.3.6: Wellen-Rand am Aufnahme-Button (Status 17). v0.3.5: Aufnahme-Polish (Status 16). v0.3.4: vorläufiges App-Icon 声 (Status 15). v0.3.3: lokale Benachrichtigungen (Status 14).

- v0.3.0 ist auf `main` gemergt und getaggt; alle Branches darüber sind erledigt. Die
  Status-Einträge unten sind Historie (ältere Angaben wie "nicht gemergt" sind überholt).
- Offen: Deploy/Migration auf dem Pi prüfen; Überfällig-Label noch Rot statt Warnfarbe;
  Entscheidung, ob die Docs ins (private) Repo kommen.
- Nächstes: Aufnahme-Widget 2x1/2x2, dann Dringend-Widget, dann Listen-Widget (siehe PLAN.md).

## Status (15.12.2026, 19)

- v0.4.1 (branch `feature/focus_widget`): **Teil A** Backend `routers/todos.py`: `/todos/suggestions` und `/todos/open` schließen `planned_for` = heute aus; Vorschläge beginnen mit den übernommenen (`planned_for` < heute, offen, auch ohne Deadline), neues `TodoRead.carried_over` (`serializers.to_read`), zusammen max. 10. App: `Todo.carriedOver`, Morgen-Ansicht (`FocusPage.kt`) mit neuem einklappbaren Abschnitt „Schon für heute geplant (N)“ unter „Alle offenen“ (aus `state.today`, nur offene), `FocusViewModel.applyPlan` hält Vorschläge/„Alle offenen“ dazu konsistent. **Teil B** `widget/FocusWidget.kt` (+ `FocusData.kt`, `FocusWidgetReceiver.kt` mit `FocusRollover`/`FocusRolloverWorker`, `config/FocusWidgetConfigActivity.kt`, `focus_widget_info.xml`, `widget_focus_preview.xml`, Manifest, Eintrag „Heute“ im Widget-Sheet); wiederverwendet: `WidgetGlass`, `WidgetConfigScaffold`, `GlassStylePicker`, `WidgetRefresh.all` (jetzt auch Fokus), `completeFromWidget`, `CheckCircle`, `FolderLabel`, `loadedState`/`touch`/`reload`. `WidgetSettings.resetHour` merkt `reset_hour` (logischer Tag im Widget, Tageswechsel-Update). Doppelten `ListWidgetConfigActivity`-Eintrag im Manifest entfernt. Nur `assembleDebug` + Backend-Import (conda `uni`), nicht installiert/visuell geprüft, keine Tests. **Pi-Deploy nötig.**

## Status (15.12.2026, 18)

- Fokus-Ansicht (v0.4.0, branch `feature/focus_today`): Backend `Todo.planned_for` (+ `ALTER TABLE ... ADD COLUMN IF NOT EXISTS` im Lifespan), `TodoRead.planned_for`/`planned_day` (berechnet in `serializers.to_read`, vergangene Pläne = nicht geplant), `POST /todos/{id}/plan`, `GET /todos/planned|suggestions|open` (`routers/todos.py`), `plan` an `/voice-todos`. App: `PlanDay` (Enums.kt), `Todo.plannedDay`, `viewmodel/FocusViewModel.kt` (Optimistic Updates, Deep-Link `focusRequest`, weiches Limit), `ui/focus/FocusPage.kt` (Heute/Morgen/Sheet), Pager in `MainScreen.kt` hat Seite 0 = Fokus (`FolderHeader` blendet neutrale Kapsel, Stern im Punkte-Indikator, `FocusChip` im Hub, `focusPageActive` steuert den Hinzufügen-Button), `MainActivity.EXTRA_FOCUS`, `RecordActivity.EXTRA_PLAN`, `EditTodoScreen` mit „Einplanen“-Auswahl, Benachrichtigungen „Planen“/„Morgen steht an“ nutzen die Fokus-Seite. Nur `assembleDebug` + Backend-Import (conda `uni`), nicht visuell/auf dem Gerät geprüft, keine Tests. **Pi-Deploy nötig** (neue Spalte, neue Endpunkte). Offen: Widget „Heute | Morgen“, Sperrbildschirm-Aufnahme (PLAN.md).

## Status (14.12.2026, 17)

- Wellen-Button (v0.3.6, branch `feature/wavy_button`): `ui/common/WavyShape.kt` (`wavyPath`, `WavyShape`; Basis Rundrechteck per Strahl-Schnitt, 144 Stützpunkte, bewusst ohne `graphics-shapes`: keine neue Abhängigkeit, Morph interpoliert Polygone statt stufenlos per Amplitude). In `VoiceAddButton.kt`: `waveGate`/`waveLevel`/`wavePhase`, Füllung per `drawBehind`, Schatten per `graphicsLayer` mit frischer `WavyShape` (ein fester Shape würde den Outline-Cache nicht neu berechnen). Specs `waveInSpec`/`waveOutSpec`/`wavesEnabled` in `Motion.kt`. Nur `assembleDebug`, nicht visuell/auf dem Gerät geprüft; Tempo/Amplitude (`WAVE_ROTATION_SECONDS`, min/max 1,5/4,5 dp) ggf. nachjustieren.

## Status (14.12.2026, 16)

- Aufnahme-Polish (v0.3.5, branch `feature/voice_polish`): (1) `RecordActivity.GlassCard` gibt Inhalt ein eigenes `ColorScheme` + `LocalContentColor` je Glas-Variante (Schwarz: weiß/`theme.dark.accent`). (2) `VoiceRecordingViewModel.startRecording(continuous)`: im Button-Modus Neustart des Recognizers bei Stille, Text wird in `accumulated` angehängt (`SpeechRecognizerController.onError` liefert jetzt den Code mit). `VoiceAddButton`: Richtungswahl hoch/links, Mülleimer-Ziel mit Haptik, Einsaugen; `bubblySpec`/`suckSpec` in `Motion.kt`; `dragOffsetY` hochgezogen, Blase wandert mit. (3) Ordnerwechsel-Flackern: Ursache war `isLoading = true` bei jedem `selectFolder` (Pager zeigte Spinner und alte Liste); jetzt `loadedFolderId`/`folderCache`/`showFolderSpinner` (300 ms Verzögerung) in `MainUiState`. Nur `assembleDebug`, nicht visuell/auf dem Gerät geprüft.

## Status (14.12.2026, 15)

- App-Icon (v0.3.4, branch `feature/app_icon`): 声 in Weiß (Noto Sans JP Medium, OFL, Pfad per fontTools extrahiert, 46dp hoch in der 66dp-Sicherheitszone) auf `ic_launcher_background.webp` (vorgerenderte Mitte-Zuschneidung von `theme_arctic_mountains`, 45 % schwarz; vorgerendert statt layer-list, weil Bitmap-Layer nicht zuverlässig mittig zuschneiden und das Foto sonst zur Laufzeit voll dekodiert würde). `ic_launcher_foreground.xml` auch als Monochrome. Legacy-`mipmap-*dpi`-WebPs aus denselben Ebenen neu erzeugt (minSdk 34 nutzt sie nie). `ic_stat_koe.xml` als Benachrichtigungs-Icon in `NotificationBuilder`. Nur `assembleDebug`, nicht visuell geprüft; bei altem Icon im Launcher: App neu installieren.

## Status (14.12.2026, 14)

- Benachrichtigungen (v0.3.3, branch `feature/notifications`): `notifications/` (Scheduler per WorkManager, Worker, Runner, Builder, Phrases, `NotificationActionReceiver`), `data/settings/NotificationSettings.kt` (SharedPreferences, lokal), Einstellungsgruppe `NotificationSettingsSection.kt`, Labor-Button "jetzt testen", `RecordActivity.EXTRA_FOLDER_ID`. Backend: `GET /todos/urgent?within_days=` (Deploy auf dem Pi nötig). Zusätzlich v0.3.2: Listen-/Dringend-Widget-Fixes (Zustand im Glance-State, Laden in der Komposition, Abhaken im Dringend-Widget, 3-Zeilen-Layout). Nur `assembleDebug` + Backend-Import geprüft.

## Status (14.12.2026, 13)

- Listen-Widget (v0.3.1, released): `widget/ListWidget.kt`, `ListData.kt`, `ListWidgetActions.kt`
  (`SwitchFolderAction`, `TogglePageAction`, `CompleteTodoAction`), `ListWidgetReceiver`,
  `config/ListWidgetConfigActivity`, `list_widget_info.xml`, `widget_list_preview.xml`,
  Chevron-/Kreis-Vektoren. Ordner + Seite pro `appWidgetId` in `WidgetSettings`. Gemeinsames
  aus `UrgentWidget.kt` in `widget/WidgetCommon.kt` gezogen (Palette, `FolderLabel`, `openApp`,
  `CenteredLine`); `WidgetRefresh.urgent` heißt jetzt `WidgetRefresh.all` (Dringend + Liste).
  Nur `assembleDebug` geprüft, nicht installiert/visuell geprüft. Release v0.3.1.

## Status (14.12.2026, 12)

- Arbeitsversion **v0.3.1** (branch `feature/widgets_v0.3.1`, von `main`; `VERSION` bleibt bis zum
  Merge 0.3.0, Bump gehört laut Regel zum Release-Commit). Aufnahme-Widget skalierbar
  (`record_widget_info.xml` resizeMode, `SizeMode.Exact`, Icon 40 % der kürzeren Seite, 40-64 dp).
  Neues Dringend-Widget: `widget/UrgentWidget.kt` (+`UrgentData.kt`, `UrgentWidgetReceiver`,
  `config/UrgentWidgetConfigActivity`, `urgent_widget_info.xml`, `widget_urgent_preview.xml`),
  Glas-Stil + Ordner pro `appWidgetId` in `WidgetSettings`; `GlassStylePicker` geteilt mit der
  Aufnahme-Konfiguration. Update-Trigger: `widget/WidgetRefresh.kt` (aus `MainViewModel.
  onTodosChanged` nach Abhaken/`refresh()` und aus `VoiceRecordingViewModel` bei Ergebnis) +
  `updatePeriodMillis` 30 min (statt WorkManager: einfacher, keine Abhängigkeit). Tippen öffnet
  die App im Ordner (`MainActivity.EXTRA_FOLDER_ID`, `launchMode=singleTop`, `onNewIntent`).
  `getUrgentTodos(folderId)` jetzt nullable (Backend kannte `folder_id` schon optional). Nur
  `assembleDebug` geprüft, nicht installiert/visuell geprüft.

## Status (14.12.2026, 11)

- Widget-Konfiguration + Motion (branch `feature/ui_v0.3`, zwei Commits, nur gebaut, nicht
  installiert/visuell geprüft). Teil A: `widget/config/` (`WidgetConfigScaffold`,
  `RecordWidgetConfigActivity`), Manifest/`record_widget_info.xml` (`configure`,
  `reconfigurable|configuration_optional`); Design pro `appWidgetId` in `WidgetSettings`
  (Migration vom globalen Wert beim ersten Laden, Aufräumen in `RecordWidgetReceiver.onDeleted`),
  `RecordActivity` bekommt das Design per Intent-Extra; globaler Eintrag aus den Einstellungen
  entfernt. Teil B: `ui/common/Motion.kt` (zentral, "Animationen entfernen" → Fades),
  `KoeLoadingIndicator`, FAB-Morph in `VoiceAddButton`, `TodoCheckbox`-Morph + Haptik +
  `listPlacementSpec` in `MainScreen`. Material3 ist 1.4.0: `MaterialExpressiveTheme`/
  `MotionScheme.expressive()`/`LoadingIndicator` sind dort `internal` (ab 1.5.0-alpha öffentlich),
  daher eigene Werte/Platzhalter-Indikator, kein Upgrade. Hub-Transform bleibt
  `AnimatedVisibility` (kein `sharedBounds`, siehe spec §4 "Hub").

## Status (14.12.2026, 10)

- Dark-Theme Arctic Mountains: Hintergrund `#12161C`, Flächen/Zeilen `#1A2029` (`ArcticMountainsTheme.kt`).
  Bug "Todo ohne Datum per Sprache unsichtbar": Ursache war `GET /todos` (`routers/todos.py`) mit
  `~is_urgent(...)` - seit "Dringend ohne important" ist die Bedingung für Todos ohne Deadline NULL
  statt FALSE, `NOT NULL` filterte sie aus (betraf jedes offene einmalige Todo ohne Datum, auch
  manuell angelegte). Fix: `.is_not(True)`. Zusätzlich fällt ein Sprach-Todo ohne erkennbaren Ordner
  jetzt auf den aktuellen Ordner (sonst den System-Ordner per `is_system`) statt auf den Namen
  "Allgemein" (`routers/voice.py`). Erfolgsmeldung nennt den Ordner (`VoiceResult.createdSummary`).
  Backend geändert -> Deploy auf dem Pi nötig.

## Status (14.12.2026, 9)

- Einstellungsseite neu (branch `feature/ui_v0.3`, noch nicht gemergt). `SettingsScreen.kt` +
  neue `SettingsComponents.kt` (`SettingsSection`/`SwitchRow`/`ValueRow`/`StepperRow`/
  `SegmentedRow`, `ListItem`-basiert) + `viewmodel/SettingsViewModel.kt` (Dringend-Schwelle mit
  Debounce und Rollback, `reset_hour` per Stundenauswahl, `/health`-Status). Zeitzone automatisch
  vom Gerät (Abgleich beim App-Start in `MainViewModel.loadUrgentDays` und beim Öffnen der Seite).
  `SettingsUpdateRequest` hat jetzt alle drei Felder nullable (Teil-Update), `KoeApi.getHealth`
  neu. "Widget hinzufügen" per `requestPinAppWidget`. Labor (7× Version tippen,
  `LabSettings`) enthält "Hintergrund weichzeichnen". `KoeTheme` animiert Farbwechsel.
  Fix aus Prompt 2: Kapsel immer sichtbar (`NeutralCapsule`, gemeinsamer `CapsuleContainer` mit
  `FolderHeader`), Hub ohne Ordner zeigt nur Fehlerhinweis + Einstellungen; Debug-Hinweis vom Hub
  ins Labor verschoben. Stundenauswahl ist ein 24er-Raster statt Material-`TimePicker` (der
  bietet immer Minuten an). `assembleDebug` geprüft, nicht installiert/visuell geprüft.

## Status (14.12.2026, 8)

- Navigation "Kapsel als Tor" (branch `feature/ui_v0.3`, zusammen mit der Versionierung aus
  dem vorigen Schritt, noch nicht gemergt/getaggt). `MainScreen.kt` komplett umgebaut: Sidebar
  (`ModalNavigationDrawer`, Hamburger-Icon) entfernt, die Kapsel (Header) ist jetzt der einzige
  Zugang zu allem außer der Liste. Eigener Pointer-Event-Loop auf der Kapsel (kein
  `awaitFirstDown`+`waitForUpOrCancellation`, sondern ein manueller `awaitPointerEvent`-Loop,
  der Pull-Distanz, Touch-Slop und Long-Press-Timeout gleichzeitig verfolgt) unterscheidet
  Tippen/Pull-nach-unten (öffnet den Hub) von langem Halten (bearbeitet den aktuellen Ordner,
  per wiederverwendetem `FolderEditDialog` aus `FolderManagementScreen.kt` - dafür nicht mehr
  `private`). Horizontales Wischen bleibt wie bisher Sache des `HorizontalPager` unter der
  Kapsel. Hub wächst aus der Kapsel über `AnimatedVisibility` mit `expandVertically`/
  `shrinkVertically` (Spring, von oben) + Fade - bewusst nicht die im Prompt als Beispiel
  genannte `SharedTransitionLayout`/`sharedBounds`-API (experimentell, deutlich fragiler ohne
  visuelle Prüfung), aber derselbe "wächst aus der Kapsel"-Effekt inklusive Spring-Motion und
  Fade-only-Fallback bei `ValueAnimator.areAnimatorsEnabled() == false`. Hub-Inhalt: Ordner als
  Chips (`FlowRow`, `combinedClickable` für Tap/Long-Press), "+"-Chip legt an, "Bearbeiten ›"
  navigiert zur bestehenden Ordnerverwaltung, darunter "Einstellungen ›"; nur in Debug-Builds
  (`BuildConfig.DEBUG`) ein dezenter Hinweis ganz unten. Schließen: Scrim-Tap (deckt auch die
  Kapsel selbst ab), `BackHandler` (Predictive Back inklusive), oder erneutes Tippen auf einen
  Hub-Eintrag. Debounce (`NAV_DEBOUNCE_MS = 400`) um Navigation/Ordnerwechsel gegen
  Mehrfach-Tippen ab - dasselbe Muster wie `isDrawerBusy` vorher, gegen denselben
  "weißer Screen durch doppelte Navigation"-Bug von damals. `./gradlew assembleDebug` geprüft.
  Einstellungsseite selbst unverändert (kommt im nächsten Schritt), kein Rückblick/keine
  Heatmap (bewusst später). Dokus aktualisiert: spec-v1.md §4 ("Kapsel"/"Hub" statt "Header"/
  "Sidebar"), CONTEXT.md, PLAN.md.

## Status (14.12.2026, 7)

- Versionierung eingeführt (branch `feature/ui_v0.3`, noch nicht nach `main` gemergt, kein
  Tag gesetzt - passiert am Ende dieses Branches als Release v0.3.0). `VERSION` (Repo-Root)
  ist die einzige Quelle; `android/app/build.gradle.kts` liest sie für `versionName`/
  `versionCode`. Backend: `app/version.py` liest `KOE_VERSION` (Fallback `"dev"`),
  `GET /health` liefert `version`, Startup-Logzeile. `scripts/deploy.sh` (neu) liest
  `VERSION` und reicht sie als `KOE_VERSION`/`KOE_IMAGE_TAG` an `docker-compose.yml` weiter
  (Docker-Build-Kontext ist `backend/`, `VERSION` liegt eine Ebene darüber). `CHANGELOG.md`
  neu im Repo-Root mit einem v0.3.0-Eintrag (Themes, Palette, Widget-Design, STT-Korrektur,
  Netzwerkfehler, Listen-Polish, Long-Press-Fix). Siehe Abschnitt "Versionierung" oben für
  die laufende Regel. Noch keine UI-Änderung (z. B. "Version"-Zeile in den Einstellungen) -
  kommt im nächsten Schritt.

## Status (14.12.2026, 6)

- Farbpalette + Long-Press-Drag-Fix (branch `feature/widget_design_fix`). Ursache der
  gesperrten Felder in der Ordner-Farbauswahl: `FolderManagementScreen.kt` nutzte
  `isUnsafeOnBackground` (eigentlich nur für Text-/Icon-Kontrast gedacht) auch, um Farbfelder
  mit zu wenig Kontrast zum aktuellen Theme-Hintergrund auszugrauen und zu sperren -
  entfernt, alle 25 Felder sind jetzt antippbar; Kontrast bestimmt weiterhin nur per
  `needsDarkText` Text-/Icon-Farbe, nie die Auswahl. `MIN_GRAPHIC_CONTRAST`/
  `isUnsafeOnBackground` aus `util/ColorContrast.kt` entfernt (ungenutzt nach dem Fix).
  Palette neu aufgebaut (`ui/theme/ColorFamily.kt` + `backend/app/color_palette.py`, 1:1
  gespiegelt): Stufe 1 ist jetzt immer exakt die Grundfarbe; die vier dunkleren Familien
  werden von 1 nach 5 gleichmäßig heller/blasser, `ice` umgekehrt kräftiger/satter (vorher:
  Stufe 3 = Grundfarbe, 1 dunkelste, 5 hellste - siehe spec-v1.md §1). `ArcticMountainsTheme.kt`
  nutzte dieselben `ColorFamily.X.hex(n)`-Aufrufe auch für Theme-Rollen (Header-Text,
  Akzentfarbe etc.) - auf feste Hex-Werte umgestellt, damit sich die Theme-Optik nicht
  mitverschiebt, wenn sich die Ordner-Palette ändert. Königsblau (`#4169E1`) als
  Default-Ordnerfarbe entfernt, neuer Default (neue Ordner + „Allgemein"): `steel`/1
  (`DEFAULT_COLOR_SHADE` 3 → 1 in `color_palette.py`, wirkt über die bestehenden Default-
  Konstanten in `models.py`/`schemas.py`/`main.py`/`routers/voice.py`).
  `migrate_folder_colors.py` erkennt jetzt selbst, ob die alte `color`-Spalte noch existiert
  (Trockenlauf per Default): falls ja, wie geplant von Hex auf die neue Palette abbilden und
  die Spalte löschen; falls nicht (ein früherer `--apply`-Lauf liegt schon zurück), bestehende
  `color_family`/`color_shade`-Werte gegen die neue Palette prüfen und ungültige korrigieren.
  „Allgemein" bekommt in beiden Fällen immer den aktuellen Default.
  Zweite Änderung, unabhängig: der Long-Press-Drag auf Todo-Zeilen (`ui/common/
  FloatingPress.kt`) ließ sich nicht wie gewollt begrenzen - komplett entfernt (Drag-Tracking,
  Rubber-Band, Release-Spring, Idle-Float). Übrig bleibt nur ein dezenter Press-Effekt
  (Skalieren auf 0.98, federt beim Loslassen zurück); Tippen (abhaken) und Halten
  (Bearbeiten-Formular) sind unverändert.

## Status (14.12.2026, 5)

- `feature/ui_themes` ist nach `feature/widget_design_fix` gemergt (sauberer Merge, keine
  Konflikte), beide Branches gebaut und geprüft (`assembleDebug`, Backend-Imports via
  conda-Env `uni`). UI-Themes Phasen 1-6 damit abgeschlossen. Noch offen: die
  Ordnerfarben-Migration auf dem Pi (siehe PLAN.md, `backend/app/migrate_folder_colors.py`) -
  bewusst zurückgestellt bis zum nächsten echten Deploy.

## Status (14.12.2026, 4)

- UI-Themes Phase 5+6 (branch `feature/ui_themes`, zusammen umgesetzt): Theme-Auswahl in den
  Einstellungen + Widgets ans Theme angepasst.
  `data/settings/ThemeSettings.kt`: zusätzlich zu hell/dunkel jetzt auch der Theme-Name
  (DataStore-Schlüssel `theme_name`, Standard/Fallback "Arctic Mountains" via `KoeThemes`),
  `selectedThemeBlocking`/`selectedTheme` (suspend-Variante für Glance-Widgets).
  `ui/theme/ThemeDefinition.kt`: `KoeThemeDefinition` hat jetzt optional `imageRes`/
  `nativeLabel` fürs Theme-Button-Foto bzw. den japanischen Namen; `ArcticMountainsTheme.kt`
  setzt `R.drawable.theme_arctic_mountains` (umbenannt von `theme_artic_mountains.webp`,
  Tippfehler) + "北極の山々". `SettingsScreen.kt`: neuer `ThemeButton` je Eintrag in
  `KoeThemes` (Foto mit Scrim, Themename, nativeLabel, Rand+Häkchen bei Auswahl), sofort
  angewendet über `MainActivity.kt` (State hoch, `KoeTheme(theme = selectedTheme, ...)`).
  `RecordActivity.kt` liest beim Start ebenfalls das gewählte Theme; Senden-Button und
  Pegelanzeige nutzen jetzt `MaterialTheme.colorScheme.primary` statt der alten
  `DEFAULT_FOLDER_COLOR`-Konstante. `GlassCard` hat keinen Rand mehr, sondern `floatingShadow`
  (wie der Rest der App seit Phase 4).
  Widgets: `widget/WidgetGlass.kt`s Icon-Farbe kommt jetzt aus dem aktiven Theme
  (`theme.light.accent`/`theme.dark.accent` je Glas-Variante) statt fest codiertem Türkis/
  Königsblau; `RecordWidget.kt` liest dafür `ThemeSettings.selectedTheme`.
  `widget_glass_white.xml`/`widget_glass_black.xml` haben keinen Rand (Stroke) mehr.
  `ic_mic_dark.xml` (statische Widget-Vorschau) auf die Akzentfarbe des Standard-Themes
  (`#5483B3`) umgefärbt - bleibt aber weiterhin statisch, kann andere Themes/Varianten nicht
  live zeigen (bestehende Einschränkung).
  README: Platzhalter-Quellenangabe fürs Theme-Foto ergänzt (Unsplash, Link fehlt noch).
  Noch offen: Merge nach `feature/widget_design_fix`.

## Status (14.12.2026, 3)

- UI-Themes Phase 4 (branch `feature/ui_themes`): schwebender Look. Neues
  `ui/common/FloatingShadow.kt` (`Modifier.floatingShadow`) - getönter `Modifier.shadow`
  (ambientColor/spotColor), im Dark Mode hell/sehr dezent statt dunkel; kein API-28-Fallback
  nötig, da `minSdk` bereits 34 ist (Tönung somit immer verfügbar). Dafür ein neues
  `LocalKoeDarkTheme` (`ui/theme/Theme.kt`, von `KoeTheme` bereitgestellt), damit Stellen
  außerhalb von `MaterialTheme.colorScheme` wissen, ob Dark Mode aktiv ist.
  `MainScreen.kt`: Der Ordner-Header ist jetzt kapselartig (abgerundeter Unterrand,
  `bottomStart`/`bottomEnd` 28dp) mit weichem Schatten, statt in eine eigens rundeckige Liste
  überzugehen - die Liste selbst hat keine eigene Rundung/Fläche mehr, liegt direkt auf dem
  Theme-Hintergrund. Jede Todo-Zeile (`TodoRow`) hat jetzt ebenfalls einen dezenten Schatten
  (Rand gab es dort vorher schon keinen). `VoiceAddButton.kt`: der runde Haupt-Button (Senden/
  Hinzufügen) schwebt jetzt ebenfalls mit Schatten. RecordActivity/Widgets bewusst nicht
  angefasst - das ist Phase 6.

## Status (14.12.2026, 2)

- UI-Themes Phase 3 (branch `feature/ui_themes`): Ordner-Datenmodell von Hex-Farbe auf
  Palettenverweis umgestellt (`color_family` + `color_shade`, siehe `ui/theme/ColorFamily.kt`
  bzw. `backend/app/color_palette.py`, 1:1 gespiegelt). Backend: `models.Folder`,
  `schemas.FolderCreate/Update/Read`, `routers/folders.py`, `routers/voice.py` (neue Ordner per
  Sprache: Default `steel`/3 statt `#4169E1`), `main.py` (Seed „Allgemein“ + Lifespan legt die
  neuen Spalten per `ALTER TABLE ... ADD COLUMN IF NOT EXISTS` mit Default an, wie beim
  bestehenden `urgent_days`-Muster). Neues `migrate_folder_colors.py`: einmaliges Skript
  (Trockenlauf per Default, zeigt die Zuordnung je Ordner; `--apply` schreibt und löscht die
  alte `color`-Spalte) - noch nicht auf dem Pi ausgeführt, siehe PLAN.md.
  App: `domain/model/Folder.kt` hat jetzt `colorFamily`/`colorShade` + eine `colorHex`-Property,
  die über `ColorFamily` auflöst; `FolderDto`/`FolderMapper`/`FolderRepository` entsprechend
  angepasst. `ui/common/ColorPalette.kt` (alte Regenbogen-Liste) entfernt.
  `FolderManagementScreen.kt`: Farbauswahl ist jetzt ein 5x5-Raster (Familien × Stufen) statt
  zehn fester Farben; Kombinationen mit zu wenig Kontrast zum aktuellen Theme-Hintergrund
  (`isUnsafeOnBackground`, Phase 2) sind ausgegraut und nicht anwählbar.
  `MainScreen.kt`/`RecordActivity.kt` nutzen `folder.colorHex` statt `folder.color`.
  Backend lokal nicht lauffähig getestet (kein Python in dieser Umgebung) - nur Kotlin-Build
  (`assembleDebug`) geprüft.

## Status (14.12.2026)

- UI-Themes Phase 2 (branch `feature/ui_themes`, von `feature/widget_design_fix`): wechselbares
  Farbthema-System (`ui/theme/`). `ColorFamily.kt` definiert die 5 Arctic-Mountains-Grundfarben
  mit je 5 Abstufungen (HSL-Helligkeit, Stufe 3 = Grundfarbe). `ThemeDefinition.kt`
  (`ThemeRoles`, `KoeThemeDefinition`) + `ArcticMountainsTheme.kt` (erstes Theme, Dark-Hintergrund
  `#021024`, Light `#F4F8FC`, Warnfarbe `#F0A04B`/`#B85C1E`). `Theme.kt`/`KoeTheme` baut das
  Material3 `ColorScheme` daraus statt der alten Purple-Platzhalterfarben (`Color.kt` entfernt).
  `util/ColorContrast.kt` bekam `isUnsafeOnBackground`/`MIN_GRAPHIC_CONTRAST` zum Erkennen zu
  kontrastarmer Kombinationen (z. B. `abyss` auf Dark, `ice` auf Light). Noch nicht angefasst:
  Ordner-Datenmodell/-Auswahl (noch Hex, `ui/common/ColorPalette.kt`), Theme-Auswahl in den
  Einstellungen, schwebender Look, Widgets - siehe PLAN.md.

## Status (13.12.2026)

- Widget glass design fix (branch `feature/widget_design_fix`, on top of `main`): the record
  widget was bluish/flat, turned oval on tall grid cells (was `fillMaxSize`), and its mic icon
  was tiny relative to an app icon next to it. Rebuilt as a shared Glance base
  (`widget/WidgetGlass.kt`) reused later by the list/urgent widgets: a fixed-size (56dp),
  centered circle (app-icon size) with an optional "Aufnahme" label below, in one of two glass
  variants ("Weißes Glas"/"Schwarzes Glas", no blue) chosen in Einstellungen, independent of
  the app theme. No real blur/elevation in a widget, so the look is faked with layered radial
  gradients (`widget_glass_white.xml`/`widget_glass_black.xml`: glint top-left, darker edge
  bottom-right) over a translucent base + thin rim. `RecordActivity`'s card now uses the same
  chosen variant (`WidgetSettings`) instead of picking light/dark by app theme; the window-blur
  behind it got a "Hintergrund weichzeichnen" test toggle (default on). The static
  widget-picker preview can't reflect the chosen variant or hidden label live - always shows
  the white-glass default.

## Status (09.12.2026)

- List UX (branch `feat/list_ux`, on top of `fix/network_errors`): removed the
  auto-reload that flickered the list (was `onCapabilitiesChanged`, which fires
  repeatedly with an active VPN - see fix below). Reload after a connectivity
  drop now only happens once, and only while the list is in its error state.
  The todo list is always a `LazyColumn` (also when empty/short), with a
  viewport-sized filler item under ten rows so the Android 12+ stretch
  overscroll has something to stretch. Pull-to-refresh (`PullToRefreshBox`)
  is the only manual reload besides "Erneut versuchen"; a refresh keeps the
  old list visible (`isRefreshing` instead of `isLoading`) instead of
  blanking it. `Todo`/`Folder`/`TodoSections`/`MainUiState` are `@Immutable`
  so unchanged data doesn't recompose/animate. Todo rows got a reusable
  `Modifier.floatingPress` (`ui/common/FloatingPress.kt`): tap raises the row
  briefly then toggles it; long-press raises and floats it, dragging follows
  the finger with a rubber-band spring-back, and only a long-press release
  *without* drag opens the edit form.
- fix/network_errors: `onCapabilitiesChanged` on the network callback fired
  repeatedly whenever a VPN was active, re-triggering the (debounced but
  still repeating) reload - removed; only `onAvailable` reloads now.

## Status (07.12.2026, 2)

- Record widget + app shortcut (branch `feature/widget_record`): recording logic from
  `VoiceAddButton` was extracted into a shared `VoiceRecordingViewModel` (record → correct →
  confirm → send, same state machine) so a new `RecordActivity` (transparent, own task, not
  in recents) can reuse it unchanged. Reached via a 1x1 Jetpack Glance widget
  (`widget/RecordWidget.kt` + receiver) and a dynamic app shortcut (long-press app icon,
  `util/RecordShortcut.kt`, toggle in Einstellungen default on, synced at app start). Always
  records into "Allgemein". "Glass" look: floating translucent card, window dim + blur
  (Android 12+) behind it. Auto-closes ~2s after a result. List widget is a separate, still
  open step.

## Status (07.12.2026)

- STT correction (branch `feature/stt_correction`): a debug screen for switching the
  on-device recognizer between German/English was spiked and dropped (branch
  `spike/stt_language_switch`, not merged) - switching languages didn't fix misheard
  titles/names. Instead, Haiku now corrects the transcript right before the confirmation
  step (`POST /voice-todos/correct`; context: current folder, folder names, recent todo
  texts). No glossary, no new setting, runs always. On `changed: true` the confirmation
  card shows the original text with a button to restore it. Removed the dead
  "automatisch korrigieren" settings toggle (was a non-functional placeholder for exactly
  this).

## Status (06.12.2026)

- Backend (folders, todos, voice-todos, settings) is done and merged to `main`.
  `/calendar` is deliberately skipped (stub).
- Android app (Kotlin + Compose) exists and had its first test run on the
  phone (wireless debugging). Feedback from that run is addressed (folder
  dropdown in edit form, settings screen with voice toggles).
- UI v0.2 (branch `feature/ui_v0.2`): header has a colored background
  (animated), hamburger icon opens a sidebar (Einstellungen, Ordner
  verwalten); the old settings gear icon in folder management is gone.
  The todo list sits below as a sheet with rounded top corners. Fixed a
  race between rapid drawer taps and navigation that could blank the
  screen (launchSingleTop, drawer-busy guard, pop guards).
- UI v0.2: light/dark theme (toggle in Einstellungen, default light, no
  "System" option, DataStore-backed). Non-important rows use
  `colorScheme.surfaceVariant` (off-white light / distinct dark gray);
  the overdue label uses the folder color's complement (hue +180°),
  adjusting lightness for ≥4.5:1 contrast with a black/white fallback.
- UI v0.2: animations. Add button follows the finger up while held (clamped
  to the lock threshold), press highlight, springs into two circles
  (send/cancel) at the lock point and back into one after tapping either;
  gesture decision logic itself is unchanged. Header color and folder dots
  now blend continuously with pager swipe progress instead of snapping on
  page settle.
- Hardware-key trigger (old Slice 0) is dropped for v1: recording works via
  the in-app add button and a long-press home widget.
- Remote access (branch `feature/tailscale`): the app always talks to the
  backend over Tailscale's MagicDNS name (always-on VPN on the phone, no
  in-app VPN logic). `network_security_config.xml` allows cleartext HTTP
  only for `ts.net`; the LAN-IP / emulator addresses are a commented-out
  fallback in `local.properties.example`. Voice-send errors hint "Ist
  Tailscale aktiv?" on network failures.
- UI v0.3 (branch `feature/ui_v0.3`): list polish. Check-off has no snackbar/undo
  anymore - undo is re-tapping the checkbox (`/uncomplete`); done todos stay
  visible (once: struck through until day change as before; recurring: struck
  through at the end of their subsection, resolving spec section 5 #3).
  Check-off is now an Optimistic Update (local list change first, API call
  after, rollback + short Snackbar error on failure) instead of a full reload,
  with `Modifier.animateItem()` (stable key = `todo.id`) animating position
  changes. Important todos outside the Dringend area lost their full-color
  row background; they now use the normal row background plus a narrow
  vertical bar in folder color next to the checkbox (Dringend rows are
  unchanged, still fully colored). Sorting (`GET /todos`, incl.
  `view=routine`) is now important-first, then the existing due-date rule,
  with done todos moved to the end; the app no longer sorts itself.
- Spec decisions (branch `feature/spec_decisions`): server settings now has a real
  `GET`/`PATCH /settings` (adds `urgent_days`, default 2, 0-14). The Dringend area is now
  all one-time todos with a deadline within `urgent_days` - `important` no longer gates it,
  only its sort order within Dringend (due date, then important). Settings screen gained a
  stepper for `urgent_days`. Deleting a folder with open todos (incl. hidden done ones) now
  asks "X offene Todos" with move-to-Allgemein (default) or delete, via
  `DELETE /folders/{id}?todos=move|delete`; deleting an empty folder keeps a plain confirm
  dialog (previously missing). Spec section 5 is resolved; see spec-v1.md section 5.

## Working agreement

- **Ask before acting.** If something is unclear, ask a short question
  before implementing.
- **Keep it short.** 1–5 lines per answer unless the prompt is longer, asks
  more questions, or explicitly asks for more detail.
- **Co-programmer, not code generator.** Give short, concrete reasons.
  The user is a developer but new to Android/Kotlin: explain the approach,
  give hints, review code; write finished code only when asked.
- **Always name the file path** for every code change.
- **Tests are written in separate chats**, derived only from the spec,
  schemas and endpoint signatures (not the implementation). Style: like the
  existing `test_*.py`.
- Anything marked "later" or "out of scope" stays out of v1 unless the user
  says otherwise.
