# Koe – Code-Review (Stand `main` = v0.4.6, 2026-12-16)

Umfang: Backend (`backend/app/`, 1490 Zeilen, Tests 1809 Zeilen) vollständig gelesen; App (10 346 Zeilen Kotlin) auf Struktur, Lebenszyklus, Manifest und Sicherheit geprüft, die fünf großen UI-Dateien nur anhand ihrer Gliederung (nicht Zeile für Zeile). Besonders genau: `git diff v0.4.5..main`. Nichts wurde geändert, nichts committet. **„Verdacht“** = aus dem Code abgeleitet, nicht ausgeführt oder nicht vollständig belegt.

---

## 1. Gesamteindruck

Das Projekt ist für eine Ein-Personen-App ungewöhnlich diszipliniert: klare Spec, Docs und Tests, berechnete statt gespeicherte Felder, durchdachte Randfälle (`IS NOT true`, Rollback bei Optimistic Updates, Fallback der Haiku-Korrektur). Die größte Schwäche im Backend ist, dass Geschäftslogik in den Routern liegt und sich dort in Teilen doppelt: Sortierung und Dringend-Schwelle stehen je zweimal, die Tageslogik an mehreren Stellen. Das hat bereits einen echten Fehler erzeugt: Sprach-Todos nutzen den Kalendertag statt des logischen Tags (B1). Der kritischste Bereich ist `voice.py`, weil die Haiku-Ausgabe ungeprüft in die Datenbank läuft und viele Fehlerpfade als HTTP 500 enden. Beim Deployment fallen Dozzle (offen im LAN, mit Zugriff auf `docker.sock`), der Container als root und ungepinnte Abhängigkeiten auf. In der App sind die Schichten (UI → ViewModel → Repository) überwiegend eingehalten, aber fünf Dateien mit 475–1107 Zeilen, siebenfach kopierte Farbhilfen und die Aktualisierungs-Mechanismen `TodoChanges`, `onTodosChanged` und `WidgetRefresh` nebeneinander sind der Hauptgrund für Aufräumbedarf. Die Änderungen seit v0.4.5 (Neuladen bei Rückkehr, `TodoChanges`) sind sauber und klein, haben aber zwei Nebenwirkungen (A2, A3). Der LAN-Spike und sein Revert sind sauber: `git diff v0.4.6 HEAD -- android backend` ist leer.

---

## 2. Befunde

Schwere: kritisch / hoch / mittel / niedrig. Aufwand: S (< 1 h) / M (Halbtag) / L (mehrere Tage).

> **Erledigt in v0.4.7:** B1, B2, B3, B4 (Branch `fix/fix_and_refactor`). Die Zeilenangaben dieser vier Befunde beziehen sich auf den Stand v0.4.6.

### Backend

