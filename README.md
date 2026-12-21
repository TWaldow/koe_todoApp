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

- **Pi:** Tailscale installieren und einloggen (`tailscale up`), Tag `tag:koe-server` setzen. Die ACL erlaubt eingehend Port 8000 (App) auf diesem Tag; Port 443 (Dozzle über `tailscale serve`) nur für das Gerät, mit dem man Logs ansieht (siehe „Dozzle“ unten).
- **Handy:** Tailscale-App installieren, einloggen, als Always-on-VPN aktivieren (Android: Einstellungen → VPN → Tailscale → „Immer aktiv“). Die App enthält keine VPN-Logik.
- **MagicDNS-Name** des Pis (z. B. `pi-name.tailnet-xyz.ts.net`) steht im Tailscale-Admin-Dashboard.

### Backend

Auf dem Pi läuft das Backend per Docker Compose (Datenbank, API, Dozzle). `backend/.env` muss existieren (Werte siehe Kommentare darin: u. a. `API_TOKEN`, `ANTHROPIC_API_KEY`, Postgres-Zugang).

```
git pull
bash scripts/deploy.sh
```

Das Skript liest `VERSION`, baut das Image `koe-backend:vX.Y.Z` und startet alle Dienste.

Prüfen: `curl http://<magicdns-name>:8000/health` liefert `{"status":"ok","version":"X.Y.Z"}` (vom Pi und vom Handy-Browser bei aktivem Tailscale). Logs: Dozzle (siehe unten, nur über Tailscale).

#### Dozzle (Logs) über Tailscale

Dozzle lauscht nur auf `127.0.0.1:8080` des Pis (nicht im LAN erreichbar) und läuft ohne Anmeldung, der Schutz ist allein die Tailscale-ACL. Im Tailnet wird es per `tailscale serve` (HTTPS über MagicDNS) veröffentlicht. Voraussetzung im Tailscale-Admin: MagicDNS und HTTPS-Zertifikate aktiv; Tailscale-Version mit `tailscale version` prüfen (Befehl unten gilt ab 1.52).

```
sudo tailscale serve --bg --https=443 http://127.0.0.1:8080   # einrichten (einmalig, bleibt nach Neustart)
tailscale serve status                                         # prüfen
sudo tailscale serve --https=443 off                           # nur diese Freigabe entfernen
```

Danach: `https://<magicdns-name>/` im Browser eines Tailnet-Geräts. Ältere Tailscale-Versionen (< 1.52) nutzen `tailscale serve https / http://127.0.0.1:8080`. Die ACL muss für das Gerät, das die Logs ansieht, Port 443 auf `tag:koe-server` erlauben (zusätzlich zu Port 8000 der App).

Lokal entwickeln (ohne Docker): `cd backend`, dann `uvicorn app.main:koe --host 0.0.0.0 --port 8000`. Tests: `pytest` im Ordner `backend/tests`.

### Android-App

1. `android/local.properties.example` nach `android/local.properties` kopieren und ausfüllen:
   - `sdk.dir`: Pfad zum Android SDK
   - `koe.baseUrl`: `http://<pi-name>.<tailnet>.ts.net:8000/` (Alternativen für Emulator oder LAN stehen auskommentiert in der Datei)
   - `koe.apiToken`: muss zu `API_TOKEN` in `backend/.env` passen
2. Gerät per USB oder drahtlosem Debugging verbinden (`adb devices`).
3. Bauen und installieren:
   ```
   cd android
   ./gradlew :app:assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
   Oder in Android Studio „Run“.

Tests: `cd android && ./gradlew :app:testDebugUnitTest`.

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

## Status

In Entwicklung, persönliches Projekt. Eine Veröffentlichung als Open Source ist angedacht.
