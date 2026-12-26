# Koe – Architektur

Stand: v0.4.1. Fachbegriffe stehen in [Begriffe](#7-begriffe). Verhalten und Regeln: [spec-v1.md](spec-v1.md).

## 1. Überblick

```mermaid
flowchart LR
  subgraph Handy["Android-Handy (Samsung S23+)"]
    App["Koe-App<br/>Compose + ViewModels"]
    STT["SpeechRecognizer<br/>(Sprache → Text, auf dem Gerät)"]
    W["Widgets (Glance)<br/>Aufnahme · Liste · Dringend · Heute|Morgen · Heatmap ×2"]
    N["Lokale Benachrichtigungen<br/>(WorkManager)"]
    TS["Tailscale-App<br/>(Always-on-VPN)"]
    STT --> App
    W --> App
    N --> App
  end
  subgraph Pi["Raspberry Pi 5 – Docker Compose"]
    API["FastAPI :8000"]
    DB[("PostgreSQL 17")]
    DZ["Dozzle :8080<br/>(Logs)"]
    API --> DB
  end
  CL["Claude Haiku<br/>(Anthropic API)"]
  App -- "HTTP + Bearer-Token" --> TS
  W -- "HTTP + Bearer-Token" --> TS
  N -- "HTTP + Bearer-Token" --> TS
  TS -- "Tailscale (MagicDNS)" --> API
  API -- "Text → Todos, Korrektur" --> CL
  DZ -. "liest Container-Logs" .-> API
```

- Die App ist ein **Thin Client**: kein lokaler Speicher, jede Ansicht lädt frisch vom Backend.
- Nur das Backend kennt den Anthropic-Schlüssel. Audio bleibt auf dem Handy, nur Text geht ans Backend.
- Benachrichtigungen sind **lokal** (die App plant sie selbst), kein Push-Dienst.

## 2. Infrastruktur

**Raspberry Pi 5** (Docker Compose, `backend/docker-compose.yml`):

| Dienst | Image | Port | Zweck |
|---|---|---|---|
| `db` | `postgres:17` | `127.0.0.1:${DB_PORT}` (nur lokal, Default 5432) | Daten im Volume `${PGDATA_VOLUME}` (Prod: `backend_pgdata`) |
| `backend` | `koe-backend-<env>:vX.Y.Z` (Build aus `backend/Dockerfile`, Python 3.12) | `${BACKEND_PORT}` (Default 8000) | `app/db_migrate.py` (Alembic), dann FastAPI per uvicorn |
| `dozzle` (nur Profil `logs`, nur Prod) | `amir20/dozzle` | `127.0.0.1:8080` (nur lokal) | Log-Ansicht im Browser. Im Tailnet per `tailscale serve` (HTTPS, Port 443) veröffentlicht, siehe unten. Socket `:ro`, Aktionen und Shell aus (`DOZZLE_ENABLE_ACTIONS/SHELL=false`); `:ro` am Mount allein beschränkt die Docker-API nicht |

- `backend` startet erst, wenn `db` gesund ist (Healthcheck `pg_isready`). Alle Dienste: `restart: unless-stopped`.
- Konfiguration in `backend/.env` (nicht im Repo): `ANTHROPIC_API_KEY`, Postgres-Zugang; `API_TOKEN` wird nur noch von der Alembic-Revision 0002 gelesen (Startprofil). Das Compose setzt `DATABASE_URL` selbst auf den Host `db`.

**Tailscale**
- Pi und Handy sind im selben Tailnet. Das Handy hat Tailscale als Always-on-VPN, die App enthält keine VPN-Logik.
- Die App nutzt immer den MagicDNS-Namen des Pis (`http://<pi>.<tailnet>.ts.net:8000/`), auch zu Hause.
- Unverschlüsseltes HTTP erlaubt `network_security_config.xml` nur für `ts.net` (der VPN-Tunnel ist verschlüsselt).
- Die Berechtigung `ACCESS_LOCAL_NETWORK` (Android 16 schützt Zugriffe auf Geräte im lokalen Netz) steht im Manifest, `MainActivity` fragt sie beim Start an, falls sie fehlt. Ein Kommentar zum Zweck fehlt im Code; vermutlich gedacht für den LAN-Fallback (`koe.baseUrl` mit LAN-IP). Über Tailscale (MagicDNS) wird sie voraussichtlich nicht gebraucht, das ist nicht geprüft.
- ACL: eingehend Port 8000 auf dem Pi (Tag `tag:koe-server`) für die App; Port 443 (Dozzle) nur für das Gerät, mit dem man Logs ansieht. *Aus der Setup-Anleitung übernommen, im Repo nicht belegt.*
- **Dozzle im Tailnet:** Der Container bindet nur `127.0.0.1:8080`. Veröffentlicht wird er auf dem Pi mit `sudo tailscale serve --bg --https=443 http://127.0.0.1:8080` (ab Tailscale 1.52, HTTPS über MagicDNS; erreichbar unter `https://<magicdns-name>/`). Prüfen: `tailscale serve status`. Entfernen: `sudo tailscale serve --https=443 off`. Dozzle hat keine eigene Anmeldung, der Schutz ist die ACL.

**Deploy** (auf dem Pi):
1. `git pull` (Prod: `main`, Dev: `dev`).
2. `bash scripts/deploy.sh` (pro Checkout, gibt `KOE_ENV` aus): liest `VERSION`, setzt `KOE_VERSION` und `KOE_IMAGE_TAG=vX.Y.Z` und startet `docker compose up -d --build`.
3. Prüfen: `GET /health` liefert `{"status":"ok","version":"X.Y.Z","env":"prod"}`, außerdem die Startzeile „Koe Backend vX.Y.Z“ in Dozzle.

Das Schema verwaltet Alembic (siehe Absatz „Umgebungen“ unten); das Backend legt keine Tabellen oder Spalten mehr selbst an. Datenmigrationen stehen in den Alembic-Revisionen.

**Umgebungen** (seit v0.5.0)
- Zwei Umgebungen auf demselben Pi, jeweils ein eigener Checkout mit eigener `backend/.env`: **prod** (`~/koe-prod`, Branch `main`) und **dev** (`~/koe-dev`, Branch `dev`). Alles Unterscheidende steht in der `.env` (Vorlage `backend/.env.example`), das Compose und die Skripte sind in beiden Checkouts gleich.

  | | prod | dev |
  |---|---|---|
  | `KOE_ENV` | `prod` | `dev` |
  | `COMPOSE_PROJECT_NAME` | `backend` | `koe-dev` |
  | `BACKEND_PORT` | 8000 | 8001 |
  | `DB_PORT` (nur 127.0.0.1) | 5432 | 5433 |
  | `PGDATA_VOLUME` | `backend_pgdata` (bestehendes Volume) | `koe-dev_pgdata` |
  | `COMPOSE_PROFILES` | `logs` (Dozzle) | leer |
  | `API_TOKEN` (nur Migration 0002) | eigener | eigener, anderer Wert |

- `KOE_ENV` (`prod|dev`, Default `prod`) liest `app/config.py`. `/health` liefert zusätzlich `env`, der Startlog lautet „Koe Backend vX (env)“. Das Image heißt `koe-backend-<env>:vX.Y.Z`, damit sich beide Checkouts nicht das Image überschreiben.
- **Datenbank-Schema (Alembic):** `backend/alembic/` (Konfiguration `alembic.ini`, URL und Metadaten kommen aus `app.config`/`app.database`). Die Baseline `0001` bildet das Schema von v0.4.7 ab, `0002` führt Profile ein (siehe unten), `0003` die Tabelle `completions` (Erledigt-Historie, Backfill aus `todos.completed_at`), `0004` erweitert `folder_color_family_valid` um `aurora`, `0005` ersetzt `folders.color_family` durch `folders.color_slot` (Farb-Platz 1–6). `app/db_migrate.py` läuft im Container vor uvicorn: existieren Tabellen, aber keine `alembic_version` (bestehende Prod-DB), wird auf `0001` gestempelt; danach immer `upgrade head`. `lifespan` in `main.py` legt nur noch die settings-Zeile an; „Allgemein“ entsteht je Profil beim Anlegen des Profils (`app/profiles.py`).
- **Android:** Product Flavors `prod` und `dev` (`build.gradle.kts`). Dev: `applicationIdSuffix ".dev"`, App-Name „Koe Dev“ (`src/dev/res/values/strings.xml`), `BuildConfig.BASE_URL` auf Port 8001 (`koe.devBaseUrl` in `local.properties`), `BuildConfig.KOE_ENV`. Beide Apps sind parallel installierbar: das Manifest hat nur relative Klassennamen und keine Provider/Authorities, Widgets und Kachel sind je App eigene Komponenten. In Dev zeigen Einstellungen (neben der Version) und Hub ein „DEV“-Badge (`ui/common/DevBadge.kt`).
- **Erledigt-Historie:** `complete`/`uncomplete` in `routers/todos.py` pflegen die Tabelle `completions` in derselben Transaktion; `GET /stats/completions` (`routers/stats.py`) zählt je logischem Tag. Die App lädt das im `FocusViewModel` (`completions`, `heatmapToday`; der heutige Tag kommt aus `reset_hour`, wie im Fokus-Widget) und zeichnet es in `ui/focus/CompletionHeatmap.kt`; die Farben stehen im Theme (`ThemeRoles.heatmapEmpty`/`heatmapFamily`, über `LocalKoeRoles`); `heatmapLevelColors` (`ui/theme/HeatmapColors.kt`) berechnet daraus die vier Stufen und wird auch von der Legende in den Einstellungen genutzt. Die Familie `aurora` gibt es zusätzlich als Ordnerfarbe (Migration `0004` erweitert den Check-Constraint).
- **Profile und Token-Fluss:** Tabelle `profiles` (`name`, `token_hash` = SHA-256 des Tokens, nie der Klartext); `folders` und `todos` tragen `profile_id` (FK, NOT NULL), Ordnername ist je Profil eindeutig. Revision `0002` legt das Startprofil „Terry“ an (Token-Hash aus `API_TOKEN`, bricht ohne ab), ordnet alle bestehenden Ordner und Todos zu und setzt dann die Constraints. Profile und Tokens verwaltet nur die Admin-CLI (`docker compose exec backend python -m app.admin create-profile|list-profiles|rotate-token`); der Token wird einmal ausgegeben (`secrets.token_urlsafe(32)`). Ablauf einer Anfrage: Die App gibt den Token einmal beim Einstieg ein (`GET /profiles/me` prüft ihn) und speichert ihn mit dem Profilnamen im DataStore (`ProfileStore`, nicht im Backup). Der OkHttp-Interceptor liest ihn daraus und sendet `Authorization: Bearer <Token>`; Widgets, Kachel, Benachrichtigungen und Aufnahme-Screen laufen über dieselben Repositories und damit denselben Token. Das Backend hasht ihn, `current_profile` (`auth.py`) liefert das Profil, jede Abfrage filtert nach `profile.id`. `401` im Betrieb löscht den Token und führt zurück zum Einstieg.
- **Daten:** `scripts/copy_prod_to_dev.sh` kopiert Prod nach Dev (Prod nur gelesen, Rückfrage vor dem Überschreiben, danach Dev-Backend-Neustart über `scripts/deploy.sh` mit Migration; Dev = Checkout des Skripts, Prod = Nachbarordner `koe-prod`). Workflow und Regeln: [CLAUDE.md](CLAUDE.md).

**Logging**
- Eine Zeile pro Request (Methode, Pfad, Status, Dauer) auf stdout; Docker rotiert (`json-file`, 3 × 10 MB). Ansehen per Dozzle.
- `LOG_LEVEL` per Umgebungsvariable (Standard INFO). Texte aus der Spracheingabe nur auf DEBUG. Bibliotheken (`anthropic`, `httpx`) sind gedämpft, damit keine Header/Schlüssel erscheinen.

**Versionierung**
- Einzige Quelle: Datei `VERSION` im Repo-Root (SemVer, ohne „v“).
- Android liest sie in `build.gradle.kts` (`versionName`; `versionCode` = MAJOR·10000 + MINOR·100 + PATCH).
- Backend bekommt sie als Build-Arg `KOE_VERSION` (`app/version.py`, Fallback `dev`).
- Release-Regel: [CLAUDE.md](CLAUDE.md). Änderungen je Version: [CHANGELOG.md](../CHANGELOG.md).

## 3. Architektur der App

Kotlin, Jetpack Compose, `minSdk` 34. Pakete unter `android/app/src/main/java/com/twaldow/koe/`.

| Schicht | Paket | Aufgabe |
|---|---|---|
| UI | `ui/` | Compose-Screens: Haupt-Pager (Fokus-Seite + Ordner), Bearbeiten, Ordner, Einstellungen, Aufnahme |
| ViewModel | `viewmodel/` | Zustand und Aktionen: `MainViewModel`, `FocusViewModel`, `SettingsViewModel`, `VoiceRecordingViewModel` |
| Repository | `data/repository/` | Ein Repository je Bereich (Ordner, Todos, Voice, Settings), wandelt DTOs in Modelle |
| Remote | `data/remote/` | Retrofit-Interface `KoeApi`, `NetworkModule` (Basis-URL aus `local.properties`, Token aus dem `ProfileStore`), DTOs |
| Domain | `domain/` | Modelle (`Todo`, `Folder`), Mapper, Enums |
| Einstellungen | `data/settings/` | Nur lokal: Profil-Code und -Name (DataStore, `ProfileStore`), Theme (DataStore), Widget, Benachrichtigungen, Aufnahme, Labor (SharedPreferences) |
| Hilfen | `util/` | Fehlertexte (`NetworkErrors`), Netz-Status, Kontrast, Gruppierung, App-Shortcut |

- **Datenfluss:** UI → ViewModel → Repository → `KoeApi` → Backend. Die Reihenfolge der Todos bestimmt das Backend, die App sortiert nicht.
- **Optimistic Update:** Abhaken und Einplanen ändern erst die lokale Liste, dann den Server; bei Fehler Rollback plus kurze Snackbar.
- **Fehler:** Eine zentrale Stelle (`describeError`) macht aus Exceptions feste Texte. Hostname, URL oder rohe Fehlertexte erscheinen nie in der UI.
- **Theme:** `ui/theme/` baut aus einer Themedefinition das Material-ColorScheme. Screens nutzen nie Hex-Werte direkt. Drei Themes (`KoeThemes`), jedes mit 6 Farb-Plätzen (`slots`, Familien aus `ColorFamily`); Ordnerfarbe = Platz + Stufe, aufgelöst über `Folder.colorHex` (Compose, via `LocalKoeTheme`) bzw. `colorHexIn(theme)` (Widgets).
- **App-Icon je Theme:** drei `activity-alias` im Manifest (`ArcticIcon`, `PolarSkiesIcon`, `VolcanicGlowIcon`), genau einer aktiv. `util/AppIconSwitcher` schaltet um, aufgerufen von `KoeApplication`, sobald keine Activity mehr sichtbar ist; Schalter in `ThemeSettings`. Intents zeigen direkt auf `MainActivity`, nie auf einen Alias.
- **Animation:** Zentral in `ui/common/Motion.kt`; bei „Animationen entfernen“ im System werden Springs zu kurzen Fades.

**Widgets** (`widget/`, Jetpack Glance)
- Sechs Widgets, je ein `GlanceAppWidget` plus Receiver: Aufnahme, Liste, Dringend, Heute|Morgen, Heatmap und Heatmap klein (`HeatmapWidget` und `HeatmapMiniWidget` teilen die Basis `HeatmapGlanceWidget`: Zellgröße und Spaltenzahl aus `LocalSize`, Tageszahl für `/stats/completions` daraus, Daten in `HeatmapData`, Cache-Schlüssel `heatmap` bzw. `heatmap_mini`; eine Konfigurations-Activity für beide). Gemeinsame Basis: `WidgetGlass` (Glas-Look), `WidgetCommon`, `WidgetConfigScaffold` (Konfiguration in `widget/config/`).
- `RecordTileService`: Quick-Panel-Kachel „Koe Aufnahme“, startet `RecordActivity` per `startActivityAndCollapse(PendingIntent)` (kein `unlockAndRun`). `RecordActivity` ist `showWhenLocked`/`turnScreenOn`; gesperrt gestartet meldet das `VoiceRecordingViewModel` das Ergebnis über `NotificationBuilder` (Kanal „Aufnahme“, privat mit öffentlicher Kurzversion). Nicht gesendeter Text wird in `UnsentRecording` (SharedPreferences) gesichert und über `EXTRA_RESTORE` wiederhergestellt.
- Einstellungen je Widget-Instanz (`appWidgetId`) liegen in `WidgetSettings`.
- Aktualisierung: `WidgetRefresh.all` nach jeder Änderung in der App, dazu `updatePeriodMillis` = 30 min. Das Fokus-Widget wechselt kurz nach dem Tageswechsel per WorkManager von „Morgen“ auf „Heute“; derselbe Job (`FocusRollover`) lädt auch das Heatmap-Widgets neu. Theme- und Heatmap-Einstellungswechsel rufen `WidgetRefresh.all`.
- Widgets laden selbst vom Backend (kein gemeinsamer Cache mit der App).
- **Widget-Cache und Offline-Verhalten** (`WidgetCache.kt`): Fokus-, Listen- und Dringend-Widget speichern nach jedem erfolgreichen Laden ihren Stand lokal (SharedPreferences `widget_cache`, JSON, je Datenschlüssel: Fokus heute/morgen, Liste je Ordner, Dringend je Ordnerauswahl, mit Zeitstempel und Profil-Kennung). Der Cache gehört zum aktuellen Profil und wird bei Login, „Profil wechseln“ und 401 gelöscht (`ProfileStore`). Schlägt das Laden fehl und es gibt einen Cache, zeigt das Widget ihn mit gedämpfter Fußzeile „Stand HH:MM“ (älter als heute: „Stand dd.MM.“); die Abhak-Kreise sind gedimmt, Tippen öffnet die App. Ohne Cache bleibt der ruhige Fehler-Einzeiler. Beim Neuladen bleibt der angezeigte Stand stehen.
- **Automatisches Nachladen:** Jeder Netz-/Serverfehler beim Laden plant `WidgetRetryWorker` (WorkManager, eindeutige One-Time-Work, `KEEP`, Constraint `NetworkType.CONNECTED`, exponentielles Backoff ab 1 min). Er prüft mit `GET /folders`, ob das Backend antwortet (nein → `retry()`), und ruft dann `WidgetRefresh.all` auf; danach endet die Work.

**Benachrichtigungen** (`notifications/`)
- `NotificationScheduler` plant je Typ ein WorkManager-OneTimeWork bis zur nächsten Uhrzeit; `NotificationWorker` → `NotificationRunner` holt Daten vom Backend und baut die Nachricht (`NotificationBuilder`, Sprüche in `NotificationPhrases`).
- Der Button „Erledigt“ läuft über `NotificationActionReceiver`.
- Vier Typen: Dringend morgens (09:00) und mittags (13:00), Planen (20:00), Morgen steht an (21:30). Uhrzeiten einstellbar.

**Aufnahme-Ablauf** (gleich für Hinzufügen-Button und `RecordActivity` von Widget/Shortcut, gemeinsames `VoiceRecordingViewModel`):

```mermaid
sequenceDiagram
  actor U as Nutzer
  participant A as App
  participant S as SpeechRecognizer
  participant B as Backend (FastAPI)
  participant H as Claude Haiku
  U->>A: Button halten / Widget tippen
  A->>S: Aufnahme starten
  S-->>A: Text (live, auf dem Gerät)
  U->>A: Loslassen / Senden
  A->>B: POST /voice-todos/correct
  B->>H: Text korrigieren (+ Ordner, letzte Todos)
  H-->>B: korrigierter Text
  B-->>A: corrected_text, changed
  A->>U: Bestätigung (Text editierbar)
  U->>A: Bestätigen
  A->>B: POST /voice-todos
  B->>H: Text → Todos (JSON)
  H-->>B: Liste von Todos
  B-->>A: created, skipped, created_folders
  A->>U: Ergebnis („2 Todos angelegt“)
```

Bei jedem Fehler bleibt das Transkript erhalten („Erneut senden“).

## 4. Architektur des Backends

FastAPI + SQLAlchemy 2 + PostgreSQL (Python 3.12). Code in `backend/app/`.

| Baustein | Datei | Aufgabe |
|---|---|---|
| Einstieg | `main.py` | App `koe`, Request-Log, `/health`, Start: settings-Zeile seeden; bindet `backend/web/` ohne Auth unter `/web` ein (`StaticFiles`) |
| Web-Ansicht | `../web/` | statische Seite (`index.html`, `styles.css`, ES-Module `app.js`, `api.js`, `theme.js`, `heatmap.js`), kein Build, keine externen Ressourcen; nutzt dieselbe API per Bearer-Token aus localStorage. Farben in `theme.js` spiegeln `ui/theme/` der App |
| Router | `routers/` | `profiles` (`GET`/`PATCH /profiles/me`), `folders`, `todos`, `stats` (`GET /stats/completions`), `voice`, `settings`, `calender` (Stub, 501). Jeder Router hängt über `current_profile` (`auth.py`) am Profil des Bearer-Tokens |
| Models | `models.py` | Tabellen `Profile`, `Folder`, `Todo`, `Completion`, `ServerSettings` |
| Admin | `admin.py`, `profiles.py` | CLI für Profile und gemeinsamer Helfer zum Anlegen (Profil + „Allgemein“ + Token) |
| Schemas | `schemas.py` | Pydantic-Ein-/Ausgabeformate (Validierung) |
| Logik Erledigt | `recurrence.py` | Periodenbeginn und `is_done` (wird beim Lesen berechnet, nichts wird zurückgesetzt) |
| Logik Dringend/Planung | `routers/todos.py`, `serializers.py` | Dringend-Filter, Vorschläge, logischer Tag, `planned_day`, `carried_over`, `carry_over()` (automatisches Übernehmen beim Abruf, Profil-Schalter `auto_carry_over`) |
| Haiku | `claude_client.py` | `parse_transcript` (Text → Todos) und `correct_transcript` (Korrektur), Modell `claude-haiku-5-5` |
| Sonstiges | `color_palette.py`, `version.py`, `logging_setup.py`, `config.py` | Farb-Platz-Konstanten (Platz 1–6, Stufe 1–5, Standard 3/1), Version, Logging, `.env`-Einlesen |

- **Berechnet statt gespeichert:** `is_done`, `days_until_due`, `planned_day`, `carried_over`, `carried_days` entstehen beim Lesen aus `completed_at`, Datum und Settings (Zeitzone, `reset_hour`). Es gibt keinen Reset-Job.
- **Haiku-Aufrufe:** genau zwei Stellen. `/voice-todos` gibt Datum, Ordnernamen und aktuellen Ordner mit und erwartet nur JSON. `/voice-todos/correct` fällt bei Fehler oder Timeout auf den Originaltext zurück.
- **Tests:** `backend/tests/` (pytest, eigene Test-Datenbank über `TEST_DATABASE_URL`); Android: Unit-Tests unter `android/app/src/test/`.

## 5. Projektstruktur

```
Koe - Todo/
├── VERSION                  einzige Versionsquelle
├── CHANGELOG.md             Änderungen je Version
├── README.md                Einstieg, Setup, Deploy
├── scripts/
│   └── deploy.sh            Backend mit aktueller Version bauen und starten (Pi)
├── docs/
│   ├── CLAUDE.md            Arbeitsregeln für Agenten
│   ├── spec-v1.md           gültige Regeln (Datenmodell, API, UI)
│   ├── ARCHITECTURE.md      diese Datei
│   ├── CONTEXT.md           Vision und Entscheidungen
│   ├── PLAN.md              Stand, Nächstes, Geparktes
│   ├── research-android.md  Recherche Seitentaste/Widgets
│   ├── adr/                 Architekturentscheidungen
│   ├── diagrams/            SVG-Diagramme
│   └── refs/                Farb- und Design-Referenzen
├── backend/
│   ├── Dockerfile, docker-compose.yml, requirements.txt
│   ├── app/                 FastAPI-Code (siehe Abschnitt 4)
│   ├── web/                 Web-Ansicht (statisch, unter /web ausgeliefert)
│   └── tests/               pytest
└── android/
    └── app/src/main/
        ├── AndroidManifest.xml
        ├── res/             Layouts, Icons, Widget-Infos, network_security_config
        └── java/com/twaldow/koe/
            ├── MainActivity.kt       Einstieg, Navigation, Deep Links
            ├── ui/                   main, focus, edit, folders, settings, voice, theme, common
            ├── viewmodel/            Zustand je Bereich
            ├── data/                 remote (Retrofit), repository, settings
            ├── domain/               Modelle, Mapper
            ├── widget/               Glance-Widgets (+ config/)
            ├── notifications/        Planung, Worker, Nachrichten
            └── util/                 Fehler, Netz, Kontrast, Shortcut
```

## 6. Diagramme

Ablauf einer Benachrichtigung (lokal, ohne Push-Dienst):

```mermaid
sequenceDiagram
  participant WM as WorkManager (Handy)
  participant R as NotificationRunner
  participant B as Backend (über Tailscale)
  participant U as Nutzer
  Note over WM: je Typ ein OneTimeWork bis zur nächsten Uhrzeit<br/>09:00 / 13:00 Dringend · 20:00 Planen · 21:30 Morgen steht an
  WM->>R: Worker läuft zur Uhrzeit
  alt Dringend (09:00, 13:00)
    R->>B: GET /todos/urgent?within_days=14
  else Morgen steht an (21:30)
    R->>B: GET /todos/urgent?within_days=1
    R->>B: GET /todos/planned?day=tomorrow
  else Planen (20:00)
    Note over R: keine Abfrage, Frage aus dem Spruch-Pool
  end
  B-->>R: Todos (JSON)
  R->>U: Benachrichtigung (nichts offen → keine)
  U->>R: Tippen: Fokus-Seite Morgen · „Erledigt“: POST /todos/{id}/complete
  R->>WM: nächsten Lauf für diesen Typ planen
```


![Benachrichtigung: Backend-Aufruf und Test](diagrams/system_infrastructure/notification-backend-call-and-test-flow.svg)

Zeigt oben den Backend-Aufruf des Workers (`GET /todos/urgent`) und unten, wie pytest dieselbe Route mit einer Test-Datenbank prüft.

## Stolpersteine

Bekannte Ursachen und Lehren, damit sie nicht noch einmal passieren.

**Backend**
- **Todo ohne Datum unsichtbar:** `NOT is_urgent(...)` ergibt bei Todos ohne Deadline `NULL`, nicht `FALSE`, und der Filter wirft sie raus. Lösung: `.is_not(True)`.
- **Schema ohne Alembic:** neue Spalten per `ALTER TABLE … ADD COLUMN IF NOT EXISTS` im Start. Seit v0.5.0 gilt: Schemaänderungen nur als Alembic-Revision.
- **Build-Kontext:** `VERSION` liegt außerhalb von `backend/` (Docker-Kontext). Deshalb reicht `deploy.sh` sie als Build-Arg weiter.
- **Spracheingabe:** Ein Sprachwechsel der Spracherkennung (de/en) brachte nichts. Falsch verstandene Titel korrigiert Haiku mit Kontext (Ordner, letzte Todos), ohne Glossar.
- **Sprach-Todo ohne erkennbaren Ordner:** landet im aktuellen Ordner, sonst im System-Ordner; nie in einem von Haiku geratenen Ordner (Schutz vor Fehlhörern).
- **Logischer Tag statt Kalendertag:** Jede Tageswert-Rechnung (Anker, Haiku-Datum, Einplanen) nimmt `serializers.logical_now`, nie `datetime.now(tz).date()`. Zwischen 00:00 und `reset_hour` liegt der Kalendertag sonst einen Tag voraus (falscher Anker bei Wiederholungen).
- **Haiku-Antwort ist ungeprüfte Eingabe:** `/voice-todos` validiert sie vor dem Speichern (`schemas.HaikuTodo`); ungültige Einträge landen in `skipped` (`invalid_item`), eine unbrauchbare Antwort ergibt 502, Timeout 504. Todos und neue Ordner einer Anfrage werden in einer einzigen Transaktion gespeichert (ein Commit), damit ein Retry keine Teil-Duplikate erzeugt. Zeitgrenzen als Konstanten in `claude_client.py`.

**App**
- **Spracherkennung setzt den Teiltext nach Pausen zurück:** Samsungs Recognizer lässt die Sitzung bei langen Pausen offen und leert den Teiltext (37 → 0 Zeichen); nur der letzte Abschnitt blieb übrig. Lösung: segmentierte Sitzung (`EXTRA_SEGMENTED_SESSION`) und Rückfall, der den Teiltext bei einem Reset vorher in den Puffer hängt. Debug-Logs unter dem Tag `KoeVoice`.
- **Doppelte Navigation → weißer Screen:** schnelles Mehrfachtippen navigierte doppelt. Lösung: Debounce (`NAV_DEBOUNCE_MS`), gilt für Kapsel und Hub.
- **Flackernde Liste:** `onCapabilitiesChanged` feuert bei aktivem VPN ständig. Neu geladen wird nur noch bei `onAvailable`, einmal, nur im Fehlerzustand.
- **Flackern beim Ordnerwechsel:** `isLoading` bei jedem Wechsel zeigte Spinner und alte Liste. Lösung: Cache je Ordner, Ladekreis erst nach 300 ms.
- **Gesten auf der Kapsel:** Tippen, Ziehen und Halten brauchen einen gemeinsamen Pointer-Event-Loop; getrennte Erkenner kollidieren.
- **Zeile ziehen ließ sich nicht begrenzen:** Der Long-Press-Drag auf Todo-Zeilen wurde entfernt; übrig ist nur ein kleiner Press-Effekt.
- **Gesperrte Farbfelder:** Die Kontrastprüfung diente versehentlich als Sperre in der Farbauswahl. Kontrast bestimmt nur noch die Text-/Icon-Farbe, alle Farben sind wählbar.
- **Theme verschob sich mit der Palette:** Theme-Rollen nutzen feste Hex-Werte, nicht die Ordner-Palette.
- **Material3 1.4.0:** Expressive-APIs (`MotionScheme.expressive`, `LoadingIndicator`) sind dort noch `internal`. Eigene Werte in `Motion.kt`, Umstieg ab 1.5.0-alpha prüfen.
- **Hub:** `SharedTransitionLayout`/`sharedBounds` ist experimentell und ohne visuelle Prüfung zu riskant. Stattdessen `AnimatedVisibility` (wächst aus der Kapsel).
- **Wellen-Rand:** ohne Bibliothek `graphics-shapes` (keine neue Abhängigkeit). Der Schatten braucht pro Update eine neue `WavyShape`, sonst wird der Outline-Cache nicht neu berechnet.
- **Stundenauswahl:** 24er-Raster statt Material-`TimePicker`, der immer Minuten anbietet.
- **App-Icon:** Hintergrund vorgerendert statt `layer-list`; Bitmap-Layer schneiden nicht zuverlässig mittig zu und das Foto würde voll dekodiert.
- **Benachrichtigungen:** WorkManager mit zwei Slots je Typ, weil sich ein Worker unter seinem Namen nicht selbst ersetzen kann. Genauigkeit ±15 min, keine Exact-Alarm-Berechtigung nötig.
- **Liste veraltet nach Änderungen außerhalb der App:** Aufnahme-Screen, Widget und Benachrichtigung ändern Todos am `MainViewModel` vorbei. Sie rufen `TodoChanges.changedOutsideApp()`; Main- und Fokus-ViewModel laden daraufhin still neu (`refresh(quiet = true)`), zusätzlich bei `onStart` (gedrosselt auf 2 s). Die ViewModels rufen selbst nur `WidgetRefresh`, sonst entstünde eine Schleife.

**Widgets**
- **Zustand und Laden:** Seite/Ordner stehen im Glance-State, die Daten werden in der Komposition geladen. Ablauf: Zustand schreiben → Daten laden → rendern.
- **Kein echter Blur oder Schatten in Widgets:** Der Glas-Look ist eine einfarbige transparente Fläche (Verläufe und Kreisform wurden wieder entfernt, sie wirkten bläulich und wurden auf hohen Zellen oval).
- **Vorschau in der Widget-Auswahl ist statisch:** zeigt nie das gewählte Glas oder Theme.
- **Glance-`LazyColumn`** hat dieselben Grenzen wie `RemoteViews`-Listen (Elementzahl, Flackern beim Umschalten).
- **Widget ohne Gedrückthalten:** Widgets kennen nur Klicks. Aufnahme per Tippen auf das Widget, nicht per Halten.
- **Aktualisierung ohne WorkManager** (außer Tageswechsel im Fokus-Widget und Nachladen nach einem Ladefehler): `updatePeriodMillis` 30 min reicht als Netz für Änderungen außerhalb der App.
- **Cache-Stand zeigt Rohdaten:** Fristen („noch N Tage“) stammen aus dem Zeitpunkt des Speicherns; die Fußzeile „Stand …“ macht das sichtbar.
- **Lock-Screen-Trigger:** Es gibt keine allgemeine Hardware-Tasten-API; die Samsung-Seitentaste wurde als Auslöser verworfen ([ADR-0001](adr/0001-trigger-method.md)).

## 7. Begriffe

**Thin Client**
Eine App, die selbst nichts speichert und alle Daten bei jeder Ansicht frisch vom Server holt.

**Optimistic Update**
Die Oberfläche ändert sich sofort, bevor der Server geantwortet hat, und wird bei einem Fehler zurückgesetzt.

**REST**
Ein Schnittstellenstil, bei dem man per HTTP (GET, POST, PATCH, DELETE) auf Adressen wie `/todos` zugreift.

**API / Endpunkt**
Die Schnittstelle, über die die App mit dem Backend spricht; ein Endpunkt ist eine einzelne Adresse darin.

**Bearer Token**
Ein geheimer Schlüssel, den die App bei jeder Anfrage im Header mitschickt, damit das Backend sie erkennt. Bei Koe hat jedes Profil seinen eigenen (in der App „Profil-Code“).

**FastAPI**
Ein Python-Framework, mit dem das Backend seine Endpunkte bereitstellt.

**ORM / SQLAlchemy**
Eine Bibliothek, die Python-Klassen auf Datenbanktabellen abbildet, damit man kein rohes SQL schreiben muss.

**Pydantic / Schema**
Beschreibt, wie Ein- und Ausgabedaten aussehen müssen, und prüft sie automatisch.

**Migration**
Eine Änderung am Aufbau der Datenbank, zum Beispiel eine neue Spalte.

**Docker Image**
Ein fertig gebautes Paket aus Programm und Umgebung, aus dem Container gestartet werden.

**Docker Container**
Eine laufende, abgeschottete Instanz eines Images.

**Docker Compose**
Startet mehrere Container (hier Datenbank, Backend, Dozzle) gemeinsam aus einer Konfigurationsdatei.

**Build-Arg**
Ein Wert, der beim Bauen eines Docker-Images hineingereicht wird, zum Beispiel die Versionsnummer.

**Dozzle**
Ein kleines Web-Werkzeug, das die Logs der Docker-Container im Browser anzeigt.

**Healthcheck (`/health`)**
Eine Adresse, die nur „ich lebe“ und die Version zurückgibt.

**Tailscale**
Ein VPN-Dienst, der Handy und Pi in ein privates Netz verbindet, ohne dass der Pi im Internet offen sein muss.

**Tailnet**
Das private Netz aller Geräte, die zu deinem Tailscale-Konto gehören.

**MagicDNS**
Tailscale vergibt Geräten feste Namen, sodass man den Pi per Namen statt per IP erreicht.

**ACL**
Eine Zugriffsregel in Tailscale, die festlegt, wer auf welchen Port welches Geräts zugreifen darf.

**Tag (Tailscale)**
Ein Etikett wie `tag:koe-server`, mit dem man Geräte in ACL-Regeln anspricht.

**Always-on-VPN**
Eine Android-Einstellung, die ein VPN dauerhaft verbunden hält.

**Cleartext (HTTP)**
Unverschlüsselter Verkehr; hier erlaubt, weil Tailscale den Tunnel schon verschlüsselt.

**STT (Speech-to-Text)**
Umwandlung von gesprochener Sprache in Text, hier durch Androids `SpeechRecognizer` auf dem Gerät.

**LLM**
Ein großes Sprachmodell; hier Claude Haiku, das Text in Todos umwandelt.

**Claude Haiku**
Das kleine, schnelle und günstige Claude-Modell, das Koe für Korrektur und Todo-Erkennung nutzt.

**Transkript**
Der erkannte Text einer Sprachaufnahme.

**Jetpack Compose**
Androids modernes Werkzeug, um Oberflächen als Code zu beschreiben.

**ViewModel**
Hält den Zustand eines Bildschirms und überlebt zum Beispiel das Drehen des Geräts.

**Repository**
Eine Klasse, die den Zugriff auf eine Datenquelle (hier das Backend) kapselt.

**Retrofit**
Eine Android-Bibliothek, die aus einer Schnittstellenbeschreibung fertige HTTP-Aufrufe macht.

**DTO**
Ein einfaches Datenobjekt, genau so geformt wie die Antwort des Servers.

**DataStore / SharedPreferences**
Zwei Arten, kleine Einstellungen lokal auf dem Handy zu speichern.

**Glance**
Googles Compose-ähnliche Bibliothek zum Bauen von Home-Screen-Widgets.

**Widget**
Ein kleines Fenster auf dem Startbildschirm, das Daten zeigt oder Aktionen auslöst.

**WorkManager**
Androids System, um Aufgaben zuverlässig zu einem späteren Zeitpunkt auszuführen, auch nach einem Neustart.

**Deep Link**
Ein Absprung, der die App direkt an einer bestimmten Stelle öffnet, zum Beispiel die Morgen-Ansicht.

**Intent (Extra)**
Eine Nachricht zwischen Android-Komponenten; Extras sind mitgegebene Werte.

**App-Shortcut**
Ein Eintrag im Menü, das beim Gedrückthalten des App-Icons erscheint.

**Adaptive Icon**
Ein App-Icon aus Vorder- und Hintergrundebene, das Android je nach Launcher zuschneidet.

**Edge-to-Edge**
Die App zeichnet bis unter Status- und Navigationsleiste.

**Spring (Animation)**
Eine Animation, die wie eine Feder federt und überschwingt statt linear zu laufen.

**Logischer Tag**
Ein Tag, der erst um die `reset_hour` (Standard 04:00) beginnt, damit 02:30 Uhr noch zum Vortag zählt.

**Routine**
Ein wiederkehrendes Todo (täglich, wöchentlich, monatlich).

**Kapsel / Hub**
Die Kopfzeile mit Ordnernamen (Kapsel) und das daraus aufklappende Menü mit Ordnern und Einstellungen (Hub).

**SemVer (Semantic Versioning)**
Versionsnummern der Form MAJOR.MINOR.PATCH, bei denen jede Stelle für eine Art von Änderung steht.

**Git-Tag**
Eine feste Markierung auf einem Commit, hier für jede Version (`v0.4.1`).

**ADR**
Ein kurzes Dokument, das eine Architekturentscheidung samt Begründung festhält.

**Mermaid**
Eine Textsprache, aus der Diagramme in Markdown gezeichnet werden.
