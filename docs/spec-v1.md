# Koe – Spezifikation v1

## 1. Datenmodell

### Folder

| Feld | Typ | Hinweis |
|---|---|---|
| id | int, PK | |
| name | text, eindeutig, nicht leer | |
| color_family | text, siehe `ColorFamily` | Standard `steel`, Palettenverweis statt Hex (siehe „Farbthema“ unten) |
| color_shade | int 1–5 | Standard `1` (= Grundfarbe der Familie) |
| is_system | bool | `true` nur für „Allgemein“, nicht löschbar |
| position | int | Reihenfolge beim Durchswipen |
| created_at | timestamptz | |

„Allgemein“ wird beim ersten Start angelegt. Sprach-Todos ohne erkennbaren Ordner landen im aktuellen Ordner (ohne aktuellen Ordner, z. B. aus Widget/Shortcut, im System-Ordner `is_system`).

**Routinen sind kein echter Ordner**, sondern eine Ansicht: alle Todos mit `recurrence ≠ none`, ordnerübergreifend. So kann ein wiederkehrendes Todo trotzdem in „IT-Ideen“ liegen, und die Ansicht funktioniert genauso als Widget.

### Todo

| Feld | Typ | Hinweis |
|---|---|---|
| id | int, PK | |
| text | text, nicht leer | |
| folder_id | int, FK, nicht null | Standard: Allgemein |
| important | bool | Standard `false` |
| recurrence | enum `none` / `daily` / `weekly` / `monthly` | Standard `none`, ersetzt `reoccuring` + Typ |
| recurrence_anchor | date, nullable | Pflicht bei `recurrence ≠ none`. Bestimmt bei weekly den Wochentag, bei monthly den Tag im Monat |
| due_type | enum `deadline` / `fixed`, nullable | |
| due_date | date, nullable | |
| due_time | time, nullable | nur `fixed`, erst mit Kalender-Feature |
| planned_for | date, nullable | Fokus-Ansicht: logischer Tag, für den das Todo eingeplant ist (nur einmalige Todos, siehe „Einplanen“ in Abschnitt 2) |
| completed_at | timestamptz, nullable | ersetzt `checked` |
| created_at | timestamptz | |
| updated_at | timestamptz | |

Regeln:
- `due_type` und `due_date` sind entweder beide gesetzt oder beide null.
- Wiederkehrende Todos haben in v1 keine Deadline.
- `fixed` wird in v1 nicht gespeichert (siehe Kalender-Stub).
- Wird `recurrence` geändert, wird `recurrence_anchor` auf heute gesetzt.
- `planned_for` gibt es nur bei `recurrence = none`; wird ein Todo wiederkehrend, wird es geleert.

### Settings

**Server** (eine Zeile, weil die Logik sie braucht):
- `timezone`: IANA-Name, z. B. `Europe/Berlin` (Sommer- und Winterzeit laufen automatisch)
- `reset_hour`: Standard `4`
- `urgent_days`: Schwelle für den Dringend-Bereich (siehe Abschnitt 2 „Dringend“), Standard `2`, `0`–`14`

**Zeitzone automatisch:** Die Zeitzone wird nie manuell eingegeben, sondern vom Gerät
übernommen. Beim App-Start (`MainViewModel`) und beim Öffnen der Einstellungen
(`SettingsViewModel`) wird `GET /settings` gelesen; weicht `timezone` von der Gerätezone ab,
gleicht `PATCH /settings` sie an. Fehler dabei bleiben beim App-Start still, die
Einstellungsseite meldet sie über die zentrale Fehlerabbildung.

**Gerät** (reine Darstellung): Theme hell/dunkel als Button-Gruppe „Hell | Dunkel“ in den
Einstellungen, Standard hell, kein „System“-Modus in v1, lokal per DataStore gespeichert.
Akzentfarbe: später. Farbthema („Arctic Mountains“, weitere später) als eigene Wahl, siehe
„Farbthema“ unten. „Text vor dem Speichern prüfen“ (früher „Text nach Aufnahme bearbeiten“,
Standard aus, SharedPreferences, `VoiceSettings`). „Aufnahme im App-Icon-Menü“ (Standard an,
SharedPreferences) steuert den App-Shortcut „Aufnahme“, siehe Abschnitt 4 „App-Shortcut". Widget-Design
„Weißes Glas“/„Schwarzes Glas“ (Standard Weißes Glas, SharedPreferences, unabhängig vom
App-Theme, **pro Widget-Instanz** in der Widget-Konfiguration, nicht in den Einstellungen; siehe Abschnitt 4 „Widgets“). Versteckter Bereich „Labor“ (Zustand
`LabSettings`, SharedPreferences) mit „Hintergrund weichzeichnen“ für den Aufnahme-Screen
(Standard an, `WidgetSettings`), siehe Abschnitt 4 „Einstellungen“.

### Farbthema

Statt fester Material-You-Farben hat die App wechselbare Farbthemen (`ui/theme/`). Ein Thema
(`KoeThemeDefinition`, siehe `ThemeDefinition.kt`) besteht aus einem Namen, den genutzten
Farbfamilien und je einer Rollen-Zuordnung (`ThemeRoles`) für Hell und Dunkel. Screens greifen
nie direkt auf Hex-Werte zu, sondern nur über `MaterialTheme.colorScheme` (von `KoeTheme`
gebaut). Weitere Themes sind einfach neue Einträge in `KoeThemes` (`ArcticMountainsTheme.kt`);
nicht jedes Theme muss alle Farbfamilien nutzen.

**Palette „Arctic Mountains"** (`ColorFamily.kt`, 5 Grundfarben, je 5 Abstufungen, Stufe 1 =
Grundfarbe. Bei den vier dunkleren Familien wird es von 1 nach 5 gleichmäßig heller und
blasser; bei `ice` (schon die hellste Familie) umgekehrt: von 1 nach 5 gleichmäßig
kräftiger/satter):

| Familie (Schlüssel) | 1 (Grundfarbe) | 2 | 3 | 4 | 5 |
|---|---|---|---|---|---|
| abyss | `#052659` | `#144795` | `#2E6AC6` | `#7095CE` | `#B0C0DA` |
| slate | `#3D5272` | `#576F94` | `#7D8FAB` | `#A5AFBF` | `#CACFD6` |
| steel | `#5483B3` | `#7999BB` | `#9BB0C5` | `#BAC6D2` | `#D7DCE2` |
| mist | `#7DA0CA` | `#99B2CF` | `#B3C3D6` | `#CBD4DF` | `#E1E5EA` |
| ice | `#C1E8FF` | `#9BDAFF` | `#75CCFF` | `#4FBEFF` | `#29B0FF` |

Alle 25 Abstufungen stehen als Ordnerfarbe zur Wahl, uneingeschränkt antippbar (Abschnitt 3,
Ordner-Datenmodell). Standard für neue Ordner und „Allgemein": Familie `steel`, Stufe 1
(`#5483B3`).

Warnfarbe für „überfällig" (ersetzt die frühere Komplementärfarbe, siehe Abschnitt 4
„Hauptscreen"): `#F0A04B` (Bernstein), als Text auf hellem Hintergrund die dunklere Stufe
`#B85C1E`.

Hintergründe: Dark `#12161C` (blaugrau getöntes Fast-Schwarz; Flächen/Karten/Todo-Zeilen
`#1A2029`, Schrift `#E2EAF3` ≈ 13:1, gedämpfte Schrift `#B3C7E0` ≈ 9:1, Akzent `#7DA0CA` ≈ 6:1),
Light `#F4F8FC` (bläuliches Off-White).

**Kontrast:** Manche Ordnerfarben sind auf dem jeweiligen Theme-Hintergrund von Natur aus
kontrastarm (z. B. sehr dunkle Abstufungen auf Dark, sehr helle auf Light). Das wird **nicht**
durch Sperren einzelner Farben in der Auswahl gelöst - alle 25 Abstufungen bleiben wählbar.
Stattdessen bestimmt wie bisher eine Helligkeitsberechnung (`needsDarkText`) die Text-/
Icon-Farbe auf der jeweiligen Ordnerfarbe (Header, wichtige Zeilen, Dringend-Bereich), damit
der Inhalt unabhängig von der gewählten Farbe lesbar bleibt.