| Nr. | Bereich | Datei(en) | Befund | Schwere | Aufwand | Empfehlung |
|---|---|---|---|---|---|---|
| B1 ✅ | Logik/Bug | `routers/voice.py:43,128` vs. `:56`; `routers/todos.py:250-256` | `today` kommt aus `datetime.now(tz).date()` (Kalendertag), obwohl `logical_now` (`:56`) den logischen Tag liefert. Das Wiederholungs-Anker-Datum (`:128`) und das Datum im Haiku-Prompt nutzen den Kalendertag, `create_todo` dagegen den logischen Tag. Zwischen 00:00 und `reset_hour` (Standard 04:00) bekommt ein per Sprache angelegtes tägliches/wöchentliches Todo einen Anker, der einen Tag zu weit vorn liegt. Wöchentliche Todos erhalten so den falschen Wochentag. | hoch | S | `today` aus `logical_now` nehmen. Ob das Haiku-Datum bei „heute“ um 02:00 der Kalender- oder logische Tag sein soll, bewusst entscheiden und in der Spec festhalten. |
| B2 ✅ | Robustheit/Security | `routers/voice.py:68-80` vs. `:88-135`; `claude_client.py:64-67` | Nur `parse_transcript` steckt im `try`. Danach wird die Haiku-Ausgabe ungeprüft verwendet: `Recurrence(item.get(...))`, `item["text"]`, `due_date` als String, `item.get` auf ein Nicht-Dict, leerer Text, Ordnername > 100 Zeichen, Deadline + Wiederholung. Das verletzt DB-Constraints (`todo_recurring_no_deadline`, `todo_text_not_empty`, `String(100)`) oder löst `ValueError`/`KeyError`/`AttributeError` aus. Ergebnis: HTTP 500 statt 502. Verdacht: Wenn die DB-Fehler erst beim `commit()` auftreten, sind vorherige Todos schon gespeichert. | hoch | M | Pydantic-Modell `HaikuItem` (+ `list[HaikuItem]`) als Validierungsschicht, ungültige Einträge nach `skipped` (`reason: "invalid"`), Ordnernamen kürzen/prüfen. |
| B3 ✅ | Transaktion | `routers/voice.py:137` | `db.commit()` steht **in** der Schleife. Bricht Eintrag 3 ab, sind 1–2 gespeichert, der Client bekommt 500 und sendet erneut, also doppelte Todos. Außerdem liefert der erste Commit schon `created_folders` ohne zugehöriges Todo. | mittel | S | Ein `commit()` nach der Schleife, bei Fehler `rollback()` und 5xx. |
| B4 ✅ | Robustheit | `claude_client.py:53,81` | `parse_transcript` hat kein eigenes Timeout (SDK-Standard: 10 min, 2 Retries). Der Request blockiert einen Threadpool-Worker (sync-Endpoint); nur `correct_transcript` hat 8 s. Ein hängender Anthropic-Call lässt außerdem die App „laden“. | hoch | S | `with_options(timeout=…, max_retries=…)` auch für `parse` (z. B. 20 s, 1 Retry); gemeinsame Funktion `_call(system, user, max_tokens, timeout)`. |
| B5 | Redundanz | `claude_client.py:60-67` und `88-95`, `:54,82` | Text-Block-Extraktion, Fence-Entfernung, Modellname (`claude-haiku-5-5`) und `_get_client()` doppelt. Zeitzone im Prompt (`:47`) ist `Europe/Berlin` hartcodiert, obwohl `ServerSettings.timezone` existiert. | niedrig | S | Hilfsfunktion `_json_from_response`, Modell in `config.py`, Zeitzone aus den Settings durchreichen. |
| B6 | Schichten | `routers/todos.py` (364 Z.), `routers/voice.py` (207 Z.), `serializers.py:31-44` | Router enthalten Abfragen, Domänenregeln (Dringend, Vorschläge, Deadline-Regeln in `update_todo:283-301`), Persistenz und Haiku-Orchestrierung. `serializers.to_read` enthält Fachlogik (`carried_over`, Plan-Verfall, `planned_day`). Kommentare wie „wandern später nach recurrence.py“ (`todos.py:19`, `schemas.py:102`) zeigen, dass das bekannt ist. | hoch | L | Service-/Domain-Schicht einführen (siehe Zielstruktur, Abschnitt 4). Router bleiben dünn, `to_read` rein darstellend. |
| B7 | Redundanz | `routers/todos.py:90-98`, `:127-137`, `:173-181`; `:74-78`, `:151`; `:171`, `:224`; `:176` vs. `:34-45` | Sortierung ist dreifach implementiert (SQL `order_by` in `list_todos`, Python in `_sorted_open_first`, `rank()` in Vorschlägen). „Offen oder heute erledigt“ steht an zwei Stellen, „nicht heute geplant“ ebenfalls, die Dringend-Schwelle in `rank()` dupliziert `is_urgent`. Ändert man eine Regel, müssen mehrere Stellen mitziehen (Drift-Risiko). | mittel | M | Eine Datei `services/todo_queries.py` mit `visible_today()`, `not_planned_today()`, `is_urgent()`, `DEFAULT_ORDER` (eine Sortierfunktion). |
| B8 | Datenbank | `main.py:25-46`, `migrate_folder_colors.py` | Schemaänderungen per `ALTER TABLE … IF NOT EXISTS` (f-String-SQL aus Konstanten, `:35-43`) bei jedem Start; Datenmigration als Skript im App-Paket (und damit im Image). Kein Versionsstand, kein Rollback, Constraints und Typänderungen lassen sich so nicht abbilden. | mittel | M | Alembic mit Baseline (`stamp head` auf dem Pi), die drei ALTERs als erste Revision, `migrate_folder_colors.py` nach Abschluss in die Migration übernehmen und löschen. Für ein Ein-Nutzer-System genügt das; kein Over-Engineering nötig. |
| B9 | Datenbank | `models.py:43,47-57` | Keine Indizes auf `todos.folder_id` (Postgres legt für FKs keinen an), `completed_at`, `planned_for`, `due_date`. Bei einigen hundert Zeilen unkritisch. Positionsvergabe `max+1` (`folders.py:32-36`) ist nicht atomar (Ein-Nutzer: praktisch egal). | niedrig | S | Index auf `folder_id` und `(recurrence, completed_at)` mit der Alembic-Migration, mehr erst bei Bedarf. |
| B10 | Security | `auth.py:13` | `secrets.compare_digest(str, str)` wirft `TypeError`, wenn der Token Nicht-ASCII-Zeichen enthält, was zu 500 führt (Verdacht, aus der Python-Doku abgeleitet, nicht ausgeführt). Zeitkonstanter Vergleich ist sonst korrekt. Kein Mindestlänge-Check für `API_TOKEN`; `HTTPBearer` antwortet bei fehlendem Header mit 403 statt 401. | niedrig | S | Beide Seiten `.encode()`; beim Start `len(api_token) >= 32` prüfen; `HTTPBearer(auto_error=False)` und eigene 401-Antwort. |
| B11 | Security | `main.py:72` | `/docs`, `/redoc`, `/openapi.json` sind ohne Token abrufbar und listen die komplette API. | niedrig | S | `FastAPI(docs_url=None, redoc_url=None, openapi_url=None)` im Produktivbetrieb. |
| B12 | Security/Deploy | `docker-compose.yml` (Dozzle: `8080:8080`, `docker.sock:ro`) | Dozzle lauscht auf 0.0.0.0 ohne Anmeldung. `:ro` am Socket-Mount verhindert keine schreibenden Docker-API-Aufrufe (nur das Ändern der Socket-Datei); wer Dozzle erreicht, sieht alle Container-Logs (inkl. Pfade/IDs). ARCHITECTURE.md (Abschnitt 2) beschreibt das als „nur lesend“, das ist irreführend. Die ACL „nur Port 8000“ ist laut Doku nicht im Repo belegt. | hoch | S | Dozzle an `127.0.0.1:8080` oder die Tailscale-IP binden (oder `DOZZLE_AUTH_PROVIDER=simple`), optional `tecnativa/docker-socket-proxy` mit `CONTAINERS=1`. |
| B13 | Security/Deploy | `docker-compose.yml` (Backend `8000:8000`) | Backend ist im LAN per Klartext-HTTP erreichbar; Schutz allein der Bearer-Token. Das ist mit Tailscale-Tunnel vertretbar, im Heimnetz aber ungeschützt. | mittel | S | Optional an die Tailscale-IP binden (`100.x.y.z:8000:8000`). Entscheidung hängt vom LAN-Fallback ab (siehe LAN-Spike). |
| B14 | Deploy | `Dockerfile`, `requirements.txt` | Container läuft als root, kein `HEALTHCHECK`, ein uvicorn-Prozess ohne `--workers` (für eine Person ok). `requirements.txt` ungepinnt (`fastapi>=0.115`, `anthropic` ohne Version) → reproduzierbare Builds nicht möglich; ein Major-Update des SDKs kann beim nächsten `deploy.sh` den Haiku-Pfad brechen. pytest steht in keiner Requirements-Datei. | mittel | S | Nicht-Root-User, `HEALTHCHECK` auf `/health`, Versionen pinnen (`pip-compile`/`uv lock`), `requirements-dev.txt` für Tests, Postgres auf `17.x` festlegen. |
| B15 | Robustheit | `main.py:23-67`; `database.py` | Fällt die DB beim Start aus, bricht `lifespan` ab; das Compose-`depends_on: service_healthy` und `restart` fangen das ab. `/health` prüft die DB nicht (nur „Prozess lebt“). `create_engine` ohne `pool_pre_ping`: nach DB-Neustart können die ersten Requests mit „connection closed“ scheitern (Verdacht). | niedrig | S | `create_engine(..., pool_pre_ping=True)`; optional `/health` mit `SELECT 1`. |
| B16 | API-Konsistenz | `routers/folders.py:23-24`, `:60-66`, `:90-91`; `schemas.py:24-28,47,73` | `GET /folders` liefert 404 bei leerer Liste (sollte `[]`, ist wegen Seed praktisch nie leer). `PATCH` mit `"name": null` oder `"color_family": null` schreibt `None`, löst `IntegrityError` aus und wird als „Folder name already exists“ (409) gemeldet. `position` ohne Grenzen. `text` mit nur Leerzeichen besteht `min_length=1`. `general` kann `None` sein (`:90`). | niedrig | S | `None` in PATCH wie bei Todos ablehnen (422), `text` mit `strip()`-Validator, `position: Field(ge=0)`. |
| B17 | Logik | `routers/todos.py:346-366`, `:304-305` | `complete` überschreibt `completed_at` bei jedem Aufruf (Verdacht: Ein doppelter Request, z. B. Widget-Retry, lässt ein gestern erledigtes einmaliges Todo wieder „heute erledigt“ erscheinen). Wechselt ein Todo auf `recurrence`, bleibt `completed_at` stehen, `is_done` kann sofort `true` sein. | niedrig | S | `complete` idempotent (nichts tun, wenn schon erledigt und einmalig); beim Wechsel der Wiederholung `completed_at` bewusst setzen oder löschen und in der Spec festhalten. |
| B18 | Security | `schemas.py:47,114-118` | Keine Maximallängen für Todo-/Sprach-Text. Der Haiku-Prompt enthält den Text ungefiltert (Prompt-Injection: ein Transkript kann Haiku zu `new_folder`-Einträgen und beliebigen Todos bewegen). Da nur der Eigentümer spricht, ist das Risiko gering; zweite Ordnung (Verdacht): In `correct_transcript` gehen gespeicherte Todo-Texte in den Prompt. Haiku kann nur JSON liefern, keine Aktionen auslösen. | niedrig | S | `max_length` (z. B. 2000), Transkript im Prompt klar abgrenzen (`<transcript>…</transcript>`), maximale Anzahl Items und neuer Ordner pro Aufruf. |
| B19 | Logging | `routers/voice.py:58,207`; `main.py:82` | Nutzertext nur auf DEBUG (`voice.py:207`), sonst Länge – so dokumentiert und eingehalten. `log.exception` in `voice.py:201` schreibt den Stacktrace (Anthropic-Fehlertext enthält keinen Nutzertext, Verdacht). Fehlertexte an den Client sind generisch. | niedrig | – | Kein Handlungsbedarf, nur beibehalten. |
| B20 | Aufräumen | `routers/calender.py`; `models.py:3`; `routers/todos.py:1,3`; `schemas.py:10`; `config.py:4`; `version.py:3`; `migrate_folder_colors.py` | Dateiname `calender.py` (Router heißt `/calendar`). Ungenutzte Imports: `select` (`models.py:3`), `time`, `ZoneInfo` (`todos.py:1,3`) laut pyflakes; `HexColor` (`schemas.py:10`) wird nirgends verwendet. Kommentarrest `#liest die .env-Datei und` (`config.py:4`). Der „Docstring“ in `version.py` steht nach dem Import und ist kein Docstring. Stub-Endpunkt `/calendar/events` (501) ist toter Code bis zum Kalender-Feature. | niedrig | S | Umbenennen in `calendar.py` (Namenskonflikt mit stdlib-Modul `calendar` prüfen, deshalb ggf. `routers/calendar_stub.py`), Imports entfernen. |
| B21 | Tests | `backend/tests/` | Gut: 211 Tests, Auth-Tests, Fokus, Voice mit Haiku-Stub. Lücken: `POST /voice-todos/correct` (per Suche in den Testdateien nicht gefunden), fehlerhafte Haiku-Antworten (B2), `claude_client` (Fence-Parsing), `period_start`/`is_done` als reine Unit-Tests (Monatsende, 29./30./31., Sommerzeitwechsel, Kante bei `reset_hour`), `settings`-Randfälle (ungültige Zeitzone), `migrate_folder_colors`, `lifespan`/ALTER. Tests brauchen eine laufende Postgres-Instanz, es gibt keine CI (`.github/` fehlt). Kein Test für B1/B3. | mittel | M | Siehe Arbeitspaket „Tests“ (nur benennen, hier nicht schreiben). |

