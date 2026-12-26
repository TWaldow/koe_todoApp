# Changelog

Format in Anlehnung an [Keep a Changelog](https://keepachangelog.com/), Versionierung nach
[Semantic Versioning](https://semver.org/). Siehe docs/CLAUDE.md "Versionierung" für die Regel,
wann welcher Teil der Version steigt.

## v0.5.6 – 2026-12-26

> **Hinweis zum Update:** Pi-Deploy nötig (Web-Dateien im Image), keine Migration.

### Behoben
- **Web-Ansicht:** stürzte beim Öffnen von Heute, Morgen und den Listen ab („can't convert null to object“); Überschriften und leere Listen sind jetzt null-sicher.

## v0.5.5 – 2026-12-26

> **Hinweis zum Update:** Pi-Deploy nötig (Migration `0006`, das Image enthält jetzt `backend/web/`). Vorher ein Backup der Datenbank (`pg_dump`), danach `docker compose exec backend python -m app.schema_check` (Exit-Code 0 erwartet). Die Web-Ansicht liegt unter `:8000/web/` (Dev `:8001/web/`). Die App muss neu installiert werden.

### Neu
- **Unerledigtes automatisch übernehmen:** Neuer Schalter pro Profil (Einstellungen → Tag & Fristen, Standard aus). Ist er an, bleiben offene, für heute geplante Todos nach dem Tageswechsel für den neuen Tag geplant; in Heute und im Fokus-Widget steht „von gestern“ bzw. „seit N Tagen“. Backend: Migration `0006` (`profiles.auto_carry_over`, `todos.carried_since`), `PATCH /profiles/me`, Felder `carried_since`/`carried_days`; die Übernahme geschieht beim Abruf, ohne Cron.
- **Web-Ansicht für den PC:** Das Backend liefert unter `/web` eine Ansicht für den Monitor aus (ohne Build, ohne externe Ressourcen). Anmeldung mit dem Profil-Code, Seitenleiste mit Heute, Morgen, Routinen und Ordnern, Liste wie in der App, rechts Dringend und Heatmap; Abhaken und Haken entfernen; drei Themes mit Hell/Dunkel/System; stilles Neuladen alle 60 s und beim Fokussieren. Anlegen und Bearbeiten folgen später.
- **Fokus Morgen:** Einplanen sieht nicht mehr wie Abhaken aus: Vorschläge, „Alle offenen“ und „Schon für heute geplant“ haben einen Plus-Kreis statt Häkchen; ein angetipptes Todo wandert nach oben in „Für morgen geplant“ (dort normale Checkbox, Wischen entfernt mit „Rückgängig“).
- **Heatmap (klein):** zweites Heatmap-Widget (1×1, nicht skalierbar) mit den letzten 5 Wochen als reine Kästchen, gleiche Farben, Stufen, Cache und Aktualisierung wie das große; Eintrag „Heatmap (klein)“ im Sheet „Widget hinzufügen“.

### Geändert
- **Heatmap in der App:** Wochentagskürzel „Di“, „Do“, „Sa“ links neben dem Raster (Zeile 2, 4, 6); im großen Heatmap-Widget nur, wenn bei der Größe genug Platz ist.
- **Aufnahme-Widget:** Das Mikrofon nutzt die Akzentfarbe des aktiven Themes (hell auf Weißem, dunkel auf Schwarzem Glas) statt festem Blau.
- **Dringend-Widget:** Überschrift „Dringend“ in der Warnfarbe des Themes, Todo-Text größer und fetter.

### Behoben
- **Heatmap-Widget (4×2):** Das Raster passt jetzt immer in die Breite (Zellgröße = Minimum aus Höhe und Breite, ganze dp, Sicherheitsrand) und ist rechtsbündig; die aktuelle Woche ist immer sichtbar, ältere fallen links weg. Zusätzlich ein eigener Cache je Heatmap-Widget.

### Intern
- Alembic `0006`: `profiles.auto_carry_over` und `todos.carried_since`; `PATCH /profiles/me`; Hilfsfunktion `carry_over()` in `serializers.py`.
- `backend/web/` (statische Dateien) wird per `StaticFiles` unter `/web` ausgeliefert und im Dockerfile ins Image kopiert.

## v0.5.4 – 2026-12-22

> **Hinweis zum Update:** Pi-Deploy nötig (Migration `0005`). Vorher ein Backup der Datenbank (`pg_dump`), danach `docker compose exec backend python -m app.schema_check` (Exit-Code 0 erwartet). Die App muss neu installiert werden.

### Neu
- **Drei Themes:** Arctic Mountains (neue, klarere Palette ersetzt die alte), Polar Skies und Volcanic Glow, alle in der Theme-Auswahl mit Bild und Name in Landessprache. Bilder `theme_polar_skies.webp` und `theme_volcanic_glow.webp`.
- **Farb-Plätze:** Eine Ordnerfarbe ist Platz 1–6 + Stufe 1–5. Jedes Theme legt für die 6 Plätze je eine Farbfamilie fest, Platz 6 ist die Heatmap-Farbe. Beim Themewechsel wechseln die Ordnerfarben mit. Die Farbauswahl zeigt die 6 Plätze des aktiven Themes.
- **App-Icon je Theme (optional):** Schalter „App-Icon an Theme anpassen“ in den Einstellungen (Standard aus). Umschaltung per `activity-alias`, erst wenn die App in den Hintergrund geht; bei aus immer das Arctic-Icon.
- **Heatmap-Widget** (2×2, in der Breite ziehbar bis 4×2): dieselbe Heatmap wie auf der Fokus-Seite mit Theme-Farben und den Schwellen aus den Heatmap-Einstellungen, Spaltenzahl aus der Breite, Monatskürzel, Fußzeile „N erledigt“, Glas-Stil pro Instanz. Cache und Nachladen wie die anderen Daten-Widgets, Tippen öffnet die Fokus-Seite, Eintrag „Heatmap“ im Sheet „Widget hinzufügen“.
- **Admin-Befehl `seed-demo`** (`python -m app.admin seed-demo [--name Demo] [--reset]`): füllt ein Demo-Profil mit Beispieldaten für Screenshots (6 Ordner mit Farb-Plätzen 1–6, Routinen, Fristen, Heute/Morgen-Planung, Erledigt-Historie der letzten 13 Wochen), alles relativ zum heutigen logischen Tag und in einer Transaktion. Ändert nur dieses Profil.

### Geändert
- **API:** `color_slot` (1–6) ersetzt `color_family` bei Ordnern (Standard 3, Stufe 1, auch bei Ordnern per Sprache). Das Backend kennt keine Hex-Werte mehr. Alembic `0005` übernimmt die Daten (abyss→1, slate→2, steel→3, mist→4, ice→5, aurora→6) und entfernt `color_family` samt Constraint `folder_color_family_valid`.

### Intern
- `migrate_folder_colors.py` entfernt, `color_palette.py` auf Platz-Konstanten reduziert. Der Launcher-Eintrag liegt jetzt in drei `activity-alias` statt in `MainActivity`.

## v0.5.3 – 2026-12-22

> **Hinweis zum Update:** Pi-Deploy nötig (Migration `0004`). Vorher ein Backup der Datenbank (`pg_dump`), danach `docker compose exec backend python -m app.schema_check` (Exit-Code 0 erwartet). Die App muss neu installiert werden.

### Neu
- **Neue Farbfamilie `aurora`** (Polarlicht-Türkis, Grundfarbe `#14B8A6`, fünf Stufen) als sechste Ordnerfarbe wählbar. Backend: Palette erweitert, Alembic-Revision `0004` erweitert den Check-Constraint `folder_color_family_valid` (Downgrade setzt Ordner mit `aurora` auf `steel`/1).

### Geändert
- **Heatmap-Farbe pro Theme:** `ThemeRoles.heatmapBase` ist durch `heatmapFamily` ersetzt, Arctic Mountains nutzt `aurora` (Hell und Dunkel gleich). Stufe 4 ist die Grundfarbe, Stufe 1–3 mischen sie mit dem Theme-Hintergrund zu ca. 30 / 55 / 78 % Deckkraft (hell: heller, dunkel: dunkler). Legende auf der Fokus-Seite und in den Heatmap-Einstellungen nutzen dieselbe Berechnung.

### Behoben
- Migration 0004 auf älteren Datenbanken (aus der Zeit vor Alembic): Der Constraint `folder_color_family_valid` fehlte dort, die Migration brach ab. Sie löscht ihn jetzt mit `IF EXISTS` und zieht fehlende Check-Constraints aus 0001 nach (nur wenn sie fehlen; ungültige Bestandsdaten werden vorher auf Standardwerte gesetzt).

### Intern
- Neues Hilfsskript `python -m app.schema_check`: vergleicht die Datenbank mit den Modellen (inkl. Check-Constraints), Exit-Code 1 bei Abweichungen. Migrationsregel in `docs/CLAUDE.md` ergänzt.

## v0.5.2 – 2026-12-22

> **Hinweis:** v0.5.1 nicht verwenden (App ließ sich nicht bauen). Kein Pi-Deploy nötig, nur die App neu installieren.

### Behoben
- Build-Fehler in den Heatmap-Farben aus v0.5.1: `colorToHSL`/`HSLToColor` kommen jetzt aus `androidx.core.graphics.ColorUtils`.

## v0.5.1 – 2026-12-22

> **Hinweis zum Update:** kein Pi-Deploy nötig (Backend unverändert), nur die App neu installieren.

### Geändert
- **Heatmap-Farben aus einer Theme-Grundfarbe:** Statt vier fester Farben je Modus hat jedes Theme nur noch eine Grundfarbe (`heatmapBase`, bei Arctic Mountains das Eisblau `#C1E8FF`); die vier Stufen werden daraus berechnet (gleicher Farbton, nur dunkler). Hellmodus: Stufe 1 = Grundfarbe, Stufe 4 am dunkelsten; Dunkelmodus umgekehrt.
- **Legende:** unter der Heatmap auf der Fokus-Seite zeigt „Weniger ▢▢▢▢▢ Mehr“ die leere Zelle und die vier Stufen. Die Heatmap-Einstellungen nutzen dieselbe Farbberechnung.

### Intern
- Neues Skript `scripts/build_apk.ps1` (baut `assembleProdDebug`, legt `releases/Koe-<VERSION>.apk` ab); `backend/backups/` und `releases/` sind gitignored.

## v0.5.0 – 2026-12-22

> **Hinweis zum Update**
> - **Pi-Deploy nötig** (Backend und App geändert).
> - **Migrationen 0001–0003** laufen automatisch beim Start (`0001` stempelt die bestehende Prod-DB, `0002` Profile, `0003` Erledigt-Historie).
> - **Prod-Umstellung auf das neue Compose-Setup:** `~/koe-prod` (Branch `main`) mit eigener `.env` (Block „prod“ aus `backend/.env.example`: Port 8000, `KOE_ENV=prod`, eigenes DB-Volume), Details im README („Backend“). `API_TOKEN` bleibt für Migration 0002 gesetzt.
> - **Token einmal in der App eingeben:** der bisherige `API_TOKEN` gehört danach zum Profil „Terry“. Gradle-Tasks heißen jetzt `assembleProdDebug`/`assembleDevDebug`.

### Neu
- **Umgebungen prod/dev und Alembic (Infrastruktur, keine neuen Features):**
  - Zwei Umgebungen auf dem Pi (`~/koe-prod` auf `main`, `~/koe-dev` auf `dev`) mit eigener `.env`, eigenem Port (8000/8001), eigener Datenbank und eigenem Token. `KOE_ENV` (`prod|dev`), `/health` liefert `env`, Startlog „Koe Backend vX (env)“.
  - Datenbank-Schema per Alembic: Baseline `0001` bildet das bisherige Schema ab, `app/db_migrate.py` läuft vor uvicorn (stempelt eine bestehende Datenbank auf `0001`, danach `upgrade head`). `create_all` und die `ALTER … IF NOT EXISTS` im Backend sind entfernt.
  - `docker-compose.yml` parametrisiert (`BACKEND_PORT`, `DB_PORT`, `PGDATA_VOLUME`, Dozzle nur mit Profil `logs`), neue `backend/.env.example`, `scripts/copy_prod_to_dev.sh` (Prod-DB nach Dev kopieren).
  - Android: Product Flavors `prod` und `dev` („Koe Dev“, parallel installierbar, Port 8001), „DEV“-Badge in Einstellungen und Hub.
  - Docs: Branch- und Migrationsregeln in `docs/CLAUDE.md`, Umgebungen in `ARCHITECTURE.md` und README, v0.5.0 in `PLAN.md`.

- **Profile:** jedes Gerät/jede Person hat ein eigenes Profil mit eigenen Ordnern und Todos (Tabelle `profiles`, `profile_id` an `folders` und `todos`, Ordnername eindeutig je Profil, eigenes „Allgemein“ je Profil). Token pro Profil (nur der SHA-256 wird gespeichert), `GET /profiles/me`, Admin-CLI `python -m app.admin` (`create-profile`, `list-profiles`, `rotate-token`). Ordner-, Todo-, Fokus-, Vorschlags-, Dringend-, Routinen- und Sprach-Endpunkte (inkl. Haiku-Kontext und per Sprache angelegte Ordner) arbeiten nur im eigenen Profil.
- Android: Der Token kommt nicht mehr aus `local.properties`/BuildConfig, sondern wird im DataStore gespeichert; Einstiegs-Screen „Profil-Code eingeben“, Einstellungen mit „Profil: <Name>“ und „Profil wechseln“. Widgets zeigen ohne Token „In Koe anmelden“, Kachel und Shortcut öffnen die App; bei `401` Hinweis und zurück zum Einstieg.

- **Heatmap-Einstellungen:** Schwellen der vier Farbstufen („Schwach/Mittel/Stark/Voll ab“, Standard 1/3/5/6) per Stepper, Legende mit Live-Vorschau, Schalter „Heatmap anzeigen“, „Zurücksetzen"; nur auf dem Gerät gespeichert.
- **Einstellungen mit Unterseiten:** wiederverwendbares Muster (Zeile mit Zusammenfassung und Chevron). „Benachrichtigungen“ und „Heatmap“ liegen jetzt auf eigenen Unterseiten, die Hauptseite ist kürzer.
- **Ordner-Reihenfolge per Ziehen** in der Ordnerverwaltung (Griff rechts oder langes Drücken, Haptik, angehobene Zeile; „Allgemein“ ist verschiebbar). Backend: `PUT /folders/order`. Hauptansicht, Hub und Widgets folgen der neuen Reihenfolge. Neue Bibliothek: `sh.calvin.reorderable`.
- **Erledigt-Heatmap** auf der Fokus-Seite (unter Heute/Morgen): letzte 13 Wochen im GitHub-Stil, vier Stufen in den Theme-Farben (Arctic: ICE), „N erledigt in 3 Monaten“, Tippen auf eine Zelle zeigt „<Anzahl> erledigt am <Datum>“. Backend: neue Tabelle `completions` (Revision `0003`, Backfill aus `completed_at`), `complete`/`uncomplete` pflegen sie, `GET /stats/completions?days=91`.

### Geändert
- `scripts/copy_prod_to_dev.sh`: Standardpfade relativ (Dev = Checkout des Skripts, Prod = Nachbarordner `koe-prod`), startet das Dev-Backend über `scripts/deploy.sh` neu (korrekte Version statt „vdev“).
- `API_TOKEN` wird nur noch von der Migration 0002 gelesen.

### Behoben
- Versehentlich eingecheckte Datei `backend/1.13` entfernt.
- Widgets (Fokus, Liste, Dringend) werden bei fehlender Verbindung nicht mehr leer: Sie zeigen den letzten erfolgreichen Stand mit „Stand HH:MM“ (Abhak-Kreise gedimmt, Tippen öffnet die App) und aktualisieren sich selbst, sobald wieder Netz und Backend da sind (WorkManager, Backoff ab 1 min). Der Cache wird bei Login, „Profil wechseln“ und 401 gelöscht.




## v0.4.7

### Behoben
- **Sprach-Todos nutzen den logischen Tag:** Zwischen 00:00 und der Reset-Stunde (Standard 04:00) bekamen per Sprache angelegte Wiederholungen einen um einen Tag zu späten Anker (bei wöchentlichen der falsche Wochentag). Anker, Datum im Haiku-Prompt und Einplanen nutzen jetzt überall `logical_now`. (Review B1)
- **Haiku-Antwort wird geprüft:** Ungültige Einträge (leerer Text, unbekannte Wiederholung, Deadline bei Wiederholung, zu langer Ordnername …) werden übersprungen und unter `skipped` (`invalid_item`) gemeldet statt als HTTP 500 zu enden. Eine komplett unbrauchbare Antwort ergibt einen klaren 502, nichts wird gespeichert. (Review B2)
- **Ein Commit pro Sprach-Anfrage:** Todos und neue Ordner werden in einer Transaktion gespeichert; bei einem Fehler Rollback, ein erneutes Senden erzeugt keine Teil-Duplikate. (Review B3)
- **Zeitlimit für Haiku:** `/voice-todos` bricht nach 20 s mit 504 ab (vorher bis zu 10 min), `/voice-todos/correct` bleibt bei 8 s mit Rückfall auf den Originaltext. Beides als Konstanten in `claude_client.py`; das Transkript bleibt in der App erhalten. (Review B4)

Pi-Deploy nötig (Backend geändert).

## v0.4.6

### Behoben
- **Liste aktualisiert sich selbst:** Todos, die außerhalb der App entstehen oder sich ändern (Aufnahme über Kachel, Widget oder Shortcut, Abhaken im Widget, „Erledigt“ in Benachrichtigungen), erschienen erst nach Pull-to-Refresh. Jetzt lädt die App still neu (ohne Spinner, die Liste bleibt stehen), sobald so eine Änderung passiert, und beim Zurückkehren in den Vordergrund.

## v0.4.5

### Neu
- **Aufnahme vom Sperrbildschirm:** Neue Quick-Panel-Kachel „Koe Aufnahme“ (Einstellungen → Widgets → „Kachel zum Quick Panel hinzufügen“). Tippen öffnet den Aufnahme-Screen über dem gesperrten Gerät, ohne Entsperren. Der Screen erscheint jetzt bei allen Einstiegen (Kachel, Widget, Shortcut, Benachrichtigung) über dem Sperrbildschirm.
- **Ergebnis-Benachrichtigung** (nur bei Start vom Sperrbildschirm, Kanal „Aufnahme“): „N Todos angelegt“ (+ „M Termine übersprungen“); gesperrt nur die Anzahl, entsperrt mit den Texten; verschwindet nach ca. 1 min.
- **Nichts geht verloren:** Wird der Aufnahme-Screen verlassen, ohne zu senden, sichert die App den Text lokal und meldet „Nicht gesendet – tippen zum erneut Senden“; Tippen stellt den Text wieder her.

## v0.4.4

### Behoben
- **Aufnahme nach langer Pause:** Nach einer Pause von über ca. 10 s begann der Text von vorn und der bisherige ging verloren. Ursache: Der Recognizer des Handys setzt den Teiltext nach Pausen innerhalb derselben Sitzung auf leer zurück. Jetzt nutzt die App segmentierte Sitzungen und rettet den bisherigen Teiltext in den Puffer, sobald der Recognizer ihn zurücksetzt. Alles Gesagte bleibt bis Senden oder Abbrechen erhalten.

## v0.4.3

### Behoben
- **Aufnahme ohne Textverlust:** Bei Sprechpausen ging gesprochener Text verloren (z. B. beim Diktieren einer langen Liste). Ursache: Endete eine Erkennungs-Sitzung bei Stille nur mit Teiltext, wurde dieser nicht übernommen und die nächste Sitzung überschrieb ihn; nach mehreren Pausen endete die Aufnahme ganz. Jetzt sammelt eine Aufnahme alles Gesagte (Puffer + aktueller Teiltext), startet bei Pausen automatisch neu und endet nur durch Senden, Abbrechen oder Loslassen. Gilt für den Hinzufügen-Button und den Aufnahme-Screen (Widget, App-Shortcut, Benachrichtigung „Aufnehmen“). Bei echten Fehlern bleibt der Text erhalten und kann gesendet werden.
- Aufnahme-Screen zeigt in Sprechpausen „Ich höre weiter zu …“.

## v0.4.2

### Geändert
- **Doku aufgeräumt:** `docs/` ist jetzt im Repo. `CLAUDE.md`, `spec-v1.md`, `CONTEXT.md`, `PLAN.md` und `README.md` gekürzt und an den Code angepasst; `idea.md` aufgelöst; ADR-0001 als verworfen markiert.
- **Neu:** `docs/ARCHITECTURE.md` mit Systemüberblick, Infrastruktur, App- und Backend-Aufbau, Projektstruktur, Stolpersteinen und Begriffen (Mermaid-Diagramme).
- Kommentare im Code verweisen auf `docs/CLAUDE.md` (kein geändertes Verhalten).

### Hinweis
- Kein Backend-Deploy nötig (keine Code-Änderung am Verhalten).

## v0.4.1

### Neu
- **Fokus-Widget „Heute | Morgen“:** zeigt die für heute bzw. morgen eingeplanten, offenen Todos (keine Routinen, keine Vorschläge). Kopfzeile mit Datum des logischen Tages (bei Heute zusätzlich „2 von 5“), Umschalten per Chevron unten mittig, Abhaken per Kreis, Tippen auf Zeile/Kopfzeile öffnet die Fokus-Seite im passenden Modus. Größen 3x2 bis 4x4, Glas-Stil pro Instanz, Aktualisierung nach jeder Änderung, alle 30 min und kurz nach dem Tageswechsel. Eintrag „Heute“ im „Widget hinzufügen“-Sheet.

### Geändert
- **Morgen-Ansicht:** Was für heute geplant ist, taucht in Vorschlägen und „Alle offenen“ nicht mehr auf, sondern nur im neuen einklappbaren Abschnitt „Schon für heute geplant“ (nur offene; Antippen verschiebt auf morgen). Gestern Geplantes, das nicht geschafft wurde, steht zuerst in den Vorschlägen (Hinweis „gestern geplant“, zählt zu den max. 10).
- **Backend:** `GET /todos/suggestions` und `/todos/open` schließen für heute Geplante aus; neues Feld `carried_over` in Todo-Antworten.

### Behoben
- Doppelter Manifest-Eintrag der Listen-Widget-Konfiguration entfernt.

### Hinweis
- Backend muss auf dem Pi neu deployt werden (`git pull`, `./scripts/deploy.sh`).

## v0.4.0

### Neu
- **Fokus-Ansicht „Heute | Morgen“:** eigene Seite links vom ersten Ordner (neutrale Kapsel, Stern im Punkte-Indikator, Chip „Heute“ im Hub). **Heute** zeigt nur, was für heute eingeplant ist: Antippen hakt ab, zur Seite wischen entfernt aus Heute (mit „Rückgängig“), Routinen eingeklappt oben, „+ Aus Ordnern hinzufügen“ per Bottom Sheet. **Morgen** ist der Planungsmodus: Antippen wählt aus oder ab, mit Vorschlägen (Deadline in den nächsten 7 Tagen) und „Alle offenen“ nach Ordner; beim 6. gewählten Todo einmal eine sanfte Rückfrage.
- **Einplanen überall:** Der Hinzufügen-Button auf der Fokus-Seite plant Sprach- und manuell angelegte Todos direkt für den aktiven Modus ein; das Bearbeiten-Formular hat „Einplanen: – | Heute | Morgen“.
- **Benachrichtigungen:** „Planen“ und „Morgen steht an“ öffnen die Fokus-Seite im Modus Morgen; „Aufnehmen“ plant direkt für morgen ein; „Morgen steht an“ nennt zuerst Dringende, dann die für morgen Geplanten (ohne Duplikate).
- **Backend:** neues Feld `planned_for` am Todo (Spalte wird beim Start angelegt), `POST /todos/{id}/plan`, `GET /todos/planned`, `/todos/suggestions`, `/todos/open`, optionales `plan` bei `POST /voice-todos`. Nicht Geschafftes gilt automatisch wieder als nicht geplant (beim Lesen berechnet).

### Hinweis
- Backend muss auf dem Pi neu deployt werden (`git pull`, `./scripts/deploy.sh`).

## v0.3.6

### Neu
- **Wellen-Button:** Während der Aufnahme hat der Hinzufügen-Button einen welligen, im Uhrzeigersinn fließenden Rand; die Wellen reagieren auf den Pegel, laufen beim Wischen zum Mülleimer mit (am Ziel stärker), beruhigen sich vor dem Fixieren und kehren am Senden-Kreis zurück. Bei „Animationen entfernen“ bleibt der Button ein Kreis.

## v0.3.5

### Neu
- **Hinzufügen-Button:** Sprechpausen beenden die Aufnahme nicht mehr und verwerfen den Text nicht (Text wird angehängt). Nach links wischen verwirft die Aufnahme (Mülleimer-Ziel, Haptik, Einsaugen). Senden/Abbrechen teilen sich „bubbly“ mit Überschwingen; die Live-Text-Blase wandert beim Hochschieben mit.

### Behoben
- **Aufnahme-Screen:** Bei „Schwarzes Glas“ sind Texte, Icons und Pegelanzeige jetzt hell statt dunkel.
- **Ordnerwechsel:** kein kurzes Aufblitzen des Ladekreises mehr; bereits geladene Ordner erscheinen sofort, Ladeanzeige nur bei > 300 ms.

## v0.3.4

### Neu
- **App-Icon (vorläufig):** 声 (Koe = „Stimme“) in Weiß auf dem abgedunkelten Arctic-Mountains-Foto; adaptives Icon inkl. Monochrome-Ebene (Android 13+). Benachrichtigungen nutzen ein einfarbiges 声-Symbol. Schrift: Noto Sans JP (OFL).

### Tests
- Backend-Tests: Ordner-Farbmodell, Notifications-API, überholter Urgent-Test entfernt.

## v0.3.3

### Neu
- **Lokale Benachrichtigungen:** Dringend morgens (09:00) und mittags (13:00) mit Button „Erledigt“, Planen (20:00) mit „Aufnehmen“, Morgen steht an (21:30). Je Typ Schalter und Uhrzeit in den Einstellungen, gemeinsamer Planungsordner, Planung per WorkManager, Sprüche-Pools. Labor: „Benachrichtigungen jetzt testen“.
- **Backend:** `GET /todos/urgent` mit optionalem `within_days` (0-14). Deploy auf dem Pi nötig.

## v0.3.2

### Behoben
- **Listen-Widget:** Ordnerwechsel (‹ ›) und Seitenwechsel (Chevron) reagieren jetzt bei jedem Tippen. Ordner, Seite und Daten kommen aus dem Glance-State und werden in der Komposition geladen (bisher blieb das Widget bei laufender Session auf dem alten Stand). Schnelles Mehrfachtippen schaltet Schritt für Schritt weiter.

### Neu
- **Dringend-Widget:** Abhaken per Kreis direkt im Widget; im 4x1 rückt das nächste dringende Todo nach.

### Geändert
- **Dringend-Widget:** Drei-Zeilen-Layout (Ordner, Todo-Text in voller Breite, Deadline und "+N" rechtsbündig darunter).

## v0.3.1

### Neu
- **Aufnahme-Widget skalierbar:** per Ziehen von 1x1 bis 2x2, nur das Mikro-Icon (wächst
  moderat mit), Glasfläche füllt immer die Zelle.
- **Dringend-Widget:** dringende Todos auf dem Homescreen (4x1: das dringendste Todo + "+N",
  2x2: scrollbare Liste), "Alle Ordner" oder ein bestimmter Ordner, Glas-Stil pro Widget,
  Tippen öffnet die App im passenden Ordner.
- **Listen-Widget:** offene Todos eines Ordners (3x2 bis 4x4), Ordner per ‹ › wechseln, Seiten
  "Einmalig"/"Wiederkehrend", Abhaken direkt im Widget.
- Widget-Konfiguration (Glas-Stil, Ordner) für alle Daten-Widgets über denselben Rahmen;
  Eintrag "Dringend" und "Liste" im "Widget hinzufügen"-Sheet.

### Geändert
- Alle Daten-Widgets aktualisieren sich nach jeder Änderung in der App (Abhaken, Bearbeiten,
  Sprach-Todos, Ordner) und zusätzlich alle 30 Minuten.
- `MainActivity` läuft als `singleTop` (Widget-Tipp öffnet die App im richtigen Ordner).

## v0.3.0

Erste versionierte Veröffentlichung.

### Neu
- **Versionierung:** `VERSION` im Repo-Root als einzige Quelle; Android `versionName`/
  `versionCode`, Backend-Image-Tag, `/health` und Startup-Logzeile leiten sich daraus ab
  (`scripts/deploy.sh`). Versionszeile in den Einstellungen.
- **Navigation "Kapsel als Tor":** Sidebar entfernt; die Kapsel (Header) öffnet per Tippen oder
  Nach-unten-Ziehen den Hub (Ordner-Chips, Ordnerverwaltung, Einstellungen), Gedrückthalten
  bearbeitet den Ordner. Kapsel ist immer sichtbar, auch offline.
- **Neue Einstellungsseite** in Gruppen: Aussehen, Aufnahme, Tag & Fristen, Widgets,
  Verbindung & Info (Server-Status, Version), verstecktes Labor. Zeitzone automatisch vom Gerät.
- **Farbthema-System** ("Arctic Mountains"), wechselbar, Hell/Dunkel pro Theme.
- **Widget-Konfiguration:** Aufnahme-Widget mit optionaler Konfiguration (Widget lange drücken
  → Einstellungen), Glas-Design **pro Widget-Instanz** mit Vorschaukarten.
- **Expressive Motion:** FAB-Morph beim Aufnehmen, morphende Ladeanzeige, Abhaken-Morph mit
  Haptik, zentrale Motion-Regeln mit Fade-Ersatz bei "Animationen entfernen".
- **STT-Korrektur:** Transkript wird vor der Bestätigung durch Haiku korrigiert.
- **Schwebender Look:** weiche, getönte Schatten statt Rändern.

### Geändert
- **Ordnerfarben** als Palettenverweis (Familie + Stufe, 5×5), Default `steel`/1,
  Königsblau entfällt. Auf dem Server einmalig `migrate_folder_colors.py` nötig.
- **Dunkler Hintergrund** neu getönt (`#12161C`, Flächen `#1A2029`).
- **Listen:** Abhaken ohne Snackbar (Rückgängig per erneutem Antippen), optimistisches Update,
  wichtige Todos als Balken, Sortierung wichtig-zuerst, erledigte am Ende.
- **Dringend-Bereich** gilt für alle Todos mit Deadline; `urgent_days` einstellbar.
  Ordner-Löschen mit Verschieben/Löschen-Wahl.
- **Netzwerkfehler:** zentrale Meldungen, ruhiger Fehlerzustand mit "Erneut versuchen"/
  "Tailscale öffnen", Neuladen bei wiederhergestellter Verbindung.
- Widget-Design nicht mehr global, sondern pro Widget; Widget-Auswahl nur noch in der
  Widget-Konfiguration.

### Behoben
- **Todo ohne Datum per Sprache unsichtbar** (`GET /todos`, NULL-Vergleich in der
  Dringend-Bedingung); Sprach-Todos ohne erkannten Ordner landen im aktuellen bzw. System-Ordner.
- Ungewolltes Ziehen/Scrollen beim Halten einer Todo-Zeile entfernt.
- Gesperrte Felder in der Ordner-Farbauswahl (Kontrast-Sperre) entfernt.
