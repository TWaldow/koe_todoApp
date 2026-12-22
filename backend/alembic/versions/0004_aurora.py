"""Neue Farbfamilie `aurora` (Polarlicht-Türkis) und fehlende Constraints nachziehen.

Ältere Datenbanken (Prod/Dev aus der Zeit vor Alembic) wurden auf 0001 nur gestempelt; ihre
Spalten kamen per `ALTER … ADD COLUMN` und haben teils keine Check-Constraints. Deshalb:

- `folder_color_family_valid` wird mit `DROP CONSTRAINT IF EXISTS` entfernt und mit `aurora`
  neu angelegt.
- Alle weiteren Check-Constraints aus 0001 werden nur angelegt, wenn sie fehlen (Prüfung über
  `pg_constraint`). Ungültige Bestandsdaten werden vorher auf Standardwerte gesetzt, statt die
  Migration abzubrechen.

Downgrade: Ordner mit `aurora` auf `steel`/1 setzen, Constraint (IF EXISTS) auf die alte Liste
zurücksetzen. Die nachgezogenen Constraints bleiben (sie gehören zum Schema von 0001).

Revision ID: 0004
Revises: 0003
Create Date: 2026-12-22
"""
from alembic import op

revision = "0004"
down_revision = "0003"
branch_labels = None
depends_on = None

FAMILY_OLD = "color_family IN ('abyss', 'slate', 'steel', 'mist', 'ice')"
FAMILY_NEW = "color_family IN ('abyss', 'slate', 'steel', 'mist', 'ice', 'aurora')"

# (Tabelle, Name, Ausdruck, SQL, das ungültige Zeilen auf Standardwerte setzt)
# Reihenfolge: erst die Constraints, deren Reparatur anderen den Boden bereitet.
CHECKS = [
    ("folders", "folder_name_not_empty", "name <> ''",
     "UPDATE folders SET name = 'Ordner ' || id WHERE NOT (name <> '')"),
    ("folders", "folder_color_shade_range", "color_shade BETWEEN 1 AND 5",
     "UPDATE folders SET color_shade = 1 WHERE NOT (color_shade BETWEEN 1 AND 5)"),
    ("todos", "todo_text_not_empty", "text <> ''",
     "UPDATE todos SET text = '(ohne Text)' WHERE NOT (text <> '')"),
    ("todos", "todo_due_both_or_none", "(due_type IS NULL) = (due_date IS NULL)",
     "UPDATE todos SET due_type = NULL, due_date = NULL, due_time = NULL "
     "WHERE NOT ((due_type IS NULL) = (due_date IS NULL))"),
    ("todos", "todo_recurrence_needs_anchor", "recurrence = 'none' OR recurrence_anchor IS NOT NULL",
     "UPDATE todos SET recurrence_anchor = COALESCE(created_at::date, CURRENT_DATE) "
     "WHERE NOT (recurrence = 'none' OR recurrence_anchor IS NOT NULL)"),
    ("todos", "todo_recurring_no_deadline", "recurrence = 'none' OR due_type IS NULL",
     "UPDATE todos SET due_type = NULL, due_date = NULL, due_time = NULL "
     "WHERE NOT (recurrence = 'none' OR due_type IS NULL)"),
    ("settings", "settings_single_row", "id = 1",
     "UPDATE settings SET id = 1 WHERE id = (SELECT min(id) FROM settings) "
     "AND NOT EXISTS (SELECT 1 FROM settings WHERE id = 1); "
     "DELETE FROM settings WHERE id <> 1"),
    ("settings", "settings_reset_hour_range", "reset_hour BETWEEN 0 AND 23",
     "UPDATE settings SET reset_hour = 4 WHERE NOT (reset_hour BETWEEN 0 AND 23)"),
    ("settings", "settings_urgent_days_range", "urgent_days BETWEEN 0 AND 14",
     "UPDATE settings SET urgent_days = 2 WHERE NOT (urgent_days BETWEEN 0 AND 14)"),
]


def _constraint_exists(name: str, table: str) -> bool:
    row = op.get_bind().exec_driver_sql(
        "SELECT 1 FROM pg_constraint WHERE conname = %s AND conrelid = %s::regclass",
        (name, table),
    ).first()
    return row is not None


def upgrade() -> None:
    # Farbfamilie: Ungültiges auf den Standard, Constraint (falls vorhanden) ersetzen.
    op.execute(
        "UPDATE folders SET color_family = 'steel', color_shade = 1 "
        f"WHERE NOT ({FAMILY_NEW})"
    )
    op.execute("ALTER TABLE folders DROP CONSTRAINT IF EXISTS folder_color_family_valid")
    op.create_check_constraint("folder_color_family_valid", "folders", FAMILY_NEW)

    for table, name, expr, fix_sql in CHECKS:
        if _constraint_exists(name, table):
            continue
        for statement in fix_sql.split("; "):
            op.execute(statement)
        op.create_check_constraint(name, table, expr)


def downgrade() -> None:
    op.execute("UPDATE folders SET color_family = 'steel', color_shade = 1 WHERE color_family = 'aurora'")
    op.execute("ALTER TABLE folders DROP CONSTRAINT IF EXISTS folder_color_family_valid")
    op.create_check_constraint("folder_color_family_valid", "folders", FAMILY_OLD)