### App

| Nr. | Bereich | Datei(en) | Befund | Schwere | Aufwand | Empfehlung |
|---|---|---|---|---|---|---|
| A1 | Modularität | `ui/main/MainScreen.kt` (1107 Z.; `MainScreen` allein ca. 380 Z., `:134-515`), `ui/focus/FocusPage.kt` (648), `ui/voice/VoiceAddButton.kt` (620; `VoiceButtonCluster` `:215-540`), `ui/settings/SettingsScreen.kt` (573; ein Composable `SettingsScreen` `:122-423`), `ui/voice/RecordActivity.kt` (475) | Eine Datei enthält Screen, Kapsel/Hub-Navigation, Chips, Todo-Zeile, Checkbox, Fehlerzustände und Hilfsfunktionen. Schlecht testbar, schlecht reviewbar, Recomposition-Bereiche zu groß. | hoch | L | Aufteilen nach Verantwortung (Zielstruktur, Abschnitt 4). Reihenfolge: MainScreen, VoiceAddButton, SettingsScreen, FocusPage, RecordActivity. |
| A2 | Neu seit v0.4.5 | `viewmodel/MainViewModel.kt:196-208`, `MainActivity.kt:77-78,53-60` | Das stille Neuladen ruft im `finally` immer `onTodosChanged` auf, also `WidgetRefresh.all` (3 Widgets, je mehrere Backend-Requests). Jede Rückkehr in die App (`onStart`, alle 2 s möglich) und jedes `TodoChanges`-Ereignis lädt dadurch zusätzlich alle Widgets neu, obwohl sich nichts geändert haben muss. Zusätzlich lädt `onStart` Main- und Fokus-VM parallel (6+ Requests je Resume). | mittel | S | `onTodosChanged` nur nach echten Mutationen (nicht in `refresh(quiet = true)`). |
| A3 | Neu seit v0.4.5 | `viewmodel/VoiceRecordingViewModel.kt:352`; `util/TodoChanges.kt` | `TodoChanges.changedOutsideApp` heißt „außerhalb der App“, wird aber auch vom In-App-`VoiceAddButton` ausgelöst. Verdacht: Das ergibt einen zweiten Refresh neben dem, den der Button selbst anstößt (nicht bis zum Ende nachverfolgt). Drei Mechanismen für dasselbe Ziel (`onTodosChanged`-Lambda, `TodoChanges`, `WidgetRefresh`) erschweren das Nachvollziehen. Fehler im stillen Refresh werden verschluckt (`MainViewModel.kt:203,215`), die UI zeigt ohne Hinweis veraltete Daten. | mittel | M | Ein einziges Signal („Todos geändert“) mit zwei Abonnenten (VMs, Widgets). Benennung `TodoChanges.notify(source)`. Nach mehreren stillen Fehlschlägen dezenter Hinweis. |
| A4 | Architektur | `ui/edit/EditTodoScreen.kt:79`, `ui/folders/FolderManagementScreen.kt:64-65`, `ui/main/MainScreen.kt:139` | Composables bekommen Repositories als Default-Parameter und rufen sie direkt auf, das umgeht die ViewModel-Schicht (ARCHITECTURE.md Abschnitt 3 beschreibt UI → ViewModel → Repository). Logik in Composables, nicht unit-testbar. | mittel | M | `EditTodoViewModel` und `FolderManagementViewModel` einführen. |
| A5 | Redundanz | `parseColor`/`colorToHex` in `MainScreen.kt:122-124`, `FocusPage.kt:79-81`, `FolderManagementScreen.kt:53-55`, `EditTodoScreen.kt:57`, `SettingsScreen.kt:112`, `VoiceAddButton.kt:98`; `hex()` in `RecordActivity.kt:306`, `widget/WidgetCommon.kt:78` | Dieselbe Farbumwandlung achtmal kopiert, `parseColor` crasht bei ungültigem Hex (`IllegalArgumentException`). | niedrig | S | Eine Datei `util/ColorExt.kt` (z. B. `String.toColorOrNull()`), `colorToHex` daneben. |
| A6 | Domänenlogik im Client | `viewmodel/FocusViewModel.kt:29,226`; `widget/FocusData.kt:61`; `util/TodoGrouping.kt:46` (`todoDisplayOrder`), `MainViewModel.relocate`, `FocusViewModel.setDone/applyPlan` | Spec: „App rechnet nie selbst“ und „die App übernimmt die Reihenfolge“. Tatsächlich rechnet die App den logischen Tag selbst (`PLANNING_DAY_RESET_HOUR = 4L` hartcodiert, `FocusData.kt:61` mit zwischengespeicherter `resetHour`) und sortiert nach Optimistic Updates mit `todoDisplayOrder` nach (Duplikat der Backend-Sortierung, Drift-Risiko). ARCHITECTURE.md („die App sortiert nicht“) stimmt so nicht. | mittel | M | Entweder Spec/Doku anpassen (die lokale Sortierung ist nur für Optimistic Updates, danach gilt die Serverreihenfolge) oder das Backend liefert `planning_day`/`logical_today` in `GET /settings`. |
| A7 | Schichten | `viewmodel/VoiceRecordingViewModel.kt:10-11` | ViewModel importiert `ui.voice.SpeechRecognizerController` und `ui.voice.VoiceUiState` (Abhängigkeit zeigt von ViewModel zur UI-Schicht). | niedrig | S | Beides in ein Feature-Paket `voice/` (oder `domain/voice`) verschieben. |
| A8 | Einstellungen | `data/settings/*.kt` (SharedPreferences: Lab, Notification, Shortcut, Voice, Widget; `util/UnsentRecording.kt`), `ThemeSettings.kt` (DataStore) | Zwei Speichersysteme. `ThemeSettings.kt:28,38` liest per `runBlocking` auf dem Main-Thread (`MainActivity.onCreate`); bei langsamem Speicher Ruckeln/ANR-Risiko (Verdacht, auf dem Gerät nicht gemessen). Spec (Abschnitt 1, Gerät-Tabelle) dokumentiert die Aufteilung, begründet sie aber nicht. | niedrig | M | Entweder alles DataStore (eine `AppPreferences`-Fassade, Glance-Widgets lesen die Flows) oder bewusst alles SharedPreferences für Flags, DataStore nur wo Flows gebraucht werden. `UnsentRecording` bleibt synchron (`commit()`), weil es Verlust verhindern soll. |
| A9 | DI/Struktur | u. a. `widget/FocusData.kt:53-56`, `widget/ListData.kt:21,37`, `widget/UrgentData.kt:28-31`, `notifications/NotificationRunner.kt:38,70,80`, `NotificationActionReceiver.kt:32` | `TodoRepository()`/`FolderRepository()` werden an über zehn Stellen frisch erzeugt. Harmlos (Retrofit-Singleton), aber nicht ersetzbar/testbar. Das stillschweigende Zusammenspiel von Singletons (`NetworkModule`, `TodoChanges`, `WidgetRefresh`, `ListWidgetTransient`) ist Absicht („kein Hilt“), wächst aber. | niedrig | M | Kleiner `AppContainer` in einer `Application`-Klasse (die es noch nicht gibt), kein Hilt nötig. |
| A10 | Doppelte Logik | `viewmodel/MainViewModel.kt:243-257` (`toggle`) vs. `viewmodel/FocusViewModel.kt:162-175` (`toggleDone`); `ui/voice/VoiceAddButton.kt` (`VoiceResultDialog:599`) vs. `RecordActivity.kt` (`ResultBody:432`) | Optimistic Update + Rollback + Fehlertext je zweimal; Ergebnisdarstellung der Aufnahme und Mikrofon-Berechtigungslogik doppelt (Button vs. Activity). Die Gemeinsamkeit (`VoiceRecordingViewModel`) ist gut. | niedrig | M | Gemeinsamer Helfer `optimistic(update, rollback, call)` und eine geteilte `VoiceResultView`. |
| A11 | Security | `app/build.gradle.kts:41-53`, `NetworkModule.kt:18-20` | `API_TOKEN` steht in `BuildConfig` und damit im APK (mit `strings`/`apktool` lesbar). Für ein privates Gerät hinter Tailscale akzeptabel; der Token ist aber das einzige Geheimnis zum Backend. Release-Build hat `HttpLoggingInterceptor.Level.BASIC` aktiv (`NetworkModule.kt:38`, loggt URL und Status, nie Header/Body). | niedrig | S | Dokumentieren; Logging nur bei `BuildConfig.DEBUG`; Token rotierbar halten. |
| A12 | Security | `AndroidManifest.xml` (`allowBackup="true"`), `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml` | Backup ist an, die Regeln sind die leeren Vorlagen. SharedPreferences inklusive `unsent_recording` (nicht gesendeter Sprachtext) und Notification-Zustand wandern damit ins Google-Cloud-Backup bzw. auf neue Geräte. | mittel | S | `allowBackup="false"` oder `UnsentRecording` per `<exclude>` ausschließen. |
| A13 | Security | `AndroidManifest.xml` (`RecordActivity`: `exported="true"`, `showWhenLocked`, `turnScreenOn`, `singleInstance`) | Jede App kann die Aufnahme-Activity über dem Sperrbildschirm starten (Mikrofon-UI, Bildschirm einschalten). Aufnahme selbst braucht weiterhin die Mikrofon-Berechtigung und der Text geht nur an das eigene Backend, also geringes Risiko. Verdacht: `exported` ist nur nötig, wenn ein externer Auslöser (Seitentaste/Bixby, ADR-0001) sie startet; Widget, Shortcut und Kachel laufen mit eigenen PendingIntents. | niedrig | S | Prüfen, ob die Seitentaste sie braucht; sonst `exported="false"`. Alle `PendingIntent` nutzen bereits `FLAG_IMMUTABLE` (korrekt), `NotificationActionReceiver` ist `exported="false"` (korrekt), die Kachel hat die BIND-Berechtigung (korrekt). |
| A14 | UX/Berechtigung | `MainActivity.kt:80` | `ACCESS_LOCAL_NETWORK` wird bei jedem Start angefragt. ARCHITECTURE.md sagt selbst, die Berechtigung sei über Tailscale „voraussichtlich nicht nötig, nicht geprüft“. Ein unnötiger Berechtigungsdialog ist ein Datenschutz-/Vertrauensproblem. | niedrig | S | Auf dem Gerät mit entzogener Berechtigung testen. Wenn Tailscale ohne läuft: Berechtigung samt Anfrage entfernen. |
| A15 | Robustheit | `notifications/NotificationActionReceiver.kt:29-47`; `NetworkModule.kt:35-39` | `goAsync()` gibt dem Receiver rund 10 s; der OkHttp-Standard (10 s Connect/Read/Write) kann das überschreiten, dann wird der Prozess evtl. beendet, bevor `pending.finish()` läuft (Verdacht). Es sind keine Timeouts gesetzt, und bei Tailscale-Aussetzern hängen Widget-Aufrufe bis zu 10 s. | niedrig | S | `connectTimeout`/`callTimeout` explizit (z. B. 5/8 s) im `OkHttpClient`; für den Receiver einen `callTimeout` unter 9 s. |
| A16 | Versionen | `gradle/libs.versions.toml` | `lifecycleRuntimeKtx 2.6.1` neben `lifecycleViewmodelCompose 2.8.7`, `coreKtx 1.10.1`, `activityCompose 1.8.0` (alt, deutlich hinter dem Compose-BOM 2026.02). `navigation-compose` mit String-Routen (`"main"`, `"edit_todo"`). | niedrig | S | Lifecycle-Versionen angleichen, AndroidX-Basis aktualisieren, Routen als Konstanten/Typ. |
| A17 | Qualität | `ui/settings/NotificationSettingsSection.kt:73` | `@Suppress("UNUSED_EXPRESSION") version` ist ein Trick, um Recomposition zu erzwingen. Fragil. | niedrig | S | `version` als `State` lesen und als Schlüssel von `remember(version)` nutzen. |
| A18 | Tests | `android/app/src/test/` (195 Z.) | Nur Mapper, Farbkontrast und Gruppierung; kein ViewModel-Test (Optimistic Update, Rollback, Drosselung des stillen Neuladens), keine Widget-/Receiver-Tests; zwei Beispieltests (`ExampleUnitTest`, `ExampleInstrumentedTest`) sind leere Platzhalter. | mittel | M | Zuerst `MainViewModel`/`FocusViewModel` mit Fake-Repository. |
| A19 | Lifecycle | `ui/voice/SpeechRecognizerController.kt`, `viewmodel/VoiceRecordingViewModel.kt:392-393`, `RecordActivity.kt:119` | `SpeechRecognizer` wird im ViewModel erzeugt und in `onCleared` zerstört (richtig), `RecordActivity.onStop` ist vorhanden. Ob alle Pfade (App-Wechsel während der Aufnahme, Prozessende) den Recognizer beenden, wurde nicht ausführlich geprüft. | – | – | Nur als Hinweis: Auf dem Gerät mit „Don't keep activities“ testen. |

