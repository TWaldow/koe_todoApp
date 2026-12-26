# Koe – Todo

„Koe“ (声) ist Japanisch für „Stimme“.

Koe ist eine persönliche, ADHS-freundliche Todo-App für Android. Todos legt man per Sprache an: Button halten, reden, loslassen. Ein Sprachmodell (Claude Haiku) macht daraus einzelne Todos mit Ordner, Deadline und Wiederholung. Widgets zeigen die Todos direkt auf dem Startbildschirm.

Koe ist auch ein Lernprojekt für native Android-Entwicklung (Kotlin, Jetpack Compose).

## Funktionen

- Todos per Sprache oder manuell anlegen, bearbeiten, abhaken.
- Ordner mit Farbe; wiederkehrende (täglich/wöchentlich/monatlich) und einmalige Todos, optional mit Deadline; „Dringend“-Bereich.
- Fokus-Ansicht „Heute | Morgen“ zum Planen des Tages.
- Widgets: Aufnahme, Liste, Dringend, Heute | Morgen.
- Lokale Erinnerungen (dringend, Planen, „Morgen steht an“).
- Web-Ansicht für den PC-Monitor (Lesen und Abhaken), siehe „Web-Ansicht“.
- Hell/Dunkel und wechselbares Farbthema (aktuell „Arctic Mountains“).

Regeln im Detail: [docs/spec-v1.md](docs/spec-v1.md).

## Tech-Stack

- **Android:** Kotlin, Jetpack Compose, Jetpack Glance (Widgets), Retrofit, WorkManager.
- **Backend:** FastAPI (Python), PostgreSQL, Docker Compose auf einem Raspberry Pi 5.
- **Sprache zu Todos:** Android `SpeechRecognizer` (auf dem Gerät) + Claude Haiku (im Backend).
- **Zugriff:** Tailscale (Handy ↔ Pi).

Aufbau, Infrastruktur und Projektstruktur: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Setup

### Tailscale (Fernzugriff)

Die App spricht das Backend immer über Tailscale an, nicht über das lokale WLAN.

- **Pi:** Tailscale installieren und einloggen (`tailscale up`), Tag `tag:koe-server` setzen. Die ACL erlaubt eingehend Port 8000 (App prod) und 8001 (App dev) auf diesem Tag; Port 443 (Dozzle über `tailscale serve`) nur für das Gerät, mit dem man Logs ansieht (siehe „Dozzle“ unten).
- **Handy:** Tailscale-App installieren, einloggen, als Always-on-VPN aktivieren (Android: Einstellungen → VPN → Tailscale → „Immer aktiv“). Die App enthält keine VPN-Logik.
- **MagicDNS-Name** des Pis (z. B. `pi-name.tailnet-xyz.ts.net`) steht im Tailscale-Admin-Dashboard.

### Backend

Auf dem Pi laufen zwei getrennte Umgebungen, jeweils per Docker Compose (Datenbank + API, in Prod zusätzlich Dozzle):

| Umgebung | Checkout | Branch | Port | DB-Port (nur lokal) | Volume |
|---|---|---|---|---|---|
| prod | `~/koe-prod` | `main` | 8000 | 5432 | `backend_pgdata` |
| dev | `~/koe-dev` | `dev` | 8001 | 5433 | `koe-dev_pgdata` |

#### Einrichtung (einmalig pro Checkout)

```
git clone <repo-url> ~/koe-prod            # Branch main (Standard)
git clone -b dev <repo-url> ~/koe-dev
cp backend/.env.example backend/.env       # in jedem Checkout, dann Werte setzen
```

In `backend/.env` die Umgebungs-Werte setzen (Prod- und Dev-Block stehen kommentiert in `.env.example`: `KOE_ENV`, `COMPOSE_PROJECT_NAME`, `BACKEND_PORT`, `DB_PORT`, `PGDATA_VOLUME`, `COMPOSE_PROFILES`). `API_TOKEN` braucht nur noch die Migration 0002 (der Token wird zum Token des Startprofils „Terry“); Dev bekommt einen eigenen Wert. Der Ordner heißt `koe-prod` statt `backend`, deshalb setzt `COMPOSE_PROJECT_NAME=backend` den bisherigen Projektnamen fest.

**Volume-Check (Prod, vor dem ersten Start mit Compose-Änderung):** Prod muss sein bestehendes Datenvolume weiterverwenden, sonst startet es mit leerer Datenbank.

```
docker volume ls          # das Prod-Volume heißt normalerweise backend_pgdata
```

Heißt es anders, den Namen als `PGDATA_VOLUME` in die Prod-`.env` eintragen. Vorher ein Backup ziehen: `docker compose exec -T db pg_dump -U <user> <db> > ~/koe-backup.sql`.

#### Deploy

```
git pull
bash scripts/deploy.sh      # im jeweiligen Checkout
```

