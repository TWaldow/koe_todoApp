"""Unerledigtes automatisch übernehmen: `profiles.auto_carry_over` (Schalter pro Profil,
Standard aus) und `todos.carried_since` (Plantag, an dem ein Todo zum ersten Mal automatisch
übernommen wurde; leer, solange es nicht übernommen ist).

Beide Spalten mit IF NOT EXISTS bzw. IF EXISTS, damit die Migration auch gegen ältere
Datenbanken sicher läuft (siehe 0004/0005). Bestehende Zeilen bekommen den Standard (aus / leer).
Downgrade: beide Spalten entfernen.

Revision ID: 0006
Revises: 0005
Create Date: 2026-12-26
"""
from alembic import op

revision = "0006"
down_revision = "0005"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.execute("ALTER TABLE profiles ADD COLUMN IF NOT EXISTS auto_carry_over BOOLEAN NOT NULL DEFAULT false")
    op.execute("ALTER TABLE todos ADD COLUMN IF NOT EXISTS carried_since DATE")


def downgrade() -> None:
    op.execute("ALTER TABLE todos DROP COLUMN IF EXISTS carried_since")
    op.execute("ALTER TABLE profiles DROP COLUMN IF EXISTS auto_carry_over")
