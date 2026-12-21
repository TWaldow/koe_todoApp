# Koe – Todo

Persönliche, ADHS-freundliche Sprach-Todo-App für Android (Kotlin + Jetpack Compose) mit FastAPI + PostgreSQL auf einem Raspberry Pi 5.

## Lies zuerst

- [spec-v1.md](spec-v1.md): gültige Regeln (Datenmodell, API, Logik, UI). Bei Widerspruch gilt die Spec.
- [ARCHITECTURE.md](ARCHITECTURE.md): Aufbau, Infrastruktur, Projektstruktur, Stolpersteine, Begriffe.
- [CONTEXT.md](CONTEXT.md): Vision und Entscheidungen mit Begründung.
- [PLAN.md](PLAN.md): Stand, als Nächstes, geplant, geparkt.

## Aktueller Stand

- Version v0.4.7 (released, Tag `v0.4.7`). Nächster Schritt: v0.5.0, siehe PLAN.md.
- Fertig: Backend, App (Ordner, Todos, Sprache), Widgets (Aufnahme, Liste, Dringend, Heute|Morgen), Quick-Panel-Kachel (Aufnahme vom Sperrbildschirm), lokale Benachrichtigungen, Fokus-Ansicht Heute/Morgen.
- Pi-Deploy nötig, wenn das Backend geändert wurde (v0.4.1: `/todos/suggestions`, `/todos/open`, `carried_over`).
- Offen: Überfällig-Label noch Rot statt Warnfarbe; `question`-Rückfrage von Haiku nicht umgesetzt; Ordnerfarben-Migration auf dem Pi prüfen (`migrate_folder_colors.py`).
- Als Nächstes: siehe [PLAN.md](PLAN.md).

## Versionierung

- Einzige Quelle: `VERSION` im Repo-Root (z. B. `0.4.1`, ohne „v“). Android und Backend lesen sie, siehe [ARCHITECTURE.md](ARCHITECTURE.md#2-infrastruktur).
- SemVer: neuer Feature-Block → MINOR, Fixes und Kleines → PATCH. Ohne genannte Nummer wird PATCH erhöht.

**Regel bei JEDEM Merge/Push auf `main`:**
1. `VERSION` erhöhen.
2. `CHANGELOG.md` ergänzen.
3. Release-Commit `release: vX.Y.Z – <kurz>`.
4. Annotierten Tag `vX.Y.Z` setzen, mit `git push --follow-tags` pushen.

## Deploy (Pi)

`git pull` auf `main`, dann `bash scripts/deploy.sh`. Prüfen mit `GET /health` (Feld `version`) oder der Startzeile in Dozzle.

## Arbeitsregeln

- **Erst fragen:** Bei Unklarheit eine kurze Frage stellen, bevor implementiert wird.
- **Kurz antworten:** 1–5 Zeilen, außer der Prompt ist länger oder verlangt mehr.
- **Co-Programmierer, kein Code-Generator:** kurze, konkrete Begründungen. Der Nutzer ist Entwickler, aber neu bei Android/Kotlin: Ansatz erklären, Hinweise geben, Code reviewen. Fertigen Code nur auf Wunsch.
- **Dateipfad nennen** bei jeder Code-Änderung.
- **Tests** entstehen in eigenen Chats, abgeleitet nur aus Spec, Schemas und Endpunkt-Signaturen (nicht aus der Implementierung). Stil wie die vorhandenen `test_*.py`.
- Was als „später“ oder „außerhalb von v1“ markiert ist, bleibt draußen, bis der Nutzer es freigibt.
- Backend lokal prüfen: Conda-Umgebung `uni` (PowerShell), nicht das bloße `python`.
- Docs pflegen: Verhalten steht nur in der Spec, Aufbau nur in ARCHITECTURE. Keine Umsetzungsgeschichte in die Docs (die steht im CHANGELOG und in `git log`).
