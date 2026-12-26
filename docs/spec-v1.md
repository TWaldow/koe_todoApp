# Koe – Spezifikation v1

Nur gültige Regeln. Aufbau und Technik: [ARCHITECTURE.md](ARCHITECTURE.md). Begründungen: [CONTEXT.md](CONTEXT.md).

## 1. Datenmodell

### Profile

| Feld | Typ | Hinweis |
|---|---|---|
| id | int, PK | |
| name | text, 1–40 Zeichen, eindeutig | Anzeigename |
| token_hash | text, eindeutig | SHA-256 des Tokens; der Klartext wird nie gespeichert |
| auto_carry_over | bool | Standard `false`; Schalter „Unerledigtes automatisch übernehmen“ (siehe „Einplanen“) |
| created_at | timestamptz | |

- Jedes Gerät/jede Person hat ein Profil mit eigenen Ordnern und Todos. Alles Folgende (Ordner, Todos, Fokus, Vorschläge, Dringend, Routinen, Sprach-Kontext) gehört genau einem Profil.
- Profile entstehen nur über die Admin-CLI (`python -m app.admin`, siehe README), nie über die API. Beim Anlegen entsteht der Systemordner „Allgemein“ des Profils.

### Folder

| Feld | Typ | Hinweis |
|---|---|---|
| id | int, PK | |
| profile_id | int, FK, nicht null | Besitzer |
| name | text, nicht leer | eindeutig **je Profil** (`UNIQUE(profile_id, name)`) |
| color_slot | int 1–6 | Standard `3`; Farb-Platz im Theme, kein Hex (siehe „Farbthema, Farb-Plätze und App-Icon“) |
| color_shade | int 1–5 | Standard `1` (= Grundfarbe der Familie) |
| is_system | bool | `true` nur für „Allgemein“, nicht löschbar |
| position | int | Reihenfolge beim Durchswipen |
| created_at | timestamptz | |

- Jedes Profil hat sein eigenes „Allgemein“ (beim Anlegen des Profils erzeugt); es darf umbenannt werden.
- **Routinen sind kein Ordner**, sondern eine Ansicht: alle Todos mit `recurrence ≠ none`, ordnerübergreifend.

### Todo

| Feld | Typ | Hinweis |
|---|---|---|
| id | int, PK | |
| profile_id | int, FK, nicht null | Besitzer |
| text | text, nicht leer | |
| folder_id | int, FK, nicht null | Standard: Allgemein des Profils; der Ordner gehört zum selben Profil (sonst `404`) |
| important | bool | Standard `false` |
| recurrence | `none` / `daily` / `weekly` / `monthly` | Standard `none` |
| recurrence_anchor | date, nullable | Pflicht bei `recurrence ≠ none`; bestimmt bei weekly den Wochentag, bei monthly den Tag im Monat |
| due_type | `deadline` / `fixed`, nullable | |
| due_date | date, nullable | |
| due_time | time, nullable | nur `fixed`, erst mit Kalender-Feature |
| planned_for | date, nullable | Fokus-Ansicht: Tag, für den das Todo eingeplant ist |
| carried_since | date, nullable | ursprünglicher Plantag, an dem das Todo zum ersten Mal automatisch übernommen wurde (nur mit `auto_carry_over`) |
| completed_at | timestamptz, nullable | |
| created_at, updated_at | timestamptz | |

Regeln:
- `due_type` und `due_date` sind beide gesetzt oder beide null.
- Wiederkehrende Todos haben keine Deadline.
- `fixed` (Termin) wird nicht gespeichert (siehe Kalender-Stub).
- Ändert sich `recurrence`, wird `recurrence_anchor` auf heute gesetzt.
- `planned_for` gibt es nur bei `recurrence = none`; wird ein Todo wiederkehrend, wird es geleert.

### Completion (Erledigt-Historie)
Eine Zeile je Erledigung, Grundlage der Heatmap. `completed_at` am Todo taugt dafür nicht (bei Routinen pro Periode überschrieben, bei „uncomplete“ geleert).

| Feld | Typ | Hinweis |
|---|---|---|
| id | int | |
| profile_id | FK `profiles`, NOT NULL | |
| todo_id | FK `todos`, nullable | `ON DELETE SET NULL`: die Historie bleibt, wenn das Todo gelöscht wird |
| completed_at | timestamptz | |
| day | date | logischer Tag (`reset_hour`, Zeitzone) zum Zeitpunkt des Abhakens |

Index auf `(profile_id, day)`.

### Settings

**Server** (eine Zeile, für alle Profile gemeinsam; Einstellungen pro Profil sind geplant):

| Feld | Standard | Hinweis |
|---|---|---|
| `timezone` | – | IANA-Name (z. B. `Europe/Berlin`); kommt automatisch vom Gerät |
| `reset_hour` | 4 | Tagesbeginn (0–23) |
| `urgent_days` | 2 | Schwelle für „Dringend“ (0–14) |

Zeitzone: Beim App-Start und beim Öffnen der Einstellungen liest die App `GET /settings` und gleicht per `PATCH /settings` an, wenn sie von der Gerätezone abweicht. Fehler beim App-Start bleiben still.

**Gerät** (nur lokal):

| Einstellung | Standard | Speicher |
|---|---|---|
| Profil-Code (Token) und Profilname | – | DataStore, nicht im Backup |
| Darstellung Hell / Dunkel (kein „System“) | Hell | DataStore |
| Farbthema | Arctic Mountains | DataStore |
| „App-Icon an Theme anpassen“ | aus | DataStore |
| „Text vor dem Speichern prüfen“ | aus | SharedPreferences |
| „Aufnahme im App-Icon-Menü“ | an | SharedPreferences |
| Widget-Design Weißes/Schwarzes Glas | Weiß | je Widget-Instanz |
| Benachrichtigungen (Schalter, Uhrzeit, Planungsordner) | alle an | SharedPreferences |
| Labor: „Hintergrund weichzeichnen“ (Aufnahme-Screen) | an | SharedPreferences |

### Farbthema, Farb-Plätze und App-Icon