## 2. Erledigt-Logik

Es wird **nichts zurückgesetzt oder umgeschrieben**. Ob ein Todo erledigt ist, wird beim Lesen aus `completed_at` berechnet.

### Logischer Tag
Ein Tag beginnt um `reset_hour` Ortszeit. 02:30 Uhr nachts gehört noch zum Vortag.

### Wiederkehrende Todos
Periodenbeginn:
- **daily:** heutiger logischer Tag, `reset_hour`
- **weekly:** letzter Tag ≤ heute, dessen Abstand zum Anker durch 7 teilbar ist, um `reset_hour`
- **monthly:** letzter Tag ≤ heute mit demselben Tag im Monat wie der Anker. Existiert der Tag nicht (Anker 31., Februar), zählt der Monatsletzte.

`is_done = completed_at ≥ Periodenbeginn`

Beginnt eine neue Periode, ist `completed_at` automatisch zu alt, und das Todo ist wieder offen.

Beispiel, Anker Dienstag 01.07.:
- Erledigt am Do 03.07.: erledigt bis Di 08.07. 04:00, danach offen.
- Nicht erledigt bis 08.07., dann erledigt am Do 10.07.: erledigt bis Di 15.07. 04:00.

Beide Fälle folgen derselben Regel. Das Datum muss nie neu gesetzt werden.

### Einmalige Todos
- `is_done = completed_at ≠ null`
- Sichtbar, solange offen oder `completed_at` im heutigen logischen Tag liegt (dann durchgestrichen).
- Danach ausgeblendet, **nicht gelöscht**. So bleibt Rückgängig möglich, und später gibt es eine Historie.

### Erledigte wiederkehrende Todos
Bleiben sichtbar, durchgestrichen, am Ende ihres Unterabschnitts (Täglich/Wöchentlich/Monatlich).
Beginnt eine neue Periode, sind sie automatisch wieder offen (siehe oben) und rutschen zurück
nach vorn. Entscheidet damit die bisher offene Entscheidung 3 (Abschnitt 5).

### Dringend
- Einmalig, `due_type = deadline`, nicht erledigt, alle mit Deadline - `important` spielt
  keine Rolle (Entscheidung, siehe Abschnitt 5 Nr. 1)
- Tage bis Fälligkeit ≤ `urgent_days` (Server-Settings, Standard 2; negativ = überfällig)
- Sortierung nach `due_date` aufsteigend (am längsten Überfälliges oben), dann wichtig vor
  nicht wichtig
- Anzeige: „noch 2 Tage“, „heute fällig“, „seit 3 Tagen überfällig“
- Erscheinen **nicht zusätzlich** unter „Einmalig“ im jeweiligen Ordner - `GET /todos`
  schließt sie dort aus

### Einplanen (Fokus-Ansicht)
- Ein einmaliges Todo ist immer nur **heute, morgen oder gar nicht** eingeplant (`planned_for`);
  neues Einplanen überschreibt. Das Backend rechnet „today“/„tomorrow“ in den **logischen Tag**
  um (`reset_hour`/Zeitzone aus den Settings), die App rechnet nie selbst.
- **Nicht Geschafftes:** `planned_for` < heute und offen gilt als **nicht geplant** - es taucht in
  Heute/Morgen nirgends auf und wird wieder Vorschlag. Kein Reset-Job, beim Lesen berechnet
  (`serializers.to_read` liefert dafür `planned_for = null`), wie die Erledigt-Logik.
- `TodoRead.planned_day` (`"today" | "tomorrow" | null`) ist das daraus berechnete Feld, das die App
  benutzt.
- Routinen (`recurrence ≠ none`) werden nie eingeplant (`422`).
- **Grundregel:** Was für HEUTE geplant ist, gehört zu Heute. Im Planungsmodus Morgen taucht es nur
  in einem eigenen Abschnitt auf (siehe „Fokus-Ansicht“), nicht in Vorschlägen und nicht in „Alle
  offenen“ (`GET /todos/suggestions` und `/todos/open` schließen `planned_for` = heute aus).
- **Übernommen** („gestern geplant, nicht geschafft“): `planned_for` < heute und offen, auch ohne
  Deadline. `TodoRead.carried_over` markiert sie (nur in `/todos/suggestions` ausgewertet).

### Sortierung innerhalb eines Bereichs
Gilt für Wiederkehrend (je Unterüberschrift) und Einmalig; Dringend hat seine eigene
Sortierung (siehe oben). Reihenfolge: erst wichtige Todos, dann nicht wichtige; innerhalb
davon Todos mit Deadline zuerst, nächste Fälligkeit zuerst (ohne Deadline ans Ende der
Gruppe); danach der Rest nach `created_at` aufsteigend (ältestes zuerst). Erledigte landen
danach am Ende des jeweiligen Abschnitts (bzw. Unterabschnitts bei Wiederkehrend), intern in
derselben Reihenfolge. Wiederkehrende haben in v1 nie eine Deadline (siehe Todo-Regeln), die
Deadline-Sortierung wirkt dort also nicht. Einzige Quelle dieser Sortierung ist `GET /todos`
(auch `view=routine`); die App übernimmt die Reihenfolge unverändert.

## 3. API

Alle Endpunkte erwarten `Authorization: Bearer <API_TOKEN>`.
Todo-Antworten enthalten berechnete Felder: `is_done`, `days_until_due`.

| Methode | Pfad | Zweck |
|---|---|---|
| GET | `/health` | Lebenszeichen (ohne Token) |
| GET | `/folders` | alle Ordner, sortiert nach `position` |
| POST | `/folders` | Ordner anlegen `{name, color_family, color_shade}` |
| PATCH | `/folders/{id}` | Name, Farbe, Position ändern |
| DELETE | `/folders/{id}?todos=move\|delete` | löschen; `todos` default `move` (Todos nach Allgemein); `409` bei Allgemein |
| GET | `/todos?folder_id={id}` | sichtbare Todos eines Ordners |
| GET | `/todos?view=routine` | alle wiederkehrenden Todos |
| GET | `/todos/urgent` | Dringend-Bereich; optional `folder_id` und `within_days` (0-14, ersetzt `urgent_days` nur für diese Anfrage; genutzt von den lokalen Benachrichtigungen) |
| GET | `/todos/planned?day=today\|tomorrow` | Fokus-Ansicht: einmalige Todos, die für diesen logischen Tag eingeplant sind. Offene zuerst (Sortierung wie Abschnitt 2), bei `today` dahinter die heute erledigten (durchgestrichen); bei `tomorrow` nur offene |
| GET | `/todos/suggestions` | Vorschläge für Morgen, max. 10 insgesamt: **zuerst** die übernommenen (`planned_for` < heute, offen, auch ohne Deadline, `carried_over = true`), dann offene einmalige Todos aller Ordner mit Deadline in den nächsten 7 Tagen (inkl. überfällig). Reihenfolge je Gruppe dringend+wichtig → dringend → wichtig → normal (dringend = innerhalb `urgent_days`), innerhalb nach `due_date`. **Ohne** die für heute Geplanten; für morgen Geplante sind enthalten (`planned_day` zeigt das) |
| GET | `/todos/open` | alle offenen einmaligen Todos aller Ordner („Alle offenen“), mit `folder_id`, nach Ordner-`position`, dann Standardsortierung; **ohne** die für heute Geplanten |
| POST | `/todos/{id}/plan` | `{"day": "today" \| "tomorrow" \| null}`: einplanen bzw. austragen; `422` bei wiederkehrenden Todos |
| POST | `/todos` | manuell anlegen |
| PATCH | `/todos/{id}` | bearbeiten |
| DELETE | `/todos/{id}` | löschen |
| POST | `/todos/{id}/complete` | abhaken (`completed_at = now`) |
| POST | `/todos/{id}/uncomplete` | Haken entfernen (`completed_at = null`) |
| POST | `/voice-todos` | Transkript → Todos (siehe unten) |
| POST | `/voice-todos/correct` | Spracherkennungsfehler im Transkript korrigieren (siehe unten) |
| POST | `/calendar/events` | Stub, antwortet `501 Not Implemented` |
| GET | `/settings` | Server-Settings lesen |
| PATCH | `/settings` | Server-Settings ändern |

