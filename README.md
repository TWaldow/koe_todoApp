# Koe – Todo

"Koe" ist japanisch und bedeutet ünersetzt "Stimme"

Eine persönliche, ADHS-freundliche Todo-App für Android, bei der Todos vor allem per Sprache angelegt werden sollen.

## Warum

Todos festzuhalten scheitert oft am Moment selbst: Der Gedanke ist da, aber App öffnen, tippen und einsortieren sind dann doch zu viele Schritte
Koe reduziert das auf einen Handgriff: Button gedrückt halten, reden, loslassen. Den Rest übernimmt die App. Sie zerlegt das Gesagte in einzelne Todos, sortiert sie in Ordner ein und erkennt Deadlines und Wiederholungen.
Bei der App spielen die Widgets eine besondere Rolle. Todos einsehen zu können, soll der Schritt, in die App zu gehen gemieden werden, in dem die Todos direkt auf dem Homescreen angezeigt werdne können.
Geplant ist auch ein Widget für das anlegen der Todos via Sprachaufnahme.

Koe ist außerdem ein eigenständiges Lernprojekt, um native Android-Entwicklung mit Kotlin und Jetpack Compose zu lernen.

## Funktionen (v1)

- **Todos per Sprache anlegen:** gedrückt halten zum Aufnehmen, hochschieben zum Fixieren, loslassen zum Absenden. Ein Sprachmodell macht aus dem Gesagten strukturierte Todos.
- **Manuell anlegen und bearbeiten** über ein Formular
- **Ordner** mit eigener Farbe, z. B. Allgemein, Wunschliste, IT-Ideen, Einkaufsliste
- **Wiederkehrende Todos** (täglich, wöchentlich, monatlich), die sich automatisch wieder öffnen und angezeigt werden
- **Einmalige Todos**, optional mit Deadline
- **Wichtige Todos** werden farbig hervorgehoben
- **Dringend-Bereich** für wichtige Todos, deren Deadline bald fällig oder schon überschritten ist
- **Home-Screen-Widgets:** Todo-Liste zum Abhaken und ein Aufnahme-Button
- **Light und Dark Mode**, dazu ein wechselbares Farbthema (aktuell „Arctic Mountains“)

## Geplant

- Feste Termine direkt in den Kalender eintragen
- Aufnahme über die Seitentaste des Handys (Eventuell nicht nötig durch Aufnahme Widget)
- Unteraufgaben, Bearbeiten per Sprache (unklar ob notwendig), weitere Wiederholungsmuster (z. B. bestimmte Wochentage)
- anlegen von Ordnern auch via Sprache sowie das zu ordnen der Todos in Ordner via Sprache

## Bildquellen

- Theme-Hintergrundbild „Arctic Mountains“ (`android/app/src/main/res/drawable-nodpi/
  theme_arctic_mountains.webp`): Quelle Unsplash, Link nachtragen.