- Ein Thema besteht aus Name, **6 Farb-Plätzen** (je eine Farbfamilie), Bild, Name in Landessprache und je einer Rollen-Zuordnung für Hell und Dunkel. Screens nutzen nur `MaterialTheme.colorScheme`.
- **Farb-Plätze:** Eine Ordnerfarbe ist **Platz 1–6 + Stufe 1–5** (`color_slot`, `color_shade`); das Backend speichert nur diese Zahlen, nie Hex-Werte. Die App löst sie über das aktive Theme auf (Platz → Familie des Themes → Stufe), beim Themewechsel wechseln die Ordnerfarben automatisch mit. Platz 6 ist immer die Heatmap-Farbe des Themes. Standard für neue Ordner (auch per Sprache) und „Allgemein“: Platz 3, Stufe 1. Die Ordnerfarb-Auswahl zeigt die 6 Plätze des aktiven Themes.
- **Stufen:** Jede Familie hat 5 Stufen im gleichen Farbton; Stufe 1 ist die Grundfarbe, dann gleichmäßig heller und blasser. Bei sehr hellen Grundfarben (Helligkeit ab 0,8) umgekehrt gleichmäßig dunkler und satter.
- Familien sind interne Namen; eine Familie kann von mehreren Themes genutzt werden (Fjord, Aurora und Glut sind je EINE Familie).

| Platz | Arctic Mountains | Polar Skies | Volcanic Glow |
|---|---|---|---|
| 1 | Polarnacht `#0B2E6B` | Polarnacht-Türkis `#063B3A` | Basalt `#2B1B1E` |
| 2 | Fjord `#1E5FD1` | Fichte `#1F5C4F` | Lava `#8E1F2B` |
| 3 | Gletscher `#3B8BF0` | Aurora `#14B8A6` | Glut `#E5484D` |
| 4 | Himmel `#7CB8F7` | Flechte `#5FD3A6` | Magma `#F07A5A` |
| 5 | Schnee `#CFE6FF` | Schimmer `#B8F5D8` | Asche `#EBD9D4` |
| 6 (Heatmap) | Aurora `#14B8A6` | Glut `#E5484D` | Fjord `#1E5FD1` |
| Akzent hell / dunkel | `#1E5FD1` / `#6FA8F5` | `#0F8F80` / `#3CCFB9` | `#B23A48` / `#F07A84` |
| Bild, Label | 北極の山々 | 極地の空 | 火山の輝き |

- Hintergrund- und Text-Rollen (Hintergrund, Flächen, `surfaceVariant`, Text, leere Heatmap-Zelle) sind in allen drei Themes gleich.
- **Kontrast:** Die Text-/Icon-Farbe auf einer Ordnerfarbe bestimmt eine Helligkeitsberechnung (`needsDarkText`). Farben werden nie gesperrt.
- Warnfarbe „überfällig“: Arctic Mountains und Polar Skies `#F0A04B` (Bernstein), als Text auf hellem Grund `#B85C1E`; Volcanic Glow Gelb `#E8C547`, auf hellem Grund `#8A6D0B`. Fehlerfarbe in Volcanic Glow ein Orange-Rot, damit sie vom Akzent unterscheidbar bleibt. *Stand Code: „seit X Tagen überfällig“ ist noch Rot (siehe [PLAN.md](PLAN.md)).*
- Hintergründe: Dark `#12161C`, Flächen/Zeilen `#1A2029`; Light `#F4F8FC`.
- **App-Icon je Theme (optional):** Jedes Theme hat ein Launcher-Icon (gleicher Vordergrund, Hintergrund = abgedunkeltes Theme-Bild, adaptiv mit Monochrome-Ebene). Umschaltung per `activity-alias` im Manifest, genau einer ist aktiv. Schalter „App-Icon an Theme anpassen“ (Standard aus); bei aus immer das Arctic-Icon. Umgeschaltet wird erst, wenn die App in den Hintergrund geht; Fehler werden abgefangen. Intents, Widgets, Benachrichtigungen und Kachel adressieren `MainActivity` direkt und funktionieren mit jedem Alias; der App-Shortcut „Aufnahme“ bleibt erhalten.

## 2. Logik

### Logischer Tag
Ein Tag beginnt um `reset_hour` Ortszeit. 02:30 Uhr gehört noch zum Vortag. Das Backend rechnet alle Tageswerte; die App rechnet nie selbst.

### Erledigt
Nichts wird zurückgesetzt. `is_done` wird beim Lesen aus `completed_at` berechnet.

| Typ | Periodenbeginn | `is_done` |
|---|---|---|
| daily | heutiger logischer Tag, `reset_hour` | `completed_at ≥ Periodenbeginn` |
| weekly | letzter Tag ≤ heute, dessen Abstand zum Anker durch 7 teilbar ist | `completed_at ≥ Periodenbeginn` |
| monthly | letzter Tag ≤ heute mit dem Tag-im-Monat des Ankers (fehlt er, zählt der Monatsletzte) | `completed_at ≥ Periodenbeginn` |
| einmalig | – | `completed_at ≠ null` |

- Beginnt eine neue Periode, ist `completed_at` zu alt und das Todo wieder offen.
- `complete` legt zusätzlich eine `completions`-Zeile an (in derselben Transaktion; ein schon erledigtes Todo erneut abzuhaken zählt nicht doppelt). `uncomplete` löscht die jüngste Zeile dieses Todos im aktuellen logischen Tag, falls es eine gibt.
- **Einmalige** bleiben sichtbar, solange sie offen sind oder heute (logischer Tag) erledigt wurden (durchgestrichen). Danach ausgeblendet, nicht gelöscht.
- **Wiederkehrende, erledigte** bleiben durchgestrichen am Ende ihres Unterabschnitts (Täglich/Wöchentlich/Monatlich) sichtbar und rutschen nach vorn, wenn die Periode neu beginnt.

### Dringend
- Einmalig, `due_type = deadline`, nicht erledigt. `important` spielt keine Rolle.
- Tage bis Fälligkeit ≤ `urgent_days` (negativ = überfällig).
- Sortierung: `due_date` aufsteigend (am längsten Überfälliges oben), dann wichtig vor nicht wichtig.
- Anzeige: „noch 2 Tage“, „heute fällig“, „seit 3 Tagen überfällig“.
- Dringende erscheinen nicht zusätzlich unter „Einmalig“ (`GET /todos` schließt sie dort aus).

