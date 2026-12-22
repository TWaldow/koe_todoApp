"""Erledigt-Historie: Tabelle `completions` (Heatmap auf der Fokus-Seite).

Backfill: je Todo mit `completed_at` eine Zeile (Routinen haben nur ihre letzte Erledigung,
eine frühere Historie gibt es nicht). `day` = logischer Tag aus `completed_at` mit Zeitzone und
`reset_hour` aus der Tabelle `settings` (ohne Zeile: Europe/Berlin, 4).

Downgrade: entfernt die Tabelle samt Historie.

Revision ID: 0003
Revises: 0002
Create Date: 2026-12-22
"""
from alembic import op
import sqlalchemy as sa

revision = "0003"
down_revision = "0002"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "completions",
        sa.Column("id", sa.Integer(), primary_key=True),
        sa.Column("profile_id", sa.Integer(), sa.ForeignKey("profiles.id"), nullable=False),
        sa.Column("todo_id", sa.Integer(), sa.ForeignKey("todos.id", ondelete="SET NULL"), nullable=True),
        sa.Column("completed_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("day", sa.Date(), nullable=False),
    )
    op.create_index("ix_completions_profile_day", "completions", ["profile_id", "day"])

    bind = op.get_bind()
    row = bind.execute(sa.text("SELECT timezone, reset_hour FROM settings WHERE id = 1")).first()
    tz, reset_hour = (row[0], row[1]) if row else ("Europe/Berlin", 4)
    bind.execute(
        sa.text(
            "INSERT INTO completions (profile_id, todo_id, completed_at, day) "
            "SELECT profile_id, id, completed_at, "
            "((completed_at AT TIME ZONE CAST(:tz AS text)) - make_interval(hours => :rh))::date "
            "FROM todos WHERE completed_at IS NOT NULL"
        ),
        {"tz": tz, "rh": reset_hour},
    )


def downgrade() -> None:
    op.drop_index("ix_completions_profile_day", table_name="completions")
    op.drop_table("completions")