Das Skript liest `VERSION`, gibt Version und `KOE_ENV` aus, baut das Image `koe-backend-<env>:vX.Y.Z` und startet die Dienste. Beim Containerstart läuft vor uvicorn `app/db_migrate.py` (Alembic).

**Erster Start mit Alembic (Prod):** Die bestehende Datenbank hat Tabellen, aber keine `alembic_version`. `db_migrate` erkennt das, stempelt sie auf die Baseline `0001` (es wird nichts neu angelegt) und führt danach `upgrade head` aus. Voraussetzung: Prod lief vorher mit v0.4.7, damit alle Spalten der Baseline schon existieren. Im Startlog (Dozzle) erscheinen „stamp 0001“ und „Datenbank ist aktuell“. Weitere Starts führen nur noch `upgrade head` aus.

Prüfen: `curl http://<magicdns-name>:8000/health` (dev: `:8001`) liefert `{"status":"ok","version":"X.Y.Z","env":"prod"}` (vom Pi und vom Handy-Browser bei aktivem Tailscale). Logs: Dozzle (siehe unten, nur über Tailscale).

**Prod-Daten nach Dev kopieren** (Migrationen vor einem Release testen): `bash ~/koe-dev/scripts/copy_prod_to_dev.sh`. Es liest Prod nur (`pg_dump`), fragt vor dem Überschreiben nach, leert die Dev-DB, spielt den Dump ein und startet das Dev-Backend neu (dabei läuft die Migration).

**Migrationen: Schema prüfen:** `docker compose exec backend python -m app.schema_check` vergleicht die Datenbank mit den Modellen (fehlende Tabellen, Spalten, Constraints, Indizes, auch Check-Constraints) und beendet sich mit Exit-Code 1, wenn etwas abweicht. Wichtig bei Datenbanken aus der Zeit vor Alembic, deren Constraints fehlen können.

#### Dozzle (Logs) über Tailscale

Dozzle läuft nur mit dem Compose-Profil `logs` (`COMPOSE_PROFILES=logs`, nur in der Prod-`.env`) und sieht ohnehin alle Container des Pis, auch die der Dev-Umgebung. Es lauscht nur auf `127.0.0.1:8080` des Pis (nicht im LAN erreichbar) und läuft ohne Anmeldung, der Schutz ist allein die Tailscale-ACL. Im Tailnet wird es per `tailscale serve` (HTTPS über MagicDNS) veröffentlicht. Voraussetzung im Tailscale-Admin: MagicDNS und HTTPS-Zertifikate aktiv; Tailscale-Version mit `tailscale version` prüfen (Befehl unten gilt ab 1.52).

```
sudo tailscale serve --bg --https=443 http://127.0.0.1:8080   # einrichten (einmalig, bleibt nach Neustart)
tailscale serve status                                         # prüfen
sudo tailscale serve --https=443 off                           # nur diese Freigabe entfernen
```

Danach: `https://<magicdns-name>/` im Browser eines Tailnet-Geräts. Ältere Tailscale-Versionen (< 1.52) nutzen `tailscale serve https / http://127.0.0.1:8080`. Die ACL muss für das Gerät, das die Logs ansieht, Port 443 auf `tag:koe-server` erlauben (zusätzlich zu den Ports 8000 und 8001 der Apps).

#### Profile (Admin-CLI)

Jedes Gerät/jede Person hat ein Profil mit eigenen Ordnern und Todos; es gibt keinen API-Endpunkt zum Anlegen. Auf dem Pi, im jeweiligen Checkout (`~/koe-prod/backend` bzw. `~/koe-dev/backend`):

```
docker compose exec backend python -m app.admin create-profile "Name"   # Profil + „Allgemein“; gibt den Token EINMAL aus
docker compose exec backend python -m app.admin list-profiles
docker compose exec backend python -m app.admin rotate-token "Name"     # neuer Token, der alte ist sofort ungültig
docker compose exec backend python -m app.admin seed-demo [--name Demo] [--reset]   # Demo-Profil für Screenshots
```

Den Token trägt die Person in der App unter „Profil-Code eingeben“ ein.

`seed-demo` legt das Profil „Demo“ an (falls es fehlt; Token wird einmal ausgegeben) und füllt es mit Beispieldaten: 6 Ordner, rund 30 Todos (Routinen, Fristen, Heute/Morgen-Planung) und eine Erledigt-Historie der letzten 13 Wochen. Alle Datumswerte hängen am heutigen logischen Tag. Hat das Profil schon Daten, bricht der Befehl ab; mit `--reset` werden nur Ordner, Todos und Erledigungen dieses Profils ersetzt, andere Profile bleiben unberührt.

**Nach dem Update auf v0.5.0:** Die Migration 0002 macht den bisherigen `API_TOKEN` zum Token des Profils „Terry“ und ordnet alle vorhandenen Daten zu. Den eigenen Token einmal in der App eingeben; auf dem Pi abrufbar per `grep API_TOKEN backend/.env`.