### Sortierung in einem Bereich
Gilt für Wiederkehrend (je Unterabschnitt) und Einmalig:
1. Wichtige vor nicht wichtigen.
2. Mit Deadline zuerst, nächste Fälligkeit zuerst (ohne Deadline ans Ende der Gruppe).
3. Rest nach `created_at` aufsteigend.
4. Erledigte am Ende des (Unter-)Abschnitts, intern gleich sortiert.

Einzige Quelle ist `GET /todos` (auch `view=routine`); die App übernimmt die Reihenfolge.

### Einplanen (Fokus-Ansicht)
- Ein einmaliges Todo ist **heute, morgen oder gar nicht** eingeplant (`planned_for`). Neues Einplanen überschreibt.
- **Nicht Geschafftes:** `planned_for` < heute und offen gilt als nicht geplant (beim Lesen berechnet, `planned_for = null`) und wird wieder Vorschlag.
- **Automatisch übernehmen** (Profil-Schalter `auto_carry_over`, Standard aus): Ist er an, setzt das Backend bei jedem Abruf (kein Cron, eine idempotente Hilfsfunktion in derselben Transaktion) alle offenen einmaligen Todos des Profils mit `planned_for` < heute auf `planned_for = heute`. `carried_since` bekommt beim ersten Übernehmen den ursprünglichen Plantag und bleibt bei weiteren Übernahmen erhalten; es wird geleert, wenn das Todo erledigt, aus Heute entfernt oder manuell neu eingeplant wird. `TodoRead.carried_since` und `carried_days` (Tage seit `carried_since`) sind nur bei geplanten, offenen, übernommenen Todos gesetzt. Die App zeigt in Heute und im Fokus-Widget „von gestern“ (1 Tag) bzw. „seit N Tagen“. Ist der Schalter aus, gilt unverändert die Regel „Nicht Geschafftes“.
- `TodoRead.planned_day` (`"today" | "tomorrow" | null`) ist das berechnete Feld für die App.
- Routinen werden nie eingeplant (`422`).
- **Grundregel:** Was für heute geplant ist, gehört zu Heute. In der Morgen-Ansicht steht es nur im Abschnitt „Schon für heute geplant“, nicht in Vorschlägen und nicht in „Alle offenen“.
- **Übernommen** (`carried_over`): `planned_for` < heute und offen, auch ohne Deadline. Nur in `/todos/suggestions` ausgewertet.

## 3. API

Alle Endpunkte außer `/health` verlangen `Authorization: Bearer <Profil-Token>`. Das Backend hasht den Token (SHA-256), sucht das Profil und liefert sonst `401`. Jeder Zugriff auf Ordner, Todos, Sprache und die Listen (Fokus, Vorschläge, Dringend, Routinen, „Alle offenen“) gilt nur dem eigenen Profil; fremde Ordner und Todos verhalten sich wie nicht vorhanden (`404`). Todo-Antworten enthalten berechnete Felder: `is_done`, `days_until_due`, `planned_day`, `carried_over`, `carried_days`.

| Methode | Pfad | Zweck |
|---|---|---|
| GET | `/health` | Lebenszeichen und Version (ohne Token) |
| GET | `/profiles/me` | das Profil zum Token `{id, name, auto_carry_over}`; `401` bei unbekanntem Token. Kein Endpunkt legt Profile an |
| PATCH | `/profiles/me` | `{auto_carry_over: bool}`: Schalter „Unerledigtes automatisch übernehmen“ setzen; Antwort wie `GET` |
| GET | `/folders` | alle Ordner, nach `position` |
| PUT | `/folders/order` | Reihenfolge setzen `{folder_ids: [..]}`: genau alle Ordner des Profils, jeder einmal, sonst `422`; `position` = Index, eine Transaktion; Antwort wie `GET /folders` |
| POST | `/folders` | anlegen `{name, color_slot, color_shade}` |
| PATCH | `/folders/{id}` | Name, Farbe, Position ändern |
| DELETE | `/folders/{id}?todos=move\|delete` | löschen; Standard `move` (Todos nach Allgemein); `409` bei Allgemein |
| GET | `/todos?folder_id={id}` | sichtbare Todos eines Ordners |
| GET | `/todos?view=routine` | alle wiederkehrenden Todos |
| GET | `/todos/urgent` | Dringend-Bereich; optional `folder_id` und `within_days` (0–14, ersetzt `urgent_days` nur für diese Anfrage) |
| GET | `/todos/planned?day=today\|tomorrow` | eingeplante einmalige Todos des Tages; offene zuerst; bei `today` dahinter die heute erledigten |
| GET | `/todos/suggestions` | Vorschläge für Morgen, max. 10: zuerst Übernommene, dann offene einmalige Todos mit Deadline in den nächsten 7 Tagen (inkl. überfällig). Je Gruppe: dringend+wichtig → dringend → wichtig → normal, danach `due_date`. Ohne die für heute Geplanten |
| GET | `/todos/open` | alle offenen einmaligen Todos aller Ordner, nach Ordner-`position`; ohne die für heute Geplanten |
| POST | `/todos` | manuell anlegen |
| PATCH | `/todos/{id}` | bearbeiten |
| DELETE | `/todos/{id}` | löschen |
| POST | `/todos/{id}/plan` | `{"day": "today" \| "tomorrow" \| null}`; `422` bei wiederkehrenden |
| POST | `/todos/{id}/complete` | abhaken (`completed_at = now`, dazu eine Zeile in `completions`) |
| POST | `/todos/{id}/uncomplete` | Haken entfernen (jüngste Erledigung des heutigen logischen Tags aus `completions` löschen) |
| GET | `/stats/completions?days=91` | Erledigungen je logischem Tag, `[{day, count}]` nur für Tage mit `count > 0`, eigenes Profil, bis einschließlich heute; `days` 1–366 |
| POST | `/voice-todos` | Transkript → Todos |
| POST | `/voice-todos/correct` | Spracherkennungsfehler korrigieren |
| GET / PATCH | `/settings` | Server-Settings lesen / ändern (Teil-Update) |
| POST | `/calendar/events` | Stub, `501` |

### `/voice-todos`

