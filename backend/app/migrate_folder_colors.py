"""Einmalige Migration: Ordner.color (Hex) -> color_family/color_shade (Palettenverweis).

Läuft in zwei möglichen Zuständen (ob --apply auf dem Pi schon einmal lief, ist von hier aus
nicht erkennbar, also werden beide unterstützt):
- Alte Spalte `color` existiert noch: wird wie ursprünglich geplant auf die (inzwischen neue,
  siehe spec-v1.md §1 "Palette neu") Palette abgebildet, die Spalte wird danach gelöscht.
- Alte Spalte `color` existiert nicht mehr (--apply lief schon): vorhandene color_family/
  color_shade-Werte werden gegen die aktuelle Palette geprüft und korrigiert, falls eine
  Familie oder Stufe (durch eine zwischenzeitlich geänderte Palette) ungültig geworden ist.

In beiden Fällen bekommt "Allgemein" (is_system) den aktuellen Default
(DEFAULT_COLOR_FAMILY/DEFAULT_COLOR_SHADE), unabhängig vom bisherigen Wert.

Ohne Flag: nur anzeigen, was passieren würde (Trockenlauf, siehe docs/PLAN.md und docs/CLAUDE.md).
Mit --apply: Änderungen wirklich schreiben.

    docker compose exec backend python -m app.migrate_folder_colors          # zeigt Zuordnung
    docker compose exec backend python -m app.migrate_folder_colors --apply  # schreibt + räumt auf
"""

import argparse

from sqlalchemy import text

from app.color_palette import (
    DEFAULT_COLOR_FAMILY,
    DEFAULT_COLOR_SHADE,
    FAMILIES,
    nearest_family_shade,
    shade_hex,
)
from app.database import engine


def _has_color_column(connection) -> bool:
    row = connection.execute(
        text(
            "SELECT 1 FROM information_schema.columns "
            "WHERE table_name = 'folders' AND column_name = 'color'"
        )
    ).first()
    return row is not None


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true", help="Änderungen wirklich schreiben")
    args = parser.parse_args()

    with engine.begin() as connection:
        if _has_color_column(connection):
            _migrate_from_hex_column(connection, apply=args.apply)
        else:
            _fix_existing_family_shade(connection, apply=args.apply)


def _migrate_from_hex_column(connection, apply: bool) -> None:
    rows = connection.execute(
        text("SELECT id, name, is_system, color FROM folders ORDER BY id")
    ).all()
    if not rows:
        print("Keine Ordner gefunden.")
        return

    print(f"{'Ordner':<30} {'alt (Hex)':<10} -> {'Familie':<8} {'Stufe':<6} {'neu (Hex)'}")
    for row in rows:
        family, shade = (
            (DEFAULT_COLOR_FAMILY, DEFAULT_COLOR_SHADE) if row.is_system else nearest_family_shade(row.color)
        )
        new_hex = shade_hex(family, shade)
        print(f"{row.name:<30} {row.color:<10} -> {family:<8} {shade:<6} {new_hex}")

    if not apply:
        print("\nTrockenlauf, nichts geschrieben. Mit --apply ausführen, um zu übernehmen.")
        return

    for row in rows:
        family, shade = (
            (DEFAULT_COLOR_FAMILY, DEFAULT_COLOR_SHADE) if row.is_system else nearest_family_shade(row.color)
        )
        connection.execute(
            text("UPDATE folders SET color_family = :family, color_shade = :shade WHERE id = :id"),
            {"family": family, "shade": shade, "id": row.id},
        )
    connection.execute(text("ALTER TABLE folders DROP COLUMN color"))
    print(f"\n{len(rows)} Ordner migriert, Spalte 'color' entfernt.")


def _fix_existing_family_shade(connection, apply: bool) -> None:
    rows = connection.execute(
        text("SELECT id, name, is_system, color_family, color_shade FROM folders ORDER BY id")
    ).all()
    if not rows:
        print("Keine Ordner gefunden.")
        return

    print(f"{'Ordner':<30} {'bisher':<14} -> {'neu'}")
    changes: list[tuple[int, str, int]] = []
    for row in rows:
        if row.is_system:
            family, shade = DEFAULT_COLOR_FAMILY, DEFAULT_COLOR_SHADE
        elif row.color_family in FAMILIES and 1 <= row.color_shade <= 5:
            family, shade = row.color_family, row.color_shade
        else:
            family, shade = DEFAULT_COLOR_FAMILY, DEFAULT_COLOR_SHADE

        old = f"{row.color_family}/{row.color_shade}"
        new = f"{family}/{shade}"
        if old != new:
            changes.append((row.id, family, shade))
            print(f"{row.name:<30} {old:<14} -> {new}")
        else:
            print(f"{row.name:<30} {old:<14} (unverändert)")

    if not changes:
        print("\nNichts zu ändern.")
        return

    if not apply:
        print("\nTrockenlauf, nichts geschrieben. Mit --apply ausführen, um zu übernehmen.")
        return

    for folder_id, family, shade in changes:
        connection.execute(
            text("UPDATE folders SET color_family = :family, color_shade = :shade WHERE id = :id"),
            {"family": family, "shade": shade, "id": folder_id},
        )
    print(f"\n{len(changes)} Ordner korrigiert.")


if __name__ == "__main__":
    main()