- App-Icon (vorläufig): Zeichen 声 aus **Noto Sans JP** (Medium), SIL Open Font License 1.1
  (<https://github.com/google/fonts/tree/main/ofl/notosansjp>), als Vektorpfad in
  `ic_launcher_foreground.xml`/`ic_stat_koe.xml`; Hintergrund = abgedunkeltes Theme-Foto
  (`ic_launcher_background.webp`).

## Tech-Stack

- **Android:** Kotlin, Jetpack Compose, Jetpack Glance (Widgets)
- **Backend:** FastAPI (Python), PostgreSQL, Docker Compose auf einem Raspberry Pi 5
- **Sprache zu Todos:** Android SpeechRecognizer + Claude API

## Projektstruktur

```
backend/   FastAPI-Server, Datenbank, Docker-Setup
android/   Android-App und Widgets
```

## Setup

### Tailscale (Fernzugriff)

Die App spricht das Backend immer über Tailscale an, nicht übers lokale WLAN.

- Auf dem Pi: Tailscale installieren und einloggen (`tailscale up`), Tag
  `tag:koe-server` setzen. Die Tailscale-ACL erlaubt eingehend nur Port 8000
  auf diesem Tag.
- Auf dem Handy: Tailscale-App installieren, einloggen, als Always-on-VPN
  aktivieren (Android-Einstellungen -> VPN -> Tailscale -> "Immer aktiv").
  Die App selbst enthält keine VPN-Logik.
- MagicDNS-Name des Pis (z. B. `pi-name.tailnet-xyz.ts.net`) im Tailscale-
  Admin-Dashboard nachsehen.

### Backend starten

```
cd backend
uvicorn app.main:app --host 0.0.0.0 --port 8000
```

(`backend/.env` muss existieren, siehe Kommentare darin für die nötigen Werte.)

`--host 0.0.0.0` ist wichtig, sonst ist der Server nur vom Pi selbst erreichbar, nicht
über Tailscale vom Handy.

Erreichbarkeit prüfen: `curl http://<magicdns-name>.ts.net:8000/health` sollte
`{"status":"ok"}` liefern - einmal vom Pi selbst, einmal vom Handy-Browser aus (bei
aktivem Tailscale-VPN).

### Android-App bauen und installieren

1. `android/local.properties.example` nach `android/local.properties` kopieren und ausfüllen:
   - `sdk.dir`: Pfad zum Android SDK
   - `koe.baseUrl`: `http://<pi-name>.<tailnet>.ts.net:8000/` (Notfall ohne
     Tailscale oder Emulator: siehe auskommentierte Alternativen in der Datei)
   - `koe.apiToken`: muss zu `API_TOKEN` in `backend/.env` passen
2. Gerät per USB oder drahtlosem Debugging verbinden (`adb devices` muss es zeigen; bei
   WLAN-Debugging ggf. `adb mdns services` zur Fehlersuche, falls die Verbindung abreißt).
3. Bauen und installieren:
   ```
   cd android
   ./gradlew :app:assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
   Oder einfach über Android Studio "Run" auf das verbundene Gerät.

Auf dem Handy muss Tailscale als Always-on-VPN aktiv sein (Thin Client - die App lädt
bei jeder Aktion frisch vom Backend, es gibt keinen Offline-Modus).

### Tests

```
cd android
./gradlew :app:testDebugUnitTest
```

## Version & Deploy

Versionierung nach [Semantic Versioning](https://semver.org/) (`MAJOR.MINOR.PATCH`, Tags mit
`v`-Präfix). Einzige Versionsquelle ist `VERSION` im Repo-Root; Android (`versionName`/
`versionCode`) und Backend (Image-Tag, `GET /health`, Startup-Log) lesen daraus. Regel: bei
jedem Merge/Push auf `main` wird `VERSION` erhöht (PATCH, außer eine Nummer wurde genannt
oder es ist ein neuer Feature-Block → MINOR), `CHANGELOG.md` ergänzt, ein Release-Commit
erstellt und ein Tag `vX.Y.Z` gesetzt und gepusht.

Deploy auf dem Pi: `git pull`, dann `./scripts/deploy.sh` (baut und startet das Backend mit
der aktuellen Version). Version prüfen: `curl http://<pi>:8000/health` (Feld `version`) oder
die Startup-Logzeile in Dozzle.

## Status

In Entwicklung. Persönliches Projekt, eine Veröffentlichung als Open Source ist angedacht.

Umgesetzt: Ordner/Todos anzeigen (Hauptscreen mit Swipe, Dringend/Wiederkehrend/Einmalig),
Abhaken mit Rückgängig-Snackbar, Bearbeiten/Löschen-Formular, Ordnerverwaltung,
Sprachaufnahme über den Hinzufügen-Button (SpeechRecognizer de-DE -> `/voice-todos`).
Nicht umgesetzt: Home-Screen-Widgets (Slice 3), Kalender-Anbindung, `/settings`
(Backend liefert dafür bewusst `501`).

Fernzugriff über Tailscale (Always-on-VPN auf dem Handy, MagicDNS-Name statt LAN-IP).