Request: `{ "text": "...", "folder_id": 3, "answer": null, "plan": null }`
- `plan` (`"today"` | `"tomorrow"`, optional): angelegte einmalige Todos werden direkt eingeplant.
- `folder_id` ist der aktuelle Ordner; `null` (Widget/Shortcut) bedeutet „Allgemein“.

Response: `{ "created": [Todo], "skipped": [{text, reason}], "created_folders": [Folder], "question": null }`
- Die App schickt Text, kein Audio (Spracherkennung läuft auf dem Gerät).
- Erkannte Termine (`fixed`) werden nicht still verworfen, sondern unter `skipped` (`fixed_not_supported`) gezeigt.
- **Rückfrage (`question`) ist noch nicht umgesetzt:** Das Backend setzt sie nie. Vorgesehen: Ist Haiku unsicher, kommt `question` zurück, nichts wird gespeichert, die App schickt `text` + `answer` erneut.

Haiku bekommt: Transkript, heutiges Datum mit Wochentag und Zeitzone, Ordnernamen und aktuellen Ordner (nur aus dem eigenen Profil; neu per Sprache angelegte Ordner gehören ebenfalls dem eigenen Profil). Antwort nur als JSON-Liste mit `text, folder, new_folder, important, recurrence, due_type, due_date`.

**Ordner per Sprache:**
- `new_folder: true` nur, wenn das Transkript einen Zielordner **ausdrücklich** nennt, der nicht in der Liste steht („in Ordner Z“, „neuer Ordner Z für …“). Nennt es keinen, bleibt `folder` der aktuelle Ordner; Haiku rät nie.
- Backend: `new_folder: true` + unbekannter nichtleerer Name → Ordner anlegen (`steel`/1, ans Ende), Todos landen darin. Unbekannter Ordner ohne `new_folder` → aktueller Ordner, sonst System-Ordner.

### `/voice-todos/correct`

Läuft vor der Bestätigung, immer, ohne Einstellung. Request `{ "text": "...", "folder_id": 3 }`, Response `{ "corrected_text": "...", "changed": true }`. Speichert nichts.
- Haiku bekommt Transkript, aktuellen Ordner, alle Ordnernamen und die Texte der zuletzt angelegten Todos (bis 50, ohne Duplikate, ~2000 Zeichen).
- Korrigiert nur lautlich falsche Wörter, vor allem Titel und Eigennamen. Keine Umformulierung, nichts hinzufügen, Unsicheres bleibt.
- Fehler (API-Fehler, kein JSON, Timeout ~8 s): `200` mit Originaltext und `changed: false`. Gesagtes geht nie verloren.
- Logging: Dauer und `changed` auf INFO, Texte nur auf DEBUG.

### Fehler in der App
- Bei fehlgeschlagenem Senden bleibt das Transkript erhalten („Erneut senden“; bei Netzfehlern Hinweis „Ist Tailscale aktiv?“).
- App-weit bildet eine zentrale Funktion Exceptions/HTTP-Status auf feste Texte ab (nie Hostname, URL, IP oder rohe Meldung; Details nur im Log).
- Kann beim ersten Laden nichts geladen werden, zeigt der Hauptscreen einen ruhigen Fehlerzustand mit „Erneut versuchen“ (und „Tailscale öffnen“, falls installiert). Kapsel und Hub bleiben erreichbar.
- `401` im Betrieb (Token unbekannt, z. B. nach `rotate-token`): die App löscht den gespeicherten Token, zeigt einen Hinweis und kehrt zum Einstieg zurück.
- Bei zurückkehrender Verbindung (auch VPN) lädt die App einmal neu, nur im Vordergrund und im Fehlerzustand.

## 4. UI

### Hauptscreen
Der Pager hat eine Seite mehr als Ordner: Seite 0 ist die Fokus-Ansicht, danach die Ordner. Der Start liegt auf dem ersten Ordner.

**Kapsel (Kopfzeile)**
- Hintergrund in Ordnerfarbe, edge-to-edge bis unter die Statusleiste; Status- und Navigationsleisten-Icons passen sich per Helligkeit an.
- Inhalt: Ordnername groß, Punkte-Indikator (Fokus-Seite als kleiner Stern vorn), dezenter Griff (⌄).
- Beim Wischen blenden Farbe und Punkte fließend mit dem Fortschritt.
- Auf der Fokus-Seite neutral (`surfaceVariant`) mit „Heute“ bzw. „Morgen“; Gedrückthalten tut dort nichts.
- Ohne geladene Ordner (Erstladen, Fehler, offline): neutrale Kapsel „Koe“; Tippen/Ziehen öffnet den Hub.
- **Gesten** (ein gemeinsamer Pointer-Event-Loop, gegenseitig ausschließend):

| Geste | Wirkung |
|---|---|
| Horizontal wischen | Ordner wechseln (Pager unter der Kapsel) |
| Tippen oder nach unten ziehen | Hub öffnen |
| Gedrückt halten (ohne Pull) | aktuellen Ordner bearbeiten (Name, Farbe) |
| alles andere | nichts |

**Look:** Kapsel mit abgerundetem Unterrand und weichem Schatten (im Dark Mode hell/dezent), Liste direkt auf dem Theme-Hintergrund, nirgends Rahmenlinien.

**Liste:** Bereiche Dringend (nur wenn nicht leer), Wiederkehrend (Täglich, Wöchentlich, Monatlich), Einmalig.
- **Zeile:** Checkbox, Text, ggf. Deadline-Hinweis; schwebt mit dezentem Schatten. Hintergrund Off-White (hell) bzw. `#1A2029` (dunkel).
- **Wichtig:** schmaler Balken in Ordnerfarbe links neben der Checkbox. Ausnahme Dringend: wichtige Zeilen sind dort voll in Ordnerfarbe, nicht wichtige normal.
- **Deadline-Hinweis:** „überfällig“ in Warnfarbe (Stand Code: Rot, siehe oben), „noch X Tage“/„heute fällig“ in normaler Textfarbe.
- **Tippen:** abhaken bzw. Haken entfernen (Optimistic Update, Positionswechsel animiert, Checkbox morpht mit leichter Haptik). Fehler → kurze Snackbar, alter Zustand bleibt.
- **Gedrückt halten:** Bearbeiten-Formular (Löschen darin, mit Rückfrage).
- Kein Snackbar-Rückgängig; Rückgängig = erneut antippen.
- Pull-to-Refresh lädt neu, die alte Liste bleibt dabei sichtbar. Die Liste ist immer scrollbar (auch leer oder kurz).
- Ordnerwechsel: bereits geladene Ordner erscheinen ohne Ladeanzeige (Cache); ein Ladekreis erst nach 300 ms.

