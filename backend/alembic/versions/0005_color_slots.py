"""Farb-Plätze: `folders.color_slot` (1-6) ersetzt `folders.color_family`.

Datenübernahme nach der bisherigen Arctic-Zuordnung: abyss->1, slate->2, steel->3, mist->4,
ice->5, aurora->6 (unbekannte Werte -> 3). `color_shade` bleibt. Danach werden `color_family`
und der Constraint `folder_color_family_valid` entfernt (jeweils mit IF EXISTS, ältere
Datenbanken aus der Zeit vor Alembic haben den Constraint teils nicht, siehe 0004).

Downgrade: `color_family` wieder anlegen (Rückabbildung 1->abyss … 6->aurora, Constraint wie
nach 0004), `color_slot` samt Constraint entfernen.

Revision ID: 0005
Revises: 0004
Create Date: 2026-12-22
"""
from alembic import op

revision = "0005"
down_revision = "0004"
branch_labels = None
depends_on = None

FAMILIES = ["abyss", "slate", "steel", "mist", "ice", "aurora"]
FAMILY_CHECK = "color_family IN (" + ", ".join(f"'{f}'" for f in FAMILIES) + ")"
SLOT_CASE = "CASE color_family " + " ".join(
    f"WHEN '{family}' THEN {slot}" for slot, family in enumerate(FAMILIES, start=1)
) + " ELSE 3 END"
FAMILY_CASE = "CASE color_slot " + " ".join(
    f"WHEN {slot} THEN '{family}'" for slot, family in enumerate(FAMILIES, start=1)
) + " ELSE 'steel' END"


def upgrade() -> None:
    op.execute("ALTER TABLE folders ADD COLUMN IF NOT EXISTS color_slot INTEGER")
    op.execute(f"UPDATE folders SET color_slot = {SLOT_CASE} WHERE color_slot IS NULL")
    op.execute("ALTER TABLE folders ALTER COLUMN color_slot SET NOT NULL")
    op.execute("ALTER TABLE folders DROP CONSTRAINT IF EXISTS folder_color_slot_range")
    op.create_check_constraint("folder_color_slot_range", "folders", "color_slot BETWEEN 1 AND 6")
    op.execute("ALTER TABLE folders DROP CONSTRAINT IF EXISTS folder_color_family_valid")
    op.execute("ALTER TABLE folders DROP COLUMN IF EXISTS color_family")


def downgrade() -> None:
    op.execute("ALTER TABLE folders ADD COLUMN IF NOT EXISTS color_family VARCHAR(16)")
    op.execute(f"UPDATE folders SET color_family = {FAMILY_CASE} WHERE color_family IS NULL")
    op.execute("ALTER TABLE folders ALTER COLUMN color_family SET NOT NULL")
    op.execute("ALTER TABLE folders DROP CONSTRAINT IF EXISTS folder_color_family_valid")
    op.create_check_constraint("folder_color_family_valid", "folders", FAMILY_CHECK)
    op.execute("ALTER TABLE folders DROP CONSTRAINT IF EXISTS folder_color_slot_range")
    op.execute("ALTER TABLE folders DROP COLUMN IF EXISTS color_slot")