### `/voice-todos`

Request:
```json
{ "text": "...", "folder_id": 3, "answer": null, "plan": null }
```

`plan` (optional, `"today"` | `"tomorrow"`): angelegte **einmalige** Todos werden direkt eingeplant (Fokus-Seite, Planen-Benachrichtigung).

Response:
```json
{
  "created": [ /* Todo */ ],
  "skipped": [ { "text": "Zahnarzt Dienstag 10 Uhr", "reason": "fixed_not_supported" } ],
  "created_folders": [ /* Folder, per Sprache neu angelegt */ ],
  "question": null
}
```

- Die App schickt **Text**, kein Audio. Die Umwandlung macht der SpeechRecognizer auf dem Gerät.
- Ist Haiku unsicher, kommt eine `question` zurück und **nichts wird gespeichert**. Die App zeigt die Frage und schickt `text` + `answer` erneut.
- Erkannte Termine (`fixed`) werden **nicht still verworfen**, sondern unter `skipped` zurückgegeben und dem Nutzer angezeigt.
- Ordner können per Sprache entstehen, über dasselbe Feature wie Todos (kein eigener Button,
  siehe „Ordner anlegen per Sprache“ unten). Neu angelegte Ordner stehen unter `created_folders`.

Eingabe für Haiku:
- Transkript
- heutiges Datum mit Wochentag und Zeitzone (sonst kann „bis Freitag“ nicht aufgelöst werden)
- Liste der Ordnernamen und der aktuelle Ordner

Ausgabe von Haiku (nur JSON):
```json
[ { "text": "", "folder": "", "new_folder": false, "important": false,
    "recurrence": "none", "due_type": null, "due_date": null } ]
```

### Ordner anlegen per Sprache
- `new_folder: true` setzt Haiku nur, wenn das Transkript **explizit** einen Zielordner nennt,
  der nicht in der gegebenen Ordnerliste steht (z. B. „in Ordner Z“, „neuer Ordner Z für...“,
  „Ordner Z anlegen“). `folder` enthält dann den gewünschten neuen Namen.
- Wird im Transkript **kein** Ordner genannt, bleibt `folder` der aktuelle Ordner und
  `new_folder` false — Haiku rät nie einen Ordnernamen.
- Backend: `new_folder: true` + unbekannter, nicht-leerer Name → Ordner wird angelegt
  (Farbe `steel`/1, ans Ende sortiert) und die Todos landen darin.
  Unbekannter Ordner **ohne** `new_folder` → aktueller Ordner, ohne aktuellen Ordner der System-Ordner (Schutz gegen
  Fehlhörer/Halluzination von Haiku).

### Fehlerfall
Schlägt der Request fehl, bleibt das Transkript in der App erhalten (mit „Erneut senden“). Gesagtes darf nie verloren gehen.

App-weit (nicht nur Sprachaufnahme): eine zentrale Funktion (`util/NetworkErrors.kt`,
`describeError`) bildet Exceptions/HTTP-Status auf feste Texte ab, die in der UI landen -
nie Hostname, URL, IP oder rohe Exception-Texte, Details nur via `Log.e`. Genutzt von
Hauptbildschirm, Todo-Bearbeiten und Ordnerverwaltung. Der Hauptbildschirm lädt beim
ersten Fehlschlag (noch keine Ordner geladen) einen ruhigen Fehlerzustand mit „Erneut
versuchen“ (und „Tailscale öffnen“, falls installiert) statt nur die Fehlermeldung zu
zeigen - Kapsel und Hub bleiben erreichbar. Zusätzlich lädt die App automatisch neu,
sobald wieder eine Verbindung da ist (`ConnectivityManager`-Callback, auch für VPN,
nur im Vordergrund, debounced).

### `/voice-todos/correct`

Läuft vor dem Bestätigungsschritt: korrigiert Spracherkennungsfehler im Transkript (Deutsch
mit englischen Wörtern und Titeln), bevor der Nutzer den Text sieht. Kein Glossar, keine
Einstellung - läuft immer.

Request:
```json
{ "text": "...", "folder_id": 3 }
```

Response:
```json
{ "corrected_text": "...", "changed": true }
```

- Speichert nichts.
- Eingabe für Haiku: Transkript, aktueller Ordner, alle Ordnernamen, die Texte der zuletzt
  angelegten Todos (bis zu 50, ohne Duplikate, Gesamtlänge begrenzt auf ~2000 Zeichen) - damit
  Schreibweisen von Titeln und Namen übernommen werden können.
- Haiku korrigiert nur Wörter, die lautlich nach einem anderen Begriff klingen, vor allem
  Titel und Eigennamen (auch außerhalb des gegebenen Kontexts, wenn Haiku sie sicher kennt).
  Keine Umformulierung, nichts wird hinzugefügt, Unsicheres bleibt unverändert.
- Fehlerfall (Claude-API-Fehler, Antwort nicht als JSON parsbar, Timeout ~8 s): `200` mit
  `corrected_text` = Originaltext und `changed: false`. Fehler wird mit Stacktrace geloggt.
  Gesagtes darf nie verloren gehen.
- Logging: Dauer und `changed` auf INFO; Original- und korrigierter Text nur auf DEBUG.

App-Ablauf: Nach dem Loslassen/Senden der Aufnahme ruft die App zuerst `/voice-todos/correct`
auf (Ladeanzeige „Korrigiere …“), bevor der bestehende Bestätigungsschritt (Abschnitt 5
Entscheidung 6) den korrigierten Text editierbar zeigt. Bei `changed: true` zusätzlich eine
Zeile „Erkannt: ...“ mit dem Originaltext und einem Button, ihn zu übernehmen. Danach läuft
alles wie bisher (Bestätigen → `/voice-todos`). Schlägt der Request selbst fehl (Netzwerk),
zeigt die App wie bisher den Originaltext mit „Ist Tailscale aktiv?“-Hinweis.

## 4. UI