### Fokus-Ansicht „Heute | Morgen“
Ruhige Ansicht, kein Ordner. Umschalter „Heute | Morgen“ (Standard Heute).

**Heatmap:** direkt unter dem Umschalter, in beiden Modi. Die letzten 13 Wochen als Spalten (Montag oben, Sonntag unten, heutige Woche rechts, Zukunftstage unsichtbar), Monatskürzel über den Spalten, in denen ein Monat beginnt. Stufen nach Erledigungen am Tag: 0 leer (neutraler Ton), 1–2 / 3–4 / 5 / 6+ in vier Stufen einer Theme-Farbe (Rollen `heatmapEmpty` und `heatmapFamily` im Theme; Arctic: `aurora`, Hell und Dunkel gleich). Stufe 4 ist die Grundfarbe, Stufe 1–3 mischen sie mit dem Theme-Hintergrund zu ca. 30 / 55 / 78 % Deckkraft (hell: heller, dunkel: dunkler). Darunter rechtsbündig die Legende „Weniger ▢▢▢▢▢ Mehr“. Links neben dem Raster stehen kleine, gedämpfte Wochentagskürzel „Di“, „Do“, „Sa“ in Zeile 2, 4 und 6. Darunter „N erledigt in 3 Monaten“; Tippen auf eine Zelle zeigt kurz „<Anzahl> erledigt am <Datum>“.

**Heute**
- Oben eingeklappt „Routinen (N offen)“ (normal abhakbar).
- Liste der für heute geplanten Todos: Tippen hakt ab, Erledigte rutschen durchgestrichen ans Ende. Zur Seite wischen = „Aus Heute entfernen“ (Snackbar „Rückgängig“).
- „+ Aus Ordnern hinzufügen“ öffnet ein Sheet „Alle offenen“, nach Ordner gruppiert und einklappbar; Tippen plant ein bzw. aus (für morgen Geplante: Hinweis „für morgen geplant“).
- Leer: „Noch nichts für heute geplant“ + Knopf „Planen“.

**Morgen (Planungsmodus)**
- Einplanen ist kein Erledigen: Zeilen in „Vorschläge“, „Alle offenen“ und „Schon für heute geplant“ tragen einen neutralen Plus-Kreis (kein Häkchen, kein Durchstreichen). Antippen plant für morgen ein (`plan tomorrow`): Die Zeile verschwindet aus ihrer Liste und erscheint oben in „Für morgen geplant“ (ruhige Platzierungs-Animation). Dort hat jedes Todo die normale Abhak-Checkbox (erledigt es); Entfernen per Wischen = „Aus Morgen entfernen“ (Snackbar „Rückgängig“).
- Oben blass: „Routinen laufen morgen automatisch weiter“.
- Abschnitte: „Für morgen geplant (N)“ · „Vorschläge“ (`/todos/suggestions`, Übernommene mit „gestern geplant“ zuerst) · „Alle offenen“ (`/todos/open` ohne die für morgen Geplanten, nach Ordner, einklappbar, standardmäßig zu) · „Schon für heute geplant (N)“ (einklappbar, standardmäßig zu; nur offene aus `/todos/planned?day=today`; Antippen plant sie für morgen ein und überschreibt heute, Hinweis „von heute verschoben“).
- **Sanfte Grenze:** Beim 6. gewählten Todo fragt einmal pro Planungsabend (Tag mit 4-Uhr-Wechsel, nur im Speicher) „Das ist schon viel für einen Tag – sicher?“. Keine Suche (bewusst).

**Aufnahme und Bearbeiten:** Auf der Fokus-Seite plant der Hinzufügen-Button direkt für den aktiven Modus ein (Sprache: `plan` an `/voice-todos`, Ordner per Haiku, sonst System-Ordner; manuell: Formular startet mit System-Ordner, danach `POST …/plan`). Das Bearbeiten-Formular hat für einmalige Todos „Einplanen: – | Heute | Morgen“.

### Hinzufügen-Button (unten rechts, rund, schwebend)
- **Tippen:** manuelles Formular.
- **Gedrückt halten:** Aufnahme, Loslassen sendet. Der Button morpht zur gestreckten Form (56 → 84 dp) mit welligem Rand, dessen Amplitude dem Pegel folgt.
- **Aufnahme-Regel (überall gleich, auch Aufnahme-Screen):** Eine Aufnahme sammelt alles Gesagte, bis der Nutzer Senden oder Abbrechen wählt (beim gehaltenen Button: loslässt oder verwirft). Stille beendet sie nie und löscht nie Text; die Erkennung startet bei Pausen automatisch neu und hängt neuen Text an. Bei einem echten Fehler (Mikrofon belegt, Berechtigung, Erkennung dauerhaft defekt) bleibt der bisherige Text stehen, mit Hinweis; Senden bleibt möglich.
- **Nach links wischen = verwerfen:** Mülleimer-Ziel links (ca. ⅔ des Wegs); am Ziel wird es rot und größer (Haptik), Loslassen verwirft (Button wird eingesaugt). Zurückschieben = weiter aufnehmen.
- **Hochschieben = fixieren:** Der Button folgt dem Finger bis zur Lock-Schwelle und teilt sich federnd in zwei Kreise: Senden (gefüllt in Ordnerfarbe, Haken je nach Kontrast) und Abbrechen (Umriss, X). Danach wieder ein Button. Hoch und links schließen sich aus: Die erste klare Richtung gilt.
- **Live-Text-Blase** hängt am Button und wandert mit.
- Nach Loslassen zeigt eine Blase kurz „Korrigiere …“, während `/voice-todos/correct` läuft. Danach der Bestätigungsschritt (Text editierbar; bei `changed` eine Zeile „Erkannt: …“ mit Button, den Originaltext zu übernehmen), dann `/voice-todos`.