### Neu seit v0.4.5 (Zusammenfassung)

- `TodoChanges` (neu), `refreshOnResume` in `MainViewModel`/`FocusViewModel`, `onStart`-Aufruf in `MainActivity.kt:55-60`: sauber und klein, inkl. Drosselung (2 s) und Debounce (300 ms). Probleme: A2, A3.
- LAN-Spike und Revert (`fd7bc29` → `f781c93`): kein Rest im Code; `git diff v0.4.6 HEAD -- android backend` ist leer. Der Branch `spike/lan_fallback` existiert nur lokal (nicht gepusht), ein Datenverlust-Risiko, falls der Spike noch gebraucht wird.
- `ARCHITECTURE.md` trägt den Kopf „Stand: v0.4.1“ (`docs/ARCHITECTURE.md:3`), tatsächlich ist v0.4.6.

### Was gut gelöst ist

- Berechnete Felder (`is_done`, `planned_day`, `carried_over`) statt Reset-Job, dazu Constraints in der DB (`models.py:28-35, 66-80`).
- `is_not(True)`-Fix für NULL-Filter, dokumentiert in den Stolpersteinen.
- `secrets.compare_digest`, Token auf jedem Router per Dependency, generische Fehlertexte, kein Nutzertext im INFO-Log, `anthropic`/`httpx` auf WARNING gedämpft, Postgres nur an `127.0.0.1`.
- App: `describeError` als einzige Stelle für Fehlertexte, `FLAG_IMMUTABLE` bei allen PendingIntents, private Benachrichtigungen mit öffentlicher Kurzversion, `goAsync()` im Receiver, `SpeechRecognizer` sauber zerstört, Optimistic Updates mit Rollback.
- Doku: Spec, Architektur und Stolpersteine sind ehrlich und aktuell gehalten (bis auf den Kopf in ARCHITECTURE.md).

