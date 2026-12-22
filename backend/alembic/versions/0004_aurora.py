"""Neue Farbfamilie `aurora` (Polarlicht-Türkis): Check-Constraint `folder_color_family_valid` erweitern.

Downgrade: Ordner mit `aurora` vorher auf den Standard (`steel`/1) zurücksetzen, dann den
alten Constraint wiederherstellen.

Revision ID: 0004
Revises: 0003
Create Date: 2026-12-22
"""
from alembic import op

revision = "0004"
down_revision = "0003"
branch_labels = None
depends_on = None

OLD = "color_family IN ('abyss', 'slate', 'steel', 'mist', 'ice')"
NEW = "color_family IN ('abyss', 'slate', 'steel', 'mist', 'ice', 'aurora')"


def upgrade() -> None:
    op.drop_constraint("folder_color_family_valid", "folders", type_="check")
    op.create_check_constraint("folder_color_family_valid", "folders", NEW)


def downgrade() -> None:
    op.execute("UPDATE folders SET color_family = 'steel', color_shade = 1 WHERE color_family = 'aurora'")
    op.drop_constraint("folder_color_family_valid", "folders", type_="check")
    op.create_check_constraint("folder_color_family_valid", "folders", OLD)
