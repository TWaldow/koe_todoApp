"""Einmalige Migration: Ordner.color (Hex) -> color_family/color_shade (Palettenverweis).

Voraussetzung: der Backend-Container läuft bereits mit dem neuen Code (color_family/
color_shade existieren per ALTER TABLE aus main.py, Default "steel"/3), die alte Spalte
`color` ist aber noch da und wird hier gelesen.

Ohne Flag: nur anzeigen, was passieren würde (Trockenlauf, siehe PLAN.md/CLAUDE.md).
Mit --apply: color_family/color_shade je Ordner setzen und die alte Spalte `color` löschen.

    docker compose exec backend python -m app.migrate_folder_colors          # zeigt Zuordnung
    docker compose exec backend python -m app.migrate_folder_colors --apply  # schreibt + räumt auf
"""

import argparse

from sqlalchemy import text

from app.color_palette import nearest_family_shade, shade_hex
from app.database import engine


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true", help="Änderungen wirklich schreiben")
    args = parser.parse_args()

    with engine.begin() as connection:
        rows = connection.execute(text("SELECT id, name, color FROM folders ORDER BY id")).all()

        if not rows:
            print("Keine Ordner gefunden.")
            return

        print(f"{'Ordner':<30} {'alt (Hex)':<10} -> {'Familie':<8} {'Stufe':<6} {'neu (Hex)'}")
        for row in rows:
            family, shade = nearest_family_shade(row.color)
            new_hex = shade_hex(family, shade)
            print(f"{row.name:<30} {row.color:<10} -> {family:<8} {shade:<6} {new_hex}")

        if not args.apply:
            print("\nTrockenlauf, nichts geschrieben. Mit --apply ausführen, um zu übernehmen.")
            return

        for row in rows:
            family, shade = nearest_family_shade(row.color)
            connection.execute(
                text(
                    "UPDATE folders SET color_family = :family, color_shade = :shade WHERE id = :id"
                ),
                {"family": family, "shade": shade, "id": row.id},
            )
        connection.execute(text("ALTER TABLE folders DROP COLUMN color"))
        print(f"\n{len(rows)} Ordner migriert, Spalte 'color' entfernt.")


if __name__ == "__main__":
    main()