---

## 3. Top 5 „zuerst angehen“

1. **B2 + B3 + B4 (Voice-Pfad härten).** Hier fließt externe, unvorhersehbare Ausgabe (Haiku) in die Datenbank. Heute führen Fehler zu 500, teilgespeicherten Daten und Doppelanlage beim Retry, und der Parse-Aufruf kann 10 min hängen. Das ist die einzige Stelle, an der ein Fehler direkt Daten verfälscht, und der Aufwand ist klein bis mittel.
2. **B1 (Kalendertag statt logischer Tag).** Ein echter Logikfehler zwischen 00:00 und 04:00 mit falschem Wochentag-Anker bei Wiederholungen. Eine Zeile Korrektur plus Test, und er verletzt die Spec („Das Backend rechnet alle Tageswerte“).
3. **B12 (Dozzle offen) + B14 (root, ungepinnt).** Offene Log-Ansicht im LAN mit Docker-Socket und der falsche Hinweis „nur lesend“ sind das größte Sicherheitsrisiko im Betrieb; das Pinnen verhindert, dass ein stilles SDK-Update beim nächsten Deploy bricht.
4. **B6 + B7 (Service-Schicht, doppelte Regeln).** Verhindert Wiederholungen von B1 und macht jede weitere Änderung (Kalender, Historie, `question`) billiger. Erst nach den Fixes 1–3, damit die Tests das Verhalten festhalten.
5. **A1 + A5 (große UI-Dateien, kopierte Farbhilfen).** Größter Wartungshebel in der App, mechanisch und ohne Verhaltensänderung. Danach lassen sich A4/A10 sauber lösen.