Lokal entwickeln (ohne Docker): `cd backend`, `python -m app.db_migrate`, dann `uvicorn app.main:koe --host 0.0.0.0 --port 8000`. Tests: `pytest` im Ordner `backend/tests` (legen das Schema selbst an, ohne Alembic).

### Web-Ansicht

Das Backend liefert unter `/web` eine Ansicht für den PC-Monitor aus (statische Dateien aus `backend/web/`, kein Build-Schritt). Adresse: `http://<magicdns-name>:8000/web/` (Prod) bzw. `:8001/web/` (Dev), im Tailnet. Beim ersten Öffnen den Profil-Code eingeben (derselbe wie in der App); er wird im Browser gespeichert, „Abmelden“ löscht ihn. Die Seite zeigt Ordner, Heute, Morgen, Routinen, Dringend und die Heatmap und erlaubt Abhaken; Anlegen und Bearbeiten gibt es nur in der App. Nach dem Update: Pi-Deploy (`bash scripts/deploy.sh`), da `backend/web/` ins Image kopiert wird.

### Android-App

1. `android/local.properties.example` nach `android/local.properties` kopieren und ausfüllen:
   - `sdk.dir`: Pfad zum Android SDK
   - `koe.baseUrl`: `http://<pi-name>.<tailnet>.ts.net:8000/` (Prod; Alternativen für Emulator oder LAN stehen auskommentiert in der Datei)
   - `koe.devBaseUrl` (Port 8001): für die Dev-App
   - Der Token steht nicht mehr in `local.properties`: die App fragt ihn beim ersten Start ab (Profil-Code, siehe „Profile“).
2. Gerät per USB oder drahtlosem Debugging verbinden (`adb devices`).
3. Bauen und installieren. Es gibt zwei Flavors: `prod` (App „Koe“) und `dev` (App „Koe Dev“, Paket `com.twaldow.koe.dev`, zeigt ein „DEV“-Badge). Beide lassen sich parallel installieren.
   ```
   cd android
   ./gradlew :app:assembleProdDebug      # oder :app:assembleDevDebug
   adb install -r app/build/outputs/apk/prod/debug/app-prod-debug.apk
   adb install -r app/build/outputs/apk/dev/debug/app-dev-debug.apk
   ```
   Oder in Android Studio „Run“ mit der Build-Variante `prodDebug` bzw. `devDebug` (Build Variants).

4. Beim ersten Start „Profil-Code eingeben“ (Token aus der Admin-CLI). Wechseln: Einstellungen → „Profil wechseln“.

APK für die Weitergabe bauen: `powershell -File scripts\build_apk.ps1` (baut `assembleProdDebug` und legt `releases/Koe-<VERSION>.apk` ab; der Ordner ist gitignored).

Tests: `cd android && ./gradlew :app:testProdDebugUnitTest`.

## Versionierung

[Semantic Versioning](https://semver.org/) (`MAJOR.MINOR.PATCH`, Tags `vX.Y.Z`). Einzige Quelle ist `VERSION` im Repo-Root; Android und Backend lesen daraus. Bei jedem Merge auf `main`: `VERSION` erhöhen, [CHANGELOG.md](CHANGELOG.md) ergänzen, Release-Commit `release: vX.Y.Z – <kurz>`, Tag setzen und pushen.

## Dokumentation

- [docs/spec-v1.md](docs/spec-v1.md): gültige Regeln (Datenmodell, API, UI)
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): Architektur, Infrastruktur, Projektstruktur, Begriffe
- [docs/CONTEXT.md](docs/CONTEXT.md): Vision und Entscheidungen
- [docs/PLAN.md](docs/PLAN.md): Stand, Nächstes, Geparktes
- [docs/CLAUDE.md](docs/CLAUDE.md): Arbeitsregeln für Agenten

## Bildquellen

- Theme-Hintergrund „Arctic Mountains“ (`android/app/src/main/res/drawable-nodpi/theme_arctic_mountains.webp`): Quelle Unsplash, Link fehlt noch.
- App-Icon (vorläufig): Zeichen 声 aus **Noto Sans JP** (Medium), SIL Open Font License 1.1 ([Quelle](https://github.com/google/fonts/tree/main/ofl/notosansjp)), als Vektorpfad in `ic_launcher_foreground.xml` und `ic_stat_koe.xml`; Hintergrund = abgedunkeltes Theme-Foto.

## Copyright

Copyright (c) 2026 Terry-Wells Waldow. Alle Rechte vorbehalten. Der Quellcode darf ohne ausdrückliche schriftliche Erlaubnis nicht kopiert, verändert, verbreitet, veröffentlicht oder kommerziell genutzt werden, siehe [LICENSE](LICENSE). Lizenzen von Drittbibliotheken und Schriften bleiben davon unberührt.

## Status

In Entwicklung, persönliches Projekt.