### Motion
- Nur bei Zustandswechseln; die Liste bleibt ruhig, kein Bounce beim Ordnerwechsel.
- Zentrale Helfer in `ui/common/Motion.kt`. Ist „Animationen entfernen“ im System aktiv, werden Springs zu kurzen Fades (100 ms) und der Wellen-Rand zum statischen Kreis.
- Ladeanzeige: eigene `KoeLoadingIndicator` (drehende, morphende Form) während Korrektur und Senden.

### Hub
Wächst aus der Kapsel (Spring, bei „Animationen entfernen“ nur Fade); ein Scrim dimmt den Rest und schließt bei Tippen. Inhalt von oben:
1. Chip „Heute“ (neutral, Stern): öffnet die Fokus-Seite.
2. **Ordner** als Chips in Ordnerfarbe, aktueller mit Haken. Tippen wechselt und schließt; langes Drücken bearbeitet; „+“ legt einen Ordner an (`steel`/1); „Bearbeiten ›“ öffnet die Ordnerverwaltung (Reihenfolge, Umbenennen, Farbe, Löschen).
3. „Einstellungen ›“.

Ordner löschen: Hat der Ordner offene Todos, fragt ein Dialog „Nach Allgemein verschieben“ (Standard) / „Löschen“ / „Abbrechen“ (`?todos=move|delete`), sonst eine einfache Rückfrage.
Ohne Ordner (Fehler/offline) zeigt der Hub nur den Fehlerhinweis mit „Erneut versuchen“ (und „Tailscale öffnen“) sowie „Einstellungen ›“.
Schließen: nach unten wischen, außerhalb tippen, System-Zurück (inkl. Predictive Back) oder erneut auf die Kapsel. Schnelles Mehrfachtippen navigiert nie doppelt (Debounce).

### Einstieg (Profil-Code)
Ist auf dem Gerät kein Token gespeichert, zeigt die App statt der Oberfläche einen einfachen Screen „Profil-Code eingeben“ (Eingabefeld + „Bestätigen“). Geprüft wird per `GET /profiles/me`: bei Erfolg werden Token und Profilname im DataStore gespeichert und die App startet neu in den Hauptscreen; bei `401` erscheint „Profil-Code ungültig“, bei Netzfehlern der übliche Hinweis. Den Token vergibt der Admin (README).

### Einstellungen
Kollabierende Titelleiste, Zurück-Pfeil, edge-to-edge. Zeilen mit einem Icon, Titel, Untertitel nur wenn nötig, keine Entwicklersprache. **Unterseiten:** Eine Zeile mit Titel, kurzer Zusammenfassung des Werts und Chevron öffnet eine Unterseite (gleiche Kopfzeile, Zurück-Pfeil oder Back-Geste); so bleibt die Hauptseite kurz. Gruppen:
1. **Aussehen:** Farbthema als horizontale Kartengalerie (Foto, Name in Landessprache, Haken); Schalter „App-Icon an Theme anpassen“ (Hinweis: manche Launcher entfernen das Icon dabei vom Homescreen); „Hell | Dunkel“; Zeile „Heatmap ›“ (Unterseite).
2. **Aufnahme:** „Text vor dem Speichern prüfen“, „Aufnahme im App-Icon-Menü“.
3. **Tag & Fristen** („auf dem Server“): „Dringend ab N Tagen“ (−/+, 0–14, Live-Vorschau mit Datum); „Neuer Tag beginnt um“ (Stundenauswahl 0–23); „Zeitzone“ nur als Anzeige („Europe/Berlin (automatisch)“). dazu der Schalter „Unerledigtes automatisch übernehmen“ (kurze Erklärung, liest und schreibt `/profiles/me`). Änderungen gelten sofort (Stepper nach kurzer Ruhe, ein Request) und werden bei Fehler zurückgesetzt, Meldung per Snackbar.
4. **Benachrichtigungen ›** („nur auf diesem Gerät“, Unterseite; Zusammenfassung z. B. „4 aktiv · 9:00, 13:00, 20:00, 21:30“): je Typ Schalter + Uhrzeit (24 h), „Ordner für die Planung“. `POST_NOTIFICATIONS` wird beim Einschalten angefragt; bei Ablehnung ein Dialog mit Weg in die Systemeinstellungen.
5. **Widgets:** „Kachel zum Quick Panel hinzufügen“ (`requestAddTileService`; bei Ablehnung oder Fehler ein Hinweis zum manuellen Hinzufügen). „Widget hinzufügen ›“ öffnet ein Sheet (Aufnahme, Dringend, Liste, Heute) und ruft `requestPinAppWidget()` auf; ohne Launcher-Unterstützung ein Hinweis zum manuellen Hinzufügen.
6. **Verbindung & Info:** „Profil: <Name>“ (in Dev mit „DEV“-Badge) und „Profil wechseln“ (Rückfrage; löscht den Token auf dem Gerät und führt zurück zum Einstieg). „Server“ (`GET /health`): „Erreichbar“ oder „Nicht erreichbar – Tailscale aktiv?“, Tippen prüft erneut, kein Hostname. „Version“: „App X · Server Y“ (alter Server ohne Versionsfeld: nur App).
7. **Labor** (versteckt): 7× auf die Versionszeile tippen (Pause > 2 s setzt zurück). Enthält „Hintergrund weichzeichnen“, „Benachrichtigungen jetzt testen“ (sendet alle vier sofort) und „Labor ausblenden“; in Debug-Builds den Debug-Hinweis.

**Unterseite „Heatmap“** (nur auf diesem Gerät, kein Backend): Schalter „Heatmap anzeigen“ (Standard an, blendet sie auf der Fokus-Seite aus); darüber/darunter eine Legende mit den fünf Farbfeldern (leer + vier Stufen) und den Bereichen (z. B. „0 · 1–2 · 3–4 · 5 · 6+“), die sich live ändert; vier Stepper „Schwach ab“, „Mittel ab“, „Stark ab“, „Voll ab“ (Erledigungen pro Tag, Standard 1 / 3 / 5 / 6, streng aufsteigend, 1–50: Nachbarwerte werden mitgeschoben, an der Grenze ist der Knopf gesperrt); „Zurücksetzen“. Die Fokus-Seite nutzt die Werte sofort.