---

## 4. Vorschlag Zielstruktur

### Backend

```
backend/
├── app/
│   ├── main.py                  nur App-Fabrik, Middleware, Router einbinden
│   ├── core/
│   │   ├── config.py            EnvSettings (+ Modellname, Timeouts)
│   │   ├── database.py
│   │   ├── security.py          require_token (aus auth.py)
│   │   └── logging.py
│   ├── models/                  Folder, Todo, ServerSettings (eine Datei je Modell, wenn es wächst)
│   ├── schemas/                 folder.py, todo.py, voice.py, settings.py
│   ├── domain/                  reine Logik, ohne FastAPI/DB-Session
│   │   ├── clock.py             logischer Tag (logical_now, plan_date)
│   │   ├── recurrence.py        period_start, is_done
│   │   ├── urgency.py           Dringend-Regel, Rang für Vorschläge
│   │   └── ordering.py          eine Standardsortierung
│   ├── services/                Abfragen + Regeln, nehmen eine Session
│   │   ├── todos.py             list_visible, create, update (Deadline-Regeln), complete
│   │   ├── planning.py          planned, suggestions, open, plan
│   │   ├── folders.py           inkl. Löschen/Verschieben
│   │   └── voice.py             Haiku-Ergebnis validieren, Todos/Ordner anlegen (eine Transaktion)
│   ├── integrations/
│   │   └── claude.py            Client, Timeouts, JSON-Parsing, Prompts (prompts.py)
│   ├── routers/                 nur HTTP: Parameter, Aufruf des Service, Statuscodes
│   │   ├── todos.py, folders.py, voice.py, settings.py
│   │   └── calendar_stub.py     (bis zum Kalender-Feature)
│   └── presenters.py            to_read (rein darstellend)
├── migrations/                  Alembic (env.py, versions/)
├── tests/
│   ├── unit/                    domain/ (recurrence, clock, urgency, ordering) – ohne DB
│   └── api/                     bisherige test_*.py
├── Dockerfile, docker-compose.yml, requirements.txt, requirements-dev.txt
```

