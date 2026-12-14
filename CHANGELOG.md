# Changelog

Format in Anlehnung an [Keep a Changelog](https://keepachangelog.com/), Versionierung nach
[Semantic Versioning](https://semver.org/). Siehe CLAUDE.md "Versionierung" für die Regel,
wann welcher Teil der Version steigt.

## v0.3.0

Erste versionierte Veröffentlichung. Seit dem letzten Stand kamen hinzu:

- **Farbthema-System** ("Arctic Mountains"): wechselbares Theme statt fester Material-You-
  Farben, Hell/Dunkel bleibt pro Theme bestehen, Auswahl in den Einstellungen.
- **Ordnerfarben als Palettenverweis** statt Hex-Wert (Familie + Stufe), 5 Familien × 5
  Abstufungen, Stufe 1 = Grundfarbe je Familie; alle 25 Felder in der Auswahl antippbar
  (vorheriger Kontrast-Sperre-Bug behoben). Königsblau als Default-Ordnerfarbe entfernt,
  neuer Default `steel`/1.
- **Schwebender Look**: weiche, getönte Schatten statt Rand/Fläche bei Header, Todo-Zeilen,
  Buttons und Widget-Karte.
- **Widget-Design**: Aufnahme-Widget als fester, zentrierter Kreis in Glas-Optik (Weiß/
  Schwarz, Einstellung), Icon-Farbe aus dem aktiven Theme.
- **STT-Korrektur**: Transkript wird vor der Bestätigung durch Haiku korrigiert
  (Spracherkennungsfehler bei Titeln/Eigennamen), ohne Glossar oder Einstellung.
- **Netzwerkfehler**: zentrale Fehlermeldungen statt roher Exceptions/URLs, ruhiger
  Fehlerzustand mit "Erneut versuchen"/"Tailscale öffnen", automatisches Neuladen bei
  wiederhergestellter Verbindung.
- **Listen-Polish**: Abhaken ohne Snackbar (Rückgängig per erneutem Antippen), optimistisches
  Update statt Neuladen, wichtige Todos als Balken statt Vollfarbe, Sortierung wichtig-zuerst
  mit erledigten am Ende.
- **Server-Settings & Dringend-Bereich**: `urgent_days` einstellbar, Dringend-Bereich gilt für
  alle Todos mit Deadline (nicht nur wichtige), Ordner-Löschen mit Verschieben/Löschen-Wahl.
- **Long-Press-Fix**: ungewollte Zieh-/Scroll-Bewegung beim Halten einer Todo-Zeile entfernt,
  nur noch dezenter Press-Effekt.
- **Versionierung** (dieser Stand): `VERSION` im Repo-Root als einzige Quelle, Android-
  `versionName`/`versionCode` und Backend-Image-Tag/`/health` daraus abgeleitet.