### Widgets
Gemeinsam: Jede Info erscheint nur in einem Widget, keine Routinen-Ansicht, Glas-Stil und Konfiguration pro Instanz. Aktualisierung nach jeder Änderung in der App sowie alle 30 min. Fehler als ruhiger Einzeiler (nie Host/URL). Ohne gespeicherten Profil-Code zeigen alle Widgets „In Koe anmelden“; Tippen öffnet die App (Einstieg).

| Widget | Größe | Inhalt und Verhalten |
|---|---|---|
| **Aufnahme** | 1×1 bis 2×2, resizable | Mikrofon-Linien-Icon zentriert (40 % der kürzeren Seite, 40–64 dp), Glasfläche füllt die Zelle. Tippen öffnet den Aufnahme-Screen (Widgets kennen kein Gedrückthalten). |
| **Liste** | 3×2 bis 4×4 | Offene Todos eines Ordners ohne Dringende. Kopf „‹ Ordnername ›“ wechselt den Ordner (rundum). Zwei Seiten „Einmalig“ / „Wiederkehrend“ per Chevron unten mittig. Zeile: Abhak-Kreis + Text, Wichtig = Balken. Abhaken blendet sofort aus, bei Fehler kommt das Todo zurück. Tippen auf den Text öffnet die App im Ordner. Leer: „Nichts offen“. Konfiguration: Glas-Stil + Startordner. |
| **Dringend** | 4×1 und 2×2 | `GET /todos/urgent`, pro Instanz „Alle Ordner“ oder ein Ordner. Überschrift „Dringend“ in der Warnfarbe des Themes (4×1: in der Ordnerzeile, 2×2: oben, bei gewähltem Ordner mit dessen Namen). Zeile: Text (max. 2 Zeilen, große Schrift, fett), Ordnername in Ordnerfarbe, Deadline rechts („heute“, „noch 2 Tage“, „3 Tage überfällig“, überfällig in Warnfarbe). 4×1: dringendstes Todo + „+N“; 2×2: scrollbare Liste. Abhaken per Kreis. Tippen öffnet die App im Ordner des Todos. Leer: „Keine dringenden Todos“. |
| **Heute \| Morgen** | 3×2 bis 4×4 | Eingeplante, **offene einmalige** Todos (`/todos/planned`), keine Routinen/Vorschläge. Kopf: „Heute“/„Morgen“ + Datum des logischen Tages; bei Heute „2 von 5“. Umschalten per Chevron (Seite pro Instanz gemerkt). Zeile wie im Listen-Widget, dazu Ordnername klein in Ordnerfarbe. Kreis = abhaken; Tippen auf Zeile oder Kopf öffnet die Fokus-Seite im passenden Modus. Leer: Heute „Nichts geplant – tippen zum Planen“ (alles erledigt: „Alles geschafft“), Morgen „Noch nichts für morgen“. Kurz nach `reset_hour` wechselt „Morgen“ von selbst zu „Heute“. |
| **Heatmap** | 2×2, in der Breite ziehbar bis 4×2 (und darüber) | Dieselbe Erledigt-Heatmap wie auf der Fokus-Seite (Montag oben, heutige Woche rechts, Zukunftstage leer) mit den Farben des aktiven Themes und den Schwellen aus den Heatmap-Einstellungen. Bei ausreichend Platz (ab ca. 3×2) stehen links Wochentagskürzel „Di“, „Do“, „Sa“ in Zeile 2, 4, 6. Die Zellgröße folgt der Höhe (höchstens 16 dp), die Zahl der Wochen-Spalten ist das, was in die tatsächliche Breite passt (bei 2×2 ca. 9 Wochen, breiter mehr, höchstens 52); das Raster ist rechtsbündig, die heutige Woche also immer ganz rechts sichtbar, was nicht passt, fällt links weg, Monatskürzel über den Spalten, wenn Platz ist, Fußzeile „N erledigt“ für den sichtbaren Zeitraum. Daten: `GET /stats/completions?days=<sichtbare Tage>`. Bei Fehler letzter Stand mit „Stand HH:MM“, ohne Anmeldung „In Koe anmelden“. Aktualisiert nach jedem Abhaken, beim Tageswechsel, periodisch und bei Änderung von Theme oder Heatmap-Einstellungen. Tippen öffnet die Fokus-Seite. |
| **Heatmap (klein)** | 1×1, nicht skalierbar | Mini-Heatmap der letzten 5 Wochen (7 Zeilen, heutige Woche rechts, Zukunftstage leer), nur Kästchen ohne Beschriftung, zentriert; gleiche Farben, Stufen und Schwellen wie das Heatmap-Widget, Glas-Stil pro Instanz. Daten, Cache, Nachladen und Aktualisierung wie beim Heatmap-Widget (eigener Cache). Fehler: winziger Einzeiler. Tippen öffnet die Fokus-Seite. |

**Glas-Stil:** „Weißes Glas“ oder „Schwarzes Glas“, pro Instanz, unabhängig vom App-Theme. Einfarbige, leicht transparente Fläche (kein Verlauf, kein Rand), Eckenradius wie System-Widgets. Das Mikrofon-Icon nutzt die Akzentfarbe des aktiven Themes (hell auf Weiß, dunkel auf Schwarz). Die Vorschau in der Widget-Auswahl ist statisch.

**Konfiguration:** Optional (`configuration_optional`, `reconfigurable`): Beim Hinzufügen kommt kein Dialog, das Widget startet mit dem Standard. Über „Widget lange drücken → Einstellungen“ öffnet sich die Konfiguration mit zwei Vorschaukarten (Weißes/Schwarzes Glas) und „Fertig“; Dringend zusätzlich Ordnerauswahl, Liste Startordner. Beim Entfernen des Widgets wird sein Eintrag gelöscht.