`migrate_folder_colors.py` fällt weg, sobald die Migration auf dem Pi gelaufen ist.

### App (Pakete unter `com.twaldow.koe`)

```
ui/main/
    MainScreen.kt             nur Pager + Scaffold + Zustände (~250 Z.)
    FolderCapsule.kt          CapsuleContainer, NeutralCapsule, FolderHeader
    NavigationHub.kt          NavigationHub, FolderChip, FocusChip, AddFolderChip
    TodoList.kt               FolderTodoList, SectionLabel, SubSectionLabel
    TodoRow.kt                TodoRow, TodoCheckbox, deadlineLabelText
ui/focus/
    FocusPage.kt              Seite + Umschalter
    TodayContent.kt, TomorrowContent.kt
    FocusRows.kt              FocusTodoRow, SwipeToRemoveRow, CollapsibleHeader, SectionTitle
    AddFromFoldersSheet.kt
ui/voice/                     (oder voice/ als eigenes Feature-Paket, siehe A7)
    VoiceAddButton.kt         Zustand + Gestik
    VoiceButtonVisuals.kt     Animation/Wellen des Button-Clusters
    VoiceCards.kt             TranscriptBubble, ConfirmCard, ErrorCard, VoiceResultDialog
    RecordActivity.kt         Activity-Hülle
    RecordScreen.kt           RecordScreen, RecordingBody, LoadingBody, ResultBody, PermissionBody
    MicPermission.kt          geteilte Berechtigungslogik
    SpeechRecognizerController.kt, VoiceUiState.kt   (aus ui/ bzw. viewmodel/ hierher)
ui/settings/
    SettingsScreen.kt         nur Gerüst + Abschnitts-Reihenfolge
    sections/Appearance..., Server..., Widgets..., Lab...   je Abschnitt ein Composable
    NotificationSettingsSection.kt (bleibt)
ui/edit/  EditTodoViewModel dazu; ui/folders/ FolderManagementViewModel dazu
util/ColorExt.kt              parseColor/colorToHex/hex (einmal)
```