### Hauptscreen
Der Pager hat **eine Seite mehr als Ordner**: Seite 0 ist die Fokus-Ansicht (links vom ersten
Ordner), Seite n + 1 der n-te Ordner. Der App-Start bleibt auf dem ersten Ordner (Seite 1).
- **Kapsel (Header):** Hintergrund in Ordnerfarbe, reicht bis unter die Statusleiste
  (edge-to-edge); deren Icons (Uhrzeit, Akku, Benachrichtigungen) sowie die der
  Navigationsleiste unten wechseln per Helligkeitsberechnung zwischen hell/dunkel - passend
  zur Ordnerfarbe, auf Ansichten ohne farbigen Header passend zum Theme. Ordnername groß,
  darunter Punkte-Indikator für weitere Ordner, darunter ein dezenter Griff (⌄, Textfarbe mit
  reduzierter Deckkraft) als sichtbarer Hinweis, dass sich die Kapsel öffnen lässt. Text- und
  Iconfarbe per Helligkeitsberechnung (gelbe Ordner bleiben lesbar). Beim Swipen (siehe unten)
  blenden Header-Farbe und Punkte-Indikator fließend proportional zum Swipe-Fortschritt
  zwischen den Ordnerfarben (nicht erst nach dem Umblättern).
  **Kein eigener Zugriff mehr auf eine Sidebar** - die Kapsel ist der einzige Zugang zu allem
  außer der Liste selbst (siehe „Hub" unten). Die Kapsel wird **immer** angezeigt: ohne geladene
  Ordnerdaten (Erstladen, Fehler, offline) zeigt sie „Koe“ in neutraler Theme-Farbe
  (`surfaceVariant`), Tippen/Ziehen öffnet den Hub (Gedrückthalten tut dann nichts). So sind
  Einstellungen und Server-Status immer erreichbar.
- **Gesten-Kontrakt der Kapsel**, bewusst minimal und gegenseitig ausschließend (ein
  Pointer-Event-Loop statt mehrerer konkurrierender Erkenner, mit Schwellenwerten):
  - **Horizontal wischen** wechselt den Ordner (wie bisher, über den `HorizontalPager` unter
    der Kapsel, nicht die Kapsel selbst).
  - **Tippen** oder **nach unten ziehen** (über eine Mindeststrecke) öffnet den Hub.
  - **Gedrückt halten** (ohne vorher die Pull-Schwelle zu erreichen) bearbeitet den aktuellen
    Ordner (Name, Farbe aus der 5×5-Palette - dieselbe Bearbeiten-Logik wie in der
    Ordnerverwaltung, siehe „Hub" unten).
  - Jede andere Bewegung (z. B. über die Touch-Slop-Schwelle hinaus, aber weder Pull noch
    Long-Press erreicht) tut nichts.
- **Schwebender Look:** die Kapsel ist kapselartig (abgerundeter Unterrand statt flacher
  Unterkante) mit weichem, breitem Schatten (`ui/common/FloatingShadow.kt`, getönter
  `Modifier.shadow`, im Dark Mode hell/dezent statt dunkel), die Liste darunter hat keine eigene
  Rundung/Fläche mehr und liegt direkt auf dem Theme-Hintergrund. Kein Rand (Stroke) um
  gerundete Flächen - weder Kapsel noch Todo-Zeilen noch Hub.
- **Kapsel der Fokus-Seite:** neutral (`surfaceVariant`) mit „Heute“ bzw. „Morgen“ (aktiver Modus).
  Tippen/Ziehen öffnet den Hub, Gedrückthalten tut nichts. Der Punkte-Indikator zeigt die
  Fokus-Seite mit eigenem Symbol (kleiner Stern) vor den Ordner-Punkten.
- **Dringend** (nur sichtbar, wenn nicht leer)
- **Wiederkehrend** mit Unterüberschriften Täglich, Wöchentlich, Monatlich
- **Einmalig**
- Zeile: schwebt mit dezentem Schatten statt flach zu liegen (siehe „Schwebender Look“ oben).
  Checkbox, Text, ggf. Deadline-Hinweis. Zeilenhintergrund immer Off-White (hell) bzw.
  ein vom Screen-Hintergrund klar unterscheidbares Dunkelgrau (dunkel) – siehe „Theme“ unten.
  Wichtig → zusätzlich ein schmaler vertikaler Balken in Ordnerfarbe links neben der Checkbox.
  Ausnahme: im Dringend-Bereich bleibt ein wichtiges Todo wie zuvor voll in Ordnerfarbe
  hinterlegt, kein Balken (ein nicht wichtiges Dringend-Todo zeigt wie überall sonst normalen
  Zeilenhintergrund ohne Balken).
- **Offen (Code ≠ Ziel):** laut Abschnitt 1 „Farbthema“ soll „überfällig“ die Theme-Warnfarbe
  (Bernstein) nutzen; `overdueLabelColorHex` in `util/ColorContrast.kt` färbt aktuell noch Rot.
  Aktueller Stand im Code: „seit X Tagen überfällig“ wird in Rot eingefärbt. Zuerst wird nur die Helligkeit angepasst,
  bis der Kontrast zum tatsächlichen Zeilenhintergrund mindestens 4.5:1 beträgt; liegt die
  Ordnerfarbe selbst schon farblich nah an Rot oder reicht kein roter Ton, fällt die Farbe auf
  Schwarz zurück. „noch X Tage“ / „heute fällig“ bleiben in der normalen Textfarbe.
- Tippen auf die Zeile hakt ab bzw. entfernt den Haken (`POST .../complete` bzw.
  `.../uncomplete`); kein Lade-Indikator, kein Neuladen der Liste (Optimistic Update,
  Positionswechsel animiert). Langes Drücken öffnet das Bearbeiten-Formular. Löschen im
  Formular, mit Rückfrage.
- Erledigte Todos bleiben durchgestrichen sichtbar (siehe Abschnitt 2); kein Snackbar-Undo,
  Rückgängig geht durch erneutes Antippen. Schlägt Abhaken/Rückgängig fehl, zeigt eine kurze
  Snackbar-Fehlermeldung und der vorherige Zustand bleibt erhalten.

### Fokus-Ansicht „Heute | Morgen“
Ruhige Ansicht für ADHS, kein neuer Ordner. `ui/focus/FocusPage.kt` + `viewmodel/FocusViewModel.kt`
(Activity-scoped, Optimistic Updates mit Rollback über `describeError`, `WidgetRefresh` nach
Änderungen). Unter der Kapsel ein Umschalter „Heute | Morgen“ (`SegmentedButton`, Standard
Heute; Wechsel per Crossfade). Laden beim Öffnen der Seite (`refresh()`), Fehler als ruhiger
Text mit „Erneut versuchen“.

**Heute:**
- Oben eingeklappt „Routinen (N offen)“ → klappt die wiederkehrenden Todos auf (`view=routine`),
  normal abhakbar.
- Liste der für heute geplanten Todos: Antippen hakt ab (Morph + Haptik wie in den Ordnern).
  Erledigte rutschen durchgestrichen ans Ende, erneutes Antippen nimmt zurück. Zur Seite wischen
  (`SwipeToDismissBox`) = „Aus Heute entfernen“ (`plan = null`) mit Snackbar „Rückgängig“.
- Ganz unten „+ Aus Ordnern hinzufügen“ → Bottom Sheet „Alle offenen“, gruppiert nach Ordner
  (Ordnername auf Chip in Ordnerfarbe, einklappbar). Antippen plant für heute ein bzw. wieder aus
  (Marker sichtbar; für morgen Geplante zeigen den Hinweis „für morgen geplant“).
- Leerzustand: „Noch nichts für heute geplant“ + Knopf „Planen“ (öffnet das Sheet).

**Morgen (Planungsmodus):** kein Abhaken, Antippen wählt nur aus oder ab (`plan tomorrow` ↔
`null`), gewählt = gefüllter Kreis mit Haken in Akzentfarbe (Spring). Oben eine blasse Zeile
„Routinen laufen morgen automatisch weiter“ (nicht wählbar). Abschnitte: „Für morgen (N)“,
„Vorschläge“ (`/todos/suggestions`, Gewählte markiert, übernommene mit Hinweis „gestern geplant“
zuerst), „Alle offenen“ (`/todos/open`, nach Ordner gruppiert, einklappbar, standardmäßig zu) und
darunter ein einklappbarer Abschnitt **„Schon für heute geplant (N)“** (standardmäßig zu; die
OFFENEN Todos aus `/todos/planned?day=today`, `is_done == false`). Antippen wählt sie für morgen und
überschreibt heute (Hinweis „von heute verschoben“). Heute schon erledigte Geplante erscheinen in der
Morgen-Ansicht nirgends. Für heute Geplante stehen weder in Vorschlägen noch in „Alle offenen“;
entsprechend fehlen sie im Sheet „Aus Ordnern hinzufügen“ der Heute-Ansicht (dort sind sie ja schon).
**Sanfte Grenze:** beim 6. gewählten Todo einmal pro Planungsabend (Tag mit 4-Uhr-Wechsel, nur im
Speicher) der Dialog „Das ist schon viel für einen Tag – sicher?“ (Ja / Doch nicht). Keine Suche
(bewusst).

**Aufnahme & Bearbeiten:** Auf der Fokus-Seite plant der Hinzufügen-Button direkt für den aktiven
Modus ein (Sprache: `plan` an `/voice-todos`, Ordner per Haiku, sonst System-Ordner; manuell: das
Formular startet mit dem System-Ordner und der Auswahl, `POST .../plan` nach dem Anlegen).
Das Bearbeiten-Formular hat für einmalige Todos „Einplanen: – | Heute | Morgen“. Die normalen
Ordner-Listen bleiben unverändert.

### Hinzufügen-Button (unten rechts, rund)
- Schwebt mit weichem Schatten (siehe „Schwebender Look“ oben), kein Rand.
- **Tippen:** manuelles Formular
- **Gedrückt halten:** Aufnahme, Loslassen sendet ab. Sichtbares Press-Highlight beim Drücken.
  **Sprechpausen** beenden die Aufnahme nicht und verwerfen den Text nicht: bei Stille
  (Ergebnis/„nichts verstanden“) startet der Recognizer neu und der neue Text wird angehängt
  (`VoiceRecordingViewModel.startRecording(continuous = true)`; nur der Button, nicht der
  Aufnahme-Screen). Enden tut die Aufnahme nur durch Loslassen/Senden/Abbrechen.
- **Nach links wischen = verwerfen (wie WhatsApp):** Beim Halten erscheint links ein
  Mülleimer-Ziel (ca. 2/3 der Strecke zum linken Rand). Der Button folgt dem Finger horizontal
  (begrenzt am Ziel). Am Ziel („scharf“) wird Ziel und Button rot, das Ziel größer, leichte Haptik;
  Loslassen verwirft (Button wird eingesaugt). Zurückschieben vor dem Loslassen = weiter aufnehmen.
  Hoch (fixieren) und links (verwerfen) schließen sich aus: die erste deutliche Richtung gewinnt.
- **Aufnahme-Form:** beim Halten morpht der Button zur gestreckten Form (siehe „Motion“).
- **Hochschieben:** Der Button folgt dem Finger nach oben (vertikaler Offset, begrenzt bis zur
  Lock-Schwelle). Dort teilt er sich animiert (federnd) in zwei auseinanderfahrende Kreise;
  die Aufnahme ist fixiert:
  - Senden: gefüllt in Ordnerfarbe, Häkchen weiß oder schwarz (je nach Kontrast)
  - Abbrechen: nur Umriss in Ordnerfarbe, X-Symbol
  Nach Senden/Abbrechen fahren beide Kreise animiert zu einem Button zurück. Das Teilen ist
  „bubbly“ (`bubblySpec`: Überschwingen, leichter Squash/Stretch des Hauptkreises, Abbrechen-Kreis
  „poppt“ auf).
- **Live-Text-Blase:** hängt am Button und wandert beim Hochschieben mit (immer darüber, auch
  im fixierten Zustand über den zwei Kreisen).

Text- und Iconfarbe auf farbigen Flächen (Header, wichtige Zeilen, Senden-Button) per Helligkeitsberechnung wählen, damit auch gelbe Ordner lesbar bleiben.

Nach dem Senden/Loslassen zeigt eine Sprechblase kurz „Korrigiere …“, während
`/voice-todos/correct` läuft (siehe Abschnitt 3), bevor der Bestätigungsschritt erscheint.


### Motion
Grundsatz: Animationen nur bei **Zustandswechseln**, die Liste bleibt ruhig, kein Bounce beim
Ordnerwechsel. Ordnerwechsel selbst: bereits geladene Ordner erscheinen ohne Ladeanzeige
(Cache je Ordner im `MainViewModel`, stilles Nachladen); ein Ladekreis erst, wenn ein Ordner ohne Daten
länger als 300 ms lädt. Zentrale Helfer in `ui/common/Motion.kt` (`spatialSpec`, `effectsSpec`,
`quickSpec`, `listPlacementSpec`, `hubEnter`/`hubExit`): ist in den Systemeinstellungen
„Animationen entfernen“ aktiv (`ValueAnimator.areAnimatorsEnabled() == false`, also
`ANIMATOR_DURATION_SCALE = 0`), ersetzen sie Springs durch kurze Fades/Tweens (100 ms) -
Aufrufer prüfen das nie selbst.
- **Motion-Basis:** Material3 ist hier 1.4.0; `MaterialExpressiveTheme`, `MotionScheme.expressive()`
  und `LoadingIndicator` sind dort noch `internal` (öffentlich erst ab Material3 1.5.0-alpha).
  Kein Upgrade; `Motion.kt` nutzt eigene, expressiv gefederte Werte, die sich später auf
  `MaterialTheme.motionScheme` umstellen lassen.
- **Expressive Springs:** `bubblySpec` (Dämpfung 0.45, Teilen/Mülleimer) und `suckSpec`
  (Einsaugen beim Verwerfen) in `Motion.kt`; bei „Animationen entfernen“ kurze Tweens.
- **Wellen-Rand:** Während der Aufnahme hat der Button einen welligen, fließenden Rand
  (`ui/common/WavyShape.kt`: r(θ) = Rundrechteck-Radius + A·sin(9θ − phase), Basis ist die
  FAB-Morph-Form, daher kein Sprung). Die Phase läuft im Uhrzeigersinn, 1 Umdrehung ≈ 3,5 s
  (`withFrameNanos`, nur solange Wellen sichtbar sind). Die Amplitude A (1,5-4,5 dp) folgt dem
  weich geglätteten Pegel (`VoiceRecordingViewModel.rmsLevel`), mit Minimum, damit der Rand auch in
  Sprechpausen lebt. Füllung (`drawBehind`) und Schatten (`graphicsLayer` mit neuer `WavyShape` je
  Update) folgen der Form; nur Layer-/Draw-Phase, keine Recomposition pro Frame. Übergänge: Ruhe =
  Kreis; Halten = Wellen blenden ein; Ziehen nach links = Wellen laufen mit, am Mülleimer-Ziel
  schneller/stärker (×2 / ×1,6); Verwerfen/Loslassen/Senden/Abbrechen = Wellen glätten sich;
  Fixieren = erst zum Kreis beruhigen, DANN bubbly Teilung, der Senden-Kreis bekommt danach die
  Wellen wieder. Bei „Animationen entfernen“: keine Wellen, statischer Kreis.
- **FAB-Morph:** beim Aufnehmen (Gedrückthalten) wird der runde Button zu einer leicht
  gestreckten, weniger runden Form (Breite 56 → 84 dp, Ecken 28 → 22 dp), beim Hochschieben
  (Fixieren) zurück zum Kreis, aus dem sich Senden/Abbrechen teilen. Gesten/Logik unverändert.
- **Ladeanzeige:** während `/voice-todos/correct` und `/voice-todos` zeigen Plus-Button und
  Aufnahme-Screen `KoeLoadingIndicator` (drehende, zwischen Kreis und Rundquadrat morphende
  Form) statt des Standard-Spinners; Platzhalter für den echten Expressive-`LoadingIndicator`.
- **Abhaken:** die Checkbox morpht in ~220 ms vom Kreis-Umriss zum gefüllten Kreis mit
  gezeichnetem Haken (bounce-frei), dazu leichte Haptik (`Confirm`, beim Zurücknehmen
  `SegmentTick`); die Zeile gleitet in ≤ 260 ms an ihren neuen Platz (`listPlacementSpec`).
  Optimistic Update unverändert.

### Hub
Wächst aus der Kapsel (Container-Transform-Näherung: `AnimatedVisibility` mit `expandVertically`/
`shrinkVertically` + Fade, Spring-Motion, bei aktivierter Bedienungshilfe „Animationen
entfernen“ nur ein Fade). Echter `SharedTransitionLayout`/`sharedBounds`-Transform bewusst nicht umgesetzt: Kapsel und Hub sind getrennte Layer mit unterschiedlichem Inhalt, die Umstellung wäre ohne visuelle Prüfung zu riskant (Gesten der Kapsel, Scrim). Ein Vollbild-Scrim dahinter dimmt den Rest des Screens (deckt auch
die Kapsel selbst ab, erneutes Tippen auf sie schließt den Hub also automatisch mit). Look wie
der Rest der App: Theme-Farben, keine Rahmenlinien, weicher Schatten, runde Ecken (derselbe
kapselartige, abgerundete Unterrand wie die Kapsel selbst).

Inhalt, von oben nach unten:
- **Heute:** Chip „Heute“ (neutral, Stern) ganz vorne vor den Ordnern, öffnet die Fokus-Seite.
- **Ordner:** alle Ordner als Chips in Ordnerfarbe (Textfarbe per Helligkeitsberechnung), der
  aktuelle mit einem Häkchen markiert. Tippen wechselt zu dem Ordner und schließt den Hub.
  Langes Drücken auf einen Chip bearbeitet diesen Ordner (dieselbe Bearbeiten-Logik wie unten).
  Ein „+“-Chip legt einen neuen Ordner an (Standard `steel`/1, siehe Abschnitt 1 „Farbthema“).
  Rechts daneben „Bearbeiten ›“ führt zur bestehenden Ordnerverwaltung (Reihenfolge,
  Umbenennen, Farbe, Löschen-Dialog mit „Nach Allgemein verschieben“ / „Löschen“ /
  „Abbrechen“ bei offenen Todos, sonst einfache Ja/Nein-Rückfrage - unverändert).
- **„Einstellungen ›“** führt zur Einstellungsseite (siehe „Einstellungen“ unten).
- Ohne Ordner (Fehler/offline) enthält der Hub nur den Fehlerhinweis mit „Erneut versuchen“
  (und „Tailscale öffnen“, falls installiert) sowie „Einstellungen ›“.

Schließen: nach unten wischen (auf dem Scrim), außerhalb tippen, System-Zurück (inkl.
Predictive Back) oder erneut auf die Kapsel tippen (s. o.). Mehrfaches schnelles Tippen auf die
Kapsel oder auf Hub-Einträge navigiert nie doppelt und erzeugt keinen leeren Backstack (eigene
Debounce-Sperre, `NAV_DEBOUNCE_MS` in `MainScreen.kt` - hatten wir schon einmal beim
Hamburger-Icon: weißer Screen durch doppelte Navigation).

### Einstellungen
`LargeTopAppBar` „Einstellungen“ (kollabiert beim Scrollen), Zurück-Pfeil links, edge-to-edge.
Wiederverwendbare Bausteine in `ui/settings/SettingsComponents.kt`: `SettingsSection` (Label in
Primärfarbe, `labelLarge`), `SwitchRow`, `ValueRow` (Wert rechts + Chevron), `StepperRow`,
`SegmentedRow`, alle auf Basis von `ListItem` (`trailingContent`). Ein Icon pro Zeile, Titel
`titleMedium`, Untertitel nur wenn nötig (`bodyMedium`, gedämpft). Keine Entwicklersprache in
der UI. Gruppen:

1. **Aussehen:** Farbthema als horizontale Karten-Galerie (Foto, Schriftzug in Landessprache, Name,
   Haken bei Auswahl; Wechsel blendet die Farben weich über, `animateColorAsState` in
   `KoeTheme`); Darstellung „Hell | Dunkel“ als verbundene Button-Gruppe (keine
   System-Option).
2. **Aufnahme:** „Text vor dem Speichern prüfen“, „Aufnahme im App-Icon-Menü“.
3. **Tag & Fristen** (Etikett „auf dem Server“, `SettingsViewModel`): „Dringend ab N Tagen“ mit
   −/+ (je 48 dp, Bereich 0–14 wie im Backend) und Live-Vorschau („Todos mit Deadline bis
   Do, 17.12.“, der heutige Tag richtet sich nach `reset_hour`); „Neuer Tag beginnt um“
   öffnet eine Stundenauswahl (0–23, speichert `reset_hour`); „Zeitzone“ nur als Anzeige
   („Europe/Berlin (automatisch)“, siehe Abschnitt 1). Änderungen gelten sofort, werden
   gespeichert (Stepper: nach kurzer Ruhe, ein Request) und bei einem Fehler auf den
   gespeicherten Wert zurückgesetzt, Meldung per `describeError` (Snackbar).
4. **Widgets:** „Widget hinzufügen ›“ öffnet ein Sheet mit den verfügbaren Widgets („Aufnahme“, „Dringend“, „Liste“, „Heute“)
   und ruft `AppWidgetManager.requestPinAppWidget()` auf; ohne Launcher-Unterstützung
   erscheint ein kurzer Hinweis zum manuellen Hinzufügen. Mehr nicht: das Widget-Design ist pro
   Widget in der Widget-Konfiguration einstellbar (siehe „Widgets“).
5. **Verbindung & Info:** „Server“ (`GET /health`): „Erreichbar“ (grüner Punkt) oder „Nicht
   erreichbar – Tailscale aktiv?“ (Warnfarbe), Tippen prüft erneut, kein Hostname/keine URL.
   „Version“: „App 0.3.0 · Server 0.3.0“, ohne Versionsfeld im Backend (alt) nur die App-Version.
6. **Labor** (versteckt): 7× Tippen auf die Versionszeile (Pause > 2 s setzt den Zähler zurück)
   schaltet den Bereich frei (Toast, Zustand lokal gespeichert). Enthält „Hintergrund
   weichzeichnen“ (Aufnahme-Screen), in Debug-Builds den Debug-Hinweis und „Labor ausblenden“.

### Widgets
Grundsätze: keine Routine-Ansicht in Widgets; jedes Widget zeigt seine Info nur einmal (Dringende
  nur im Dringend-Widget). Alle nutzen `WidgetGlass` + `WidgetConfigScaffold`.
- **Listen-Widget** (`widget/ListWidget.kt`, `ListData.kt`, `ListWidgetActions.kt`): offene Todos
  eines Ordners (`GET /todos?folder_id=`, schließt Dringende schon aus; nur `is_done == false`,
  Reihenfolge unverändert vom Backend), Größen 3x2 bis 4x4 (resizable, grobe dp-Grenzen je
  Launcher-Raster). Kopfzeile ‹ Ordnername ›: die Pfeile wechseln den Ordner (nach `position`,
  rundum); Ordnername fett in Ordnerfarbe mit derselben Kontrastregel wie im Dringend-Widget
  (`widget/WidgetCommon.kt`, geteilt). Zuletzt gezeigter Ordner und aktive Seite werden pro
  `appWidgetId` gemerkt; ein gelöschter Ordner fällt auf den System-Ordner zurück. Zwei Seiten
  „Einmalig“ und „Wiederkehrend“, umschaltbar per Chevron unten mittig (zeigt dezent die aktive
  Seite); Wiederkehrend mit Unterüberschriften Täglich/Wöchentlich/Monatlich (nur wenn nicht
  leer). Zeile: Abhak-Kreis + Todo-Text (Hauptschrift), wichtig = schmaler Balken in Ordnerfarbe
  wie in der App; scrollbar. **Abhaken im Widget** (`CompleteTodoAction`): blendet das Todo sofort
  aus, `POST /todos/{id}/complete`, danach `WidgetRefresh.all` (Listen- und Dringend-Widgets);
  bei Fehler erscheint das Todo wieder, dazu ein ruhiger Einzeiler (`describeError`). Tippen auf
  den Text öffnet die App im Ordner. Leerzustand je Seite „Nichts offen“. Konfiguration
  (`ListWidgetConfigActivity`): Glas-Stil + Startordner. Aktualisierung wie beim Dringend-Widget
  (`WidgetRefresh.all` nach jeder Todo-/Ordneränderung in der App, `updatePeriodMillis` 30 min).
- **Fokus-Widget „Heute | Morgen“** (`widget/FocusWidget.kt`, `FocusData.kt`, `FocusWidgetReceiver.kt`,
  `config/FocusWidgetConfigActivity.kt`, `focus_widget_info.xml`, `widget_focus_preview.xml`): zeigt die
  eingeplanten, **offenen einmaligen** Todos (`GET /todos/planned?day=today|tomorrow`, `is_done == false`;
  keine Routinen, keine Vorschläge). Größen 3x2 bis 4x4 (resizable), Glas-Stil pro Instanz (Konfiguration:
  nur der Glas-Stil). Kopfzeile: „Heute“/„Morgen“ fett, rechts dezent das Datum des logischen Tages
  („Mi, 16.12.“, aus `reset_hour`, zuletzt bekannter Wert in `WidgetSettings`); bei Heute zusätzlich dezent
  „2 von 5“ (heute erledigte Geplante mitgezählt, angezeigt werden nur die offenen). Umschalten per Chevron
  unten mittig wie im Listen-Widget; die Seite steht pro `appWidgetId` im Glance-State
  (`FocusWidgetKeys.PAGE`), Ablauf wie beim Listen-Widget: Zustand schreiben → Daten für genau diese Seite
  laden → rendern. Zeile: Abhak-Kreis (Tippfläche 44 dp) + Todo-Text, Wichtig = Balken in Ordnerfarbe,
  darunter klein der Ordnername in Ordnerfarbe (`FolderLabel`). **Interaktion auf beiden Seiten gleich:**
  Kreis = Abhaken (`CompleteFocusTodoAction` → `completeFromWidget`, danach `WidgetRefresh.all` für
  Fokus-, Listen- und Dringend-Widgets); Tippen auf Zeile oder Kopfzeile öffnet die Fokus-Seite im
  passenden Modus (`MainActivity.EXTRA_FOCUS`, `openFocus`). Leerzustände: Heute „Nichts geplant – tippen
  zum Planen“ (alles erledigt: „Alles geschafft“), Morgen „Noch nichts für morgen“ (beide öffnen die App
  im jeweiligen Modus). Fehler: ruhiger Einzeiler (`describeError`). Aktualisierung: `WidgetRefresh.all`
  nach jeder Planungs-/Abhak-Änderung (Main-/Fokus-/VoiceRecordingViewModel), `updatePeriodMillis` 30 min
  und einmal kurz nach `reset_hour` (`FocusRollover`: WorkManager-OneTimeWork, plant sich neu), damit
  „Morgen“ zu „Heute“ wird, ohne die App zu öffnen.
- **Dringend-Widget** (`widget/UrgentWidget.kt`): zeigt dringende Todos (`GET /todos/urgent`, mit
  `folder_id` nur, wenn ein Ordner gewählt ist), pro Instanz „Alle Ordner“ (Standard) oder ein
  bestimmter Ordner, Größen 4x1 und 2x2 (resizable, 4x1 = Höhe < 100 dp). Konfiguration
  (`UrgentWidgetConfigActivity`, `WidgetConfigScaffold`): Glas-Stil + Ordnerauswahl, pro
  `appWidgetId` in `WidgetSettings`, Aufräumen in `UrgentWidgetReceiver.onDeleted`. Abhaken per Kreis (`CompleteUrgentTodoAction`, wie im Listen-Widget), kein
  Bearbeiten; Tippen öffnet die App (im Ordner des Todos, `MainActivity.EXTRA_FOLDER_ID`). Hierarchie
  statt gleichförmiger Spalte: Todo-Text am größten (max. 2 Zeilen), Ordnername fett/kleiner in
  Ordnerfarbe (reicht der Kontrast zum Glas nicht, als Fläche in Ordnerfarbe mit
  schwarzer/weißer Schrift, `needsDarkText`), Deadline klein und rechtsbündig („heute“, „noch 2
  Tage“, „3 Tage überfällig“; überfällig in der Theme-Warnfarbe, sonst gedämpft). Ordnername
  links, Text eingerückt, Deadline rechts - nicht alles an einer Kante. 4x1: nur das dringendste
  Todo (+ dezent „+N“); 2x2: scrollbare Liste (bei „Alle Ordner“ Name pro Zeile, bei einem Ordner
  einmal oben als Titel). Leerzustand „Keine dringenden Todos“, Fehler als ruhiger Einzeiler
  (`describeError`, nie Host/URL). Aktualisierung: `WidgetRefresh.urgent` (→ `updateAll`) nach
  jeder Todo-Änderung (Abhaken, Neuladen nach Bearbeiten/Löschen, Sprach-Todos in App und
  `RecordActivity`) plus `updatePeriodMillis` = 30 min (Systemminimum). Bewusst kein WorkManager:
  keine neue Abhängigkeit, das Widget lädt bei jedem Update ohnehin selbst, 30 min reichen als
  Sicherheitsnetz für Änderungen außerhalb der App (z. B. Tageswechsel).
- **Später:** Heatmap/Wochenfortschritt (braucht Abschluss-Historie im Backend), „Nächster
  Termin“ (gekoppelt an das Kalender-Feature).
- **Aufnahme-Widget** (Jetpack Glance): in der Größe änderbar von 1x1 bis 2x2 (`resizeMode="horizontal|vertical"`, `minResize` 56 dp, `maxResize` 200 dp, `SizeMode.Exact`). Immer nur das Mikro-Icon, zentriert, kein Label; es wächst moderat mit (40 % der kürzeren Seite, begrenzt auf 40–64 dp), die Glasfläche füllt immer die Zelle. Abgerundetes Rechteck
  (`fillMaxSize`, wie ein System-Widget - kein Kreis/App-Icon-Look) mit mittigem
  Mikrofon-Linien-Icon auf Glas-Hintergrund. Tippen öffnet den Aufnahme-Screen.
  Gedrückthalten geht in Widgets nicht, sie kennen nur Klicks.
- **Widget-Konfiguration** (`widget/config/`): optional (`widgetFeatures="reconfigurable|
  configuration_optional"`, `android:configure`) - beim Hinzufügen erscheint kein Dialog, das
  Widget startet mit dem Standard; über „Widget lange drücken → Einstellungen“ öffnet sich
  `RecordWidgetConfigActivity`. Zwei Vorschaukarten nebeneinander („Weißes Glas“/„Schwarzes
  Glas“, dieselben Drawables und Icon-Farbe wie das echte Widget, Auswahl durch Farbfläche
  markiert), „Fertig“ speichert und aktualisiert genau dieses Widget. Das Design gilt **pro
  Widget-Instanz** (`appWidgetId`, `WidgetSettings.glassStyle(context, id)`); eine Instanz ohne
  eigenen Wert übernimmt beim ersten Laden den früheren globalen Wert (Migration), beim
  Entfernen des Widgets wird der Eintrag gelöscht. Den Aufnahme-Screen öffnet das Widget mit
  seinem Design als Intent-Extra (App-Shortcut: Standard-Design). Rahmen (`WidgetConfigScaffold`)
  und Hilfsfunktionen sind wiederverwendbar: Listen- und Dringend-Widget liefern nur eigene
  Optionen (Aufnahme: nur Design, Dringend: Design + Ordner; `GlassStylePicker` ist geteilt).
- **Glas-Stil** (gemeinsame Basis `widget/WidgetGlass.kt` + Drawables `widget_glass_white.xml`/
  `widget_glass_black.xml`, wiederverwendet von Listen- und Dringend-Widget): zwei Varianten
  „Weißes Glas“ und „Schwarzes Glas“, pro Widget-Instanz wählbar, unabhängig vom App-Theme (eigene
  Einstellung pro Instanz, siehe „Widget-Konfiguration“ - nur die Icon-Farbe kommt aus dem aktiven Theme, siehe
  unten). Einfarbige, leicht transparente Fläche (Weiß bzw. Schwarz), kein Verlauf, kein
  Glanz, kein Kanten-Effekt, kein Rand (Stroke); Eckenradius wie System-Widgets
  (`@android:dimen/system_app_widget_background_radius`). Echte Elevation/Blur sind bei
  Widgets ohnehin nicht möglich, hier aber auch nicht imitiert. Dieselben Werte nutzt die Karte
  im Aufnahme-Screen (dort zusätzlich mit weichem Schatten, siehe „Schwebender Look“ oben).
- **Mikrofon-Icon:** minimalistisches Linien-Icon (Outline, keine Füllung, gleichmäßige
  Strichstärke, runde Linienenden - Stil Lucide/Feather „mic“), mittig, ca. 35–40 % der
  kürzeren Seite (Standard 48dp, siehe `RECORD_WIDGET_ICON_SIZE` in `RecordWidget.kt`).
  Farbe aus dem aktiven Farbthema (`ThemeSettings.selectedTheme`, siehe „Farbthema“
  Abschnitt 1): die Akzentfarbe der hellen Rollen (`theme.light.accent`) auf Weißem Glas, die
  der dunklen Rollen (`theme.dark.accent`) auf Schwarzem Glas - unabhängig vom
  Hell/Dunkel-Zustand der App selbst. Das Vorschaubild in der Widget-Auswahl
  (`widget_record_preview.xml`, `ic_mic_dark.xml`) nutzt dieselben Drawables wie das echte
  Widget (Standard-Design „Weißes Glas“, feste Akzentfarbe des Standard-Themes „Arctic
  Mountains“); ein gewähltes „Schwarzes Glas“ oder ein anderes Theme kann die statische
  Vorschau nicht live nachbilden.

### Benachrichtigungen
Vier lokale Benachrichtigungen (kein Firebase, kein Push vom Pi), von der App selbst geplant
(`notifications/`, Einstellungen in `data/settings/NotificationSettings.kt`, nur lokal). Ton
freundlich, keine Schuldgefühle; Sprüche aus Pools (je 6, `NotificationPhrases`), rotierend, nie
zweimal derselbe hintereinander. Drei Kanäle: „Dringend“, „Planen“, „Zusammenfassung“.
- **Dringend morgens** (09:00) und **mittags** (13:00): `GET /todos/urgent?within_days=14`.
  Nennt das dringendste offene Todo (am längsten überfällig, dann nächste Deadline, dann wichtig;
  bei Gleichstand nicht dasselbe wie zuletzt, letzte ID gemerkt), z. B. „Denkst du noch an: „X“?
  Heute fällig.“ / „Noch 3 Tage.“ / „Seit 2 Tagen überfällig.“, ggf. „+N weitere“. Einziger Button
  „Erledigt“ (`NotificationActionReceiver`: `POST /todos/{id}/complete`, Benachrichtigung
  schließen, `WidgetRefresh.all`; Fehler: bleibt, kurzer Toast). Bewusst kein „Später“. Nichts mit
  Deadline bzw. nichts offen → keine Benachrichtigung.
- **Planen** (20:00): Frage aus dem Pool. Tippen öffnet die Fokus-Seite im Modus **Morgen**
  (`MainActivity.EXTRA_FOCUS = "tomorrow"`), Button „Aufnehmen“ die `RecordActivity` mit
  `EXTRA_PLAN = "tomorrow"` (angelegte Todos werden direkt für morgen eingeplant).
- **Morgen steht an** (21:30): erst Dringende mit Deadline ≤ morgen (`within_days=1`, inkl.
  überfällig), dann die für morgen Geplanten (`GET /todos/planned?day=tomorrow`), ohne Duplikate.
  Nur wenn für morgen nichts geplant ist, wie bisher die offenen Todos des Planungsordners
  (`GET /todos?folder_id=`); höchstens 5 Zeilen (InboxStyle), Rest „und N weitere“; nichts offen →
  nichts. Tippen öffnet die Fokus-Seite im Modus Morgen.
- **Planungsordner** (nur noch Rückfall von „Morgen steht an“, wenn nichts für morgen geplant ist):
  Standard System-Ordner, bei gelöschtem Fallback dorthin.
- **Zeitplanung:** WorkManager, je Typ ein OneTimeWork mit Verzögerung bis zur nächsten lokalen
  Uhrzeit, plant sich nach jedem Lauf neu (zwei Slots je Typ, da ein Worker sich unter seinem
  Namen nicht selbst ersetzen kann). Überlebt Neustart/App-Update, keine Exact-Alarm-Berechtigung;
  ±15 min Ungenauigkeit ok. Neu geplant beim App-Start und bei jeder Einstellungsänderung.
  Server nicht erreichbar → still (nur `Log.e`).
- **Einstellungen:** Gruppe „Benachrichtigungen“ („nur auf diesem Gerät“): je Typ Schalter +
  Uhrzeit (M3 TimePicker, 24 h), „Ordner für die Planung“. Standard alle an.
  `POST_NOTIFICATIONS` wird beim Einschalten angefragt; bei Ablehnung Dialog mit Weg in die
  Systemeinstellungen. Labor: „Benachrichtigungen jetzt testen“ sendet alle vier sofort.

### Aufnahme-Screen (Widget und App-Shortcut)
Eigene, transparente Activity (`RecordActivity`), eigener Task, nicht in den Recents
(`excludeFromRecents`, `taskAffinity=""`, `singleInstance`). Startet beim Öffnen sofort die
Aufnahme - dieselbe Aufnahme-/Korrektur-/Sende-Logik wie der Hinzufügen-Button, über ein
gemeinsames `VoiceRecordingViewModel` (keine Duplikation). Ordner ist immer „Allgemein“
(`folder_id: null`); Haiku ordnet Todos wie gewohnt über die Ordnernamen zu.

Farben: Text, Icons, Pegel und Buttons richten sich nach der Glas-Variante (Schwarzes Glas: weiß,
Akzent = `theme.dark.accent`; Weißes Glas: Rollen von `theme.light`), nicht nach dem App-Theme -
`GlassCard` setzt dafür ein eigenes `ColorScheme` und `LocalContentColor`.

Ablauf: Live-Teiltext und Pegel-Animation während der Aufnahme, Buttons „Senden“/„Abbrechen“;
Stille beendet die Aufnahme wie beim Hinzufügen-Button. Danach wie in der App:
`/voice-todos/correct` → Bestätigung (editierbar, „Erkannt: ...“-Zeile bei `changed: true`) →
`/voice-todos` → kurzes Ergebnis (z. B. „2 Todos angelegt“, skipped wird angezeigt) → schließt
sich nach ca. 2 Sekunden automatisch. Schlägt ein Request fehl, bleibt das Transkript erhalten
(„Erneut senden“, Hinweis „Ist Tailscale aktiv?“ bei Netzwerkfehlern) - der Screen schließt
sich dann nicht automatisch. Eine `question`-Rückfrage von Haiku wird (wie beim
Hinzufügen-Button) nur angezeigt, nicht interaktiv beantwortet - das Backend erzeugt sie in
v1 ohnehin nicht (siehe TODO in `voice.py`).

Design „Glass“: schwebende, abgerundete Karte unten mittig in derselben Glas-Variante
(Weiß/Schwarz) wie das auslösende Widget (Intent-Extra; App-Shortcut: Standard „Weißes Glas“), unabhängig vom App-Theme;
Hintergrund dahinter abgedunkelt, ab Android 12 zusätzlich weichgezeichnet (Window-Blur; ohne
Unterstützung oder bei ausgeschaltetem Labor-Schalter „Hintergrund weichzeichnen“ nur
Abdunkelung). Senden-Button gefüllt in der Akzentfarbe des aktiven Themes
(`MaterialTheme.colorScheme.primary`), Abbrechen nur als Umriss. Tippen neben die Karte bricht
ab, mit kurzer Rückfrage, falls schon ein Transkript da ist.

Fehlt die Mikrofon-Berechtigung, fragt der Screen sie selbst an; bei dauerhafter Ablehnung
zeigt er einen Hinweis mit Button zu den App-Einstellungen.

### App-Shortcut „Aufnahme“
Dynamischer Shortcut (`ShortcutManagerCompat`) über Gedrückthalten des App-Icons, öffnet
denselben Aufnahme-Screen. Einstellungen-Toggle „Aufnahme im App-Icon-Menü“ (Standard an)
fügt ihn hinzu bzw. entfernt ihn; beim App-Start wird der tatsächliche Shortcut-Zustand mit
dem Toggle abgeglichen (siehe „Settings/Gerät“, Abschnitt 1).

## 5. Entscheidungen

1. **Dringend-Bereich:** alle einmaligen Todos mit Deadline, nicht nur die wichtigen.
   `important` entscheidet nur noch die Sortierung innerhalb von Dringend (siehe Abschnitt 2).
   Die Schwelle (Standard 2 Tage) ist über `urgent_days` in den Server-Settings einstellbar,
   per Stepper in der App (siehe Abschnitt 4 „Einstellungen“).
2. Dringende Todos erscheinen keine Duplikate zusätzlich im normalen Abschnitt, siehe
   Abschnitt 2 „Dringend“.
3. Erledigte wiederkehrende Todos bleiben durchgestrichen am Ende ihres Unterabschnitts
   sichtbar, siehe Abschnitt 2 „Erledigte wiederkehrende Todos“.
4. **Ordner löschen:** Dialog mit „Nach Allgemein verschieben“ (Standard) oder „Löschen“, wenn
   der Ordner offene Todos hat; sonst eine einfache Rückfrage. Siehe Abschnitt 3
   (`DELETE /folders/{id}?todos=move|delete`) und Abschnitt 4 „Hub“.
5. „Allgemein“ darf umbenannt werden (vorerst) - nur `is_system` schützt vor dem Löschen.
6. Sprach-Todos werden erst nach einem Bestätigungsschritt gespeichert (optionale
   „Text vor dem Speichern prüfen“-Einstellung, siehe Abschnitt 3 `/voice-todos` und
   CONTEXT.md „Feedback vom ersten Testlauf“).
