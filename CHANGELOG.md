# Changelog

Format in Anlehnung an [Keep a Changelog](https://keepachangelog.com/), Versionierung nach
[Semantic Versioning](https://semver.org/). Siehe CLAUDE.md "Versionierung" für die Regel,
wann welcher Teil der Version steigt.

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