### Aufnahme-Screen (Widget, App-Shortcut, Kachel)
- Eigene transparente Activity (`RecordActivity`), eigener Task, nicht in den Recents. Startet sofort die Aufnahme, gleiche Logik wie der Hinzufügen-Button (gemeinsames ViewModel). Ordner immer „Allgemein“; Haiku ordnet über die Ordnernamen zu.
- Ohne gespeicherten Profil-Code öffnen Widget, Kachel und Shortcut stattdessen die App (Einstieg).
- **App-Shortcut „Aufnahme“** (Gedrückthalten des App-Icons) öffnet denselben Screen; der Schalter in den Einstellungen fügt ihn hinzu oder entfernt ihn und wird beim Start abgeglichen.
- Ablauf: Live-Teiltext und Pegel (in Sprechpausen dezent „Ich höre weiter zu …“), Buttons „Senden“/„Abbrechen“ sind die einzigen Wege, die Aufnahme zu beenden → `/voice-todos/correct` → Bestätigung → `/voice-todos` → kurzes Ergebnis („2 Todos angelegt“, `skipped` wird gezeigt) → schließt nach ca. 2 s. Bei Fehler bleibt das Transkript („Erneut senden“) und der Screen schließt nicht von selbst.
- **Design „Glass“:** schwebende, abgerundete Karte unten mittig in der Glas-Variante des auslösenden Widgets (Shortcut: Weißes Glas), Text/Icons/Pegel passen sich der Variante an. Dahinter abgedunkelt, ab Android 12 weichgezeichnet (abschaltbar im Labor). Senden gefüllt in Themen-Akzentfarbe, Abbrechen als Umriss. Tippen neben die Karte bricht ab (mit Rückfrage, wenn schon ein Transkript da ist).
- **Kachel „Koe Aufnahme“** (Quick Panel, immer verfügbar, Icon 声): Tippen klappt das Panel ein und öffnet den Aufnahme-Screen, auch über dem Sperrbildschirm, ohne Entsperren.
- **Über dem Sperrbildschirm:** Der Screen erscheint bei allen Einstiegen über dem gesperrten Gerät (Display geht an). Mikrofon, Spracherkennung und Backend-Calls laufen gesperrt. Gesperrt zeigt er nur die eigene Aufnahme (keine Todo-Listen, keine Ordnerauswahl; ohne Mikrofon-Berechtigung kein Button zu den System-Einstellungen).
- **Ergebnis-Benachrichtigung (nur wenn gesperrt gestartet, Kanal „Aufnahme“):** Erfolg „N Todos angelegt“ (+ „M Termine übersprungen“); auf dem Sperrbildschirm nur diese Zeile, entsperrt mit den Todo-Texten; Tippen öffnet die App; verschwindet nach ca. 1 min. Entsperrt gestartet: nur das kurze Ergebnis im Screen.
- **Nichts geht verloren:** Bei Fehler bleibt der Screen offen (Text, „Erneut senden“). Verlässt der Nutzer den Screen, ohne zu senden oder bewusst zu verwerfen (Bildschirm aus, Home, System beendet ihn), sichert die App den Text lokal und zeigt „Nicht gesendet – tippen zum erneut Senden“; Tippen öffnet den Screen mit dem Text, bis er gesendet oder verworfen ist.
- Fehlt die Mikrofon-Berechtigung, fragt der Screen selbst; bei dauerhafter Ablehnung ein Hinweis mit Button zu den App-Einstellungen.

### Web-Ansicht (PC)
Das Backend liefert unter `/web` (ohne Auth) eine statische Seite für den Monitor aus; die Daten kommen über die normale API mit dem Profil-Code als Bearer-Token (localStorage; bei `401` zurück zur Anmeldung). Layout ab ca. 1024 px dreispaltig: Seitenleiste (Heute, Morgen, Routinen, Ordner mit Farbpunkt und Zahl offener Todos, Reihenfolge wie in der App), Mitte die Liste mit denselben Bereichen und derselben Sortierung wie in der App, rechts „Dringend“ (alle Ordner) und die Heatmap (13 Wochen, gleiche Stufen und Farben). Todos lassen sich abhaken und der Haken entfernen (optimistisch, Rückfall bei Fehler); Anlegen, Bearbeiten, Löschen und Einplanen gibt es hier nicht. Theme (drei Themes) und Hell/Dunkel/System sind wählbar und lokal gespeichert, Farben wie in der App. Neu laden beim Fokussieren des Tabs und alle 60 s. `DEV`-Badge, wenn `/health` `env = dev` meldet.

### Benachrichtigungen
Vier lokale Benachrichtigungen (plus die Aufnahme-Ergebnisse vom Sperrbildschirm, siehe oben), von der App selbst geplant (kein Push). Ton freundlich ohne Schuldgefühle; Sprüche aus Pools (je 6), nie zweimal derselbe hintereinander. Kanäle: „Dringend“, „Planen“, „Zusammenfassung“, „Aufnahme“. Ohne gespeicherten Profil-Code werden keine gesendet.

| Typ | Standard | Inhalt |
|---|---|---|
| **Dringend morgens / mittags** | 09:00 / 13:00 | Nennt das dringendste offene Todo (`/todos/urgent?within_days=14`; längster Überfall, dann nächste Deadline, dann wichtig; bei Gleichstand nicht dasselbe wie zuletzt), ggf. „+N weitere“. Ein Button „Erledigt“ (`complete`, Benachrichtigung schließen, Widgets aktualisieren). Kein „Später“. Nichts dringend → keine Benachrichtigung. |
| **Planen** | 20:00 | Frage aus dem Pool. Tippen öffnet die Fokus-Seite im Modus Morgen; Button „Aufnehmen“ öffnet die Aufnahme mit `plan = tomorrow`. |
| **Morgen steht an** | 21:30 | Erst Dringende mit Deadline ≤ morgen (`within_days=1`, inkl. überfällig), dann die für morgen Geplanten, ohne Duplikate. Ist für morgen nichts geplant, die offenen Todos des Planungsordners. Max. 5 Zeilen, Rest „und N weitere“. Nichts offen → nichts. Tippen öffnet Morgen. |

- **Planungsordner:** nur Rückfall von „Morgen steht an“; Standard System-Ordner, bei gelöschtem Ordner dorthin zurück.
- **Planung:** WorkManager, je Typ ein OneTimeWork bis zur nächsten Uhrzeit, plant sich nach jedem Lauf neu. Überlebt Neustart und App-Update, ±15 min Ungenauigkeit. Neu geplant beim App-Start und bei jeder Einstellungsänderung. Server nicht erreichbar → still (nur Log).
