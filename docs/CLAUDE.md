# Koe – Todo

Persönliche, ADHS-freundliche Sprach-Todo-App für Android (Kotlin + Jetpack Compose) mit FastAPI + PostgreSQL auf einem Raspberry Pi 5.

## Lies zuerst

- [spec-v1.md](spec-v1.md): gültige Regeln (Datenmodell, API, Logik, UI). Bei Widerspruch gilt die Spec.
- [ARCHITECTURE.md](ARCHITECTURE.md): Aufbau, Infrastruktur, Projektstruktur, Stolpersteine, Begriffe.
- [CONTEXT.md](CONTEXT.md): Vision und Entscheidungen mit Begründung.
- [PLAN.md](PLAN.md): Stand, als Nächstes, geplant, geparkt.

## Aktueller Stand

- Version v0.5.3 (released, Tag `v0.5.3`); auf `dev`: v0.5.4 in Arbeit (Themes, Farb-Plätze, App-Icon je Theme). Nächster Schritt: siehe PLAN.md.
- Fertig: Backend, App (Ordner, Todos, Sprache), Widgets (Aufnahme, Liste, Dringend, Heute|Morgen), Quick-Panel-Kachel (Aufnahme vom Sperrbildschirm), lokale Benachrichtigungen, Fokus-Ansicht Heute/Morgen.
- Pi-Deploy nötig, wenn das Backend geändert wurde (v0.4.1: `/todos/suggestions`, `/todos/open`, `carried_over`).
- Offen: Überfällig-Label noch Rot statt Warnfarbe; `question`-Rückfrage von Haiku nicht umgesetzt.
- Als Nächstes: siehe [PLAN.md](PLAN.md).

## Versionierung

- Einzige Quelle: `VERSION` im Repo-Root (z. B. `0.4.1`, ohne „v“). Android und Backend lesen sie, siehe [ARCHITECTURE.md](ARCHITECTURE.md#2-infrastruktur).
- Jedes Release erhöht nur PATCH, z. B. 0.5.3 → 0.5.4 → … → 0.5.300; MINOR/MAJOR ausschließlich auf ausdrückliche Anweisung von Terry.

**Regel bei JEDEM Merge/Push auf `main`:**
1. `VERSION` erhöhen.
2. `CHANGELOG.md` ergänzen.
3. Release-Commit `release: vX.Y.Z – <kurz>`.
4. Annotierten Tag `vX.Y.Z` setzen, mit `git push --follow-tags` pushen.

## Branches und Umgebungen

- `main` = Prod. Nur Releases landen dort (Release-Regel oben).
- `dev` = dauerhafter Test-/Integrations-Branch, wird nie gelöscht. Läuft auf dem Pi als Dev-Umgebung.
- Features entstehen als `feature/*` von `dev` und werden nach `dev` gemerged.
- Release = `dev` → `main`, mit Tag. Danach `main` zurück nach `dev` mergen, falls nötig.
- Auf dem Pi: `~/koe-prod` (main) und `~/koe-dev` (dev), jeweils eigene `backend/.env`. Details: [ARCHITECTURE.md](ARCHITECTURE.md#2-infrastruktur) (Absatz „Umgebungen“), Einrichtung: README.

## Migrationsregel (Alembic)

- Schemaänderungen **nur noch als Alembic-Revision** (`backend/alembic/versions/`). Kein `create_all`, kein `ALTER … IF NOT EXISTS` im Backend; die Baseline `0001` bleibt unverändert.
- Neue Revision: `alembic revision -m "<kurz>"` und von Hand schreiben, `upgrade()` und `downgrade()`; das Modell in `models.py` gleichzeitig anpassen.
- Vor jedem Release: `scripts/copy_prod_to_dev.sh` ausführen (Prod-Daten nach Dev) und die Migration auf Dev testen (Startlog in Dozzle, `/health`, App-Stichprobe). Danach auf Dev `docker compose exec backend python -m app.schema_check` ausführen; es darf keine Abweichung melden (Exit-Code 0).
- Migrationen gegen ältere Datenbanken robust schreiben: Constraints mit `IF EXISTS` löschen bzw. nur anlegen, wenn sie fehlen; ungültige Bestandsdaten vorher auf Standardwerte setzen. Prod und Dev stammen aus der Zeit vor Alembic (siehe 0004).
- Vor dem Deploy auf Prod: Backup der Prod-DB (`pg_dump` aus dem Prod-Container).

## Deploy (Pi)

Pro Checkout: `git pull` (Prod: `main`, Dev: `dev`), dann `bash scripts/deploy.sh`. Prüfen mit `GET /health` (Felder `version` und `env`) oder der Startzeile „Koe Backend vX (env)“ in Dozzle. Die Migration läuft beim Containerstart automatisch (`app/db_migrate.py`).

## Arbeitsregeln

- **Erst fragen:** Bei Unklarheit eine kurze Frage stellen, bevor implementiert wird.
- **Kurz antworten:** 1–5 Zeilen, außer der Prompt ist länger oder verlangt mehr.
- **Co-Programmierer, kein Code-Generator:** kurze, konkrete Begründungen. Der Nutzer ist Entwickler, aber neu bei Android/Kotlin: Ansatz erklären, Hinweise geben, Code reviewen. Fertigen Code nur auf Wunsch.
- **Dateipfad nennen** bei jeder Code-Änderung.
- **Tests** entstehen in eigenen Chats, abgeleitet nur aus Spec, Schemas und Endpunkt-Signaturen (nicht aus der Implementierung). Stil wie die vorhandenen `test_*.py`.
- Was als „später“ oder „außerhalb von v1“ markiert ist, bleibt draußen, bis der Nutzer es freigibt.
- Backend lokal prüfen: Conda-Umgebung `uni` (PowerShell), nicht das bloße `python`.
- Docs pflegen: Verhalten steht nur in der Spec, Aufbau nur in ARCHITECTURE. Keine Umsetzungsgeschichte in die Docs (die steht im CHANGELOG und in `git log`).