---

## 5. Arbeitspakete / Branches

Reihenfolge so, dass jeder Schritt das Verhalten festhält, bevor es umgebaut wird.

1. **`fix/voice_hardening`** (B1, B2, B3, B4, B5, B18, plus Tests für `correct`, fehlerhafte Haiku-Antworten und Nachtstunden): Alle Fehler im Voice-Pfad in einem Zug beheben, weil sie dieselbe Datei und dieselben Tests betreffen; Backend-Deploy nötig.
2. **`chore/deploy_hardening`** (B12, B13, B14, B15, B11, B10): Dozzle binden, Container als Nicht-Root, Versionen pinnen, Healthcheck, `pool_pre_ping`, API-Docs aus; reiner Infrastruktur-Branch ohne Codeumbau.
3. **`test/backend_domain`** (B21): Unit-Tests für `recurrence`/Logischer Tag/Dringend (ohne DB) und eine einfache CI (GitHub Actions mit Postgres-Service), bevor umgebaut wird.
4. **`refactor/backend_services`** (B6, B7, B20, Teile von B16/B17): Service- und Domain-Schicht einführen, Sortierung und „sichtbar/heute geplant“ zentralisieren, Aufräumen (Namen, ungenutzte Imports); nur mit grünen Tests aus Paket 3.
5. **`feature/alembic`** (B8, B9): Alembic-Baseline und erste Revision, `migrate_folder_colors.py` ablösen; separat, weil es auf dem Pi einmalig `stamp` braucht.
6. **`fix/app_refresh`** (A2, A3, A15): Aktualisierungs-Signal vereinheitlichen, Widget-Reload nur bei echten Änderungen, Timeouts; klein und direkt aus v0.4.5/0.4.6 abgeleitet.
7. **`refactor/app_ui_split`** (A1, A5, A7, A17): Große Dateien aufteilen und Farbhilfen zusammenführen, Reihenfolge MainScreen → VoiceAddButton → SettingsScreen → FocusPage → RecordActivity; mechanisch, ohne Verhaltensänderung (ein Merge je Datei).
8. **`refactor/app_viewmodels`** (A4, A6, A10, A9, A18): `EditTodo`/`FolderManagement`-ViewModels, gemeinsamer Optimistic-Helfer, `AppContainer`, ViewModel-Tests; hängt von 7 ab und entscheidet die Frage des Client-Tageswerts (A6) mit Spec-Anpassung.
9. **`chore/app_security_settings`** (A8, A11, A12, A13, A14, A16): Backup-Regeln, Berechtigungen, `exported`-Prüfung, Settings-Speicher, Abhängigkeiten; je Punkt klein, sinnvoll gebündelt, weil sie Manifest/Gradle gemeinsam betreffen.

Docs nebenbei: ARCHITECTURE.md-Kopf (`Stand: v0.4.1`), Dozzle-Formulierung („nur lesend“) und Sortier-Aussage (A6) mit dem jeweiligen Paket korrigieren.
