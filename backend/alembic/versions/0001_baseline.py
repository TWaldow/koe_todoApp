"""Baseline: das Schema von v0.4.7 (folders, todos, settings).

Bestehende Datenbanken (Prod) werden von app/db_migrate.py auf diese Revision gestempelt,
statt sie auszuführen. Diese Datei ist eingefroren: keine Änderungen mehr, neue
Schemaänderungen kommen als neue Revision.

Revision ID: 0001
Revises:
Create Date: 2026-12-21
"""
from alembic import op
import sqlalchemy as sa

revision = "0001"
down_revision = None
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "folders",
        sa.Column("id", sa.Integer(), primary_key=True),
        sa.Column("name", sa.String(100), nullable=False),
        # server_default wie auf Prod (dort per ALTER … ADD COLUMN … DEFAULT entstanden).
        sa.Column("color_family", sa.String(16), nullable=False, server_default="steel"),
        sa.Column("color_shade", sa.Integer(), nullable=False, server_default="1"),
        sa.Column("is_system", sa.Boolean(), nullable=False),
        sa.Column("position", sa.Integer(), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.UniqueConstraint("name"),
        sa.CheckConstraint("name <> ''", name="folder_name_not_empty"),
        sa.CheckConstraint(
            "color_family IN ('abyss', 'slate', 'steel', 'mist', 'ice')",
            name="folder_color_family_valid",
        ),
        sa.CheckConstraint("color_shade BETWEEN 1 AND 5", name="folder_color_shade_range"),
    )

    op.create_table(
        "todos",
        sa.Column("id", sa.Integer(), primary_key=True),
        sa.Column("text", sa.Text(), nullable=False),
        sa.Column("folder_id", sa.Integer(), sa.ForeignKey("folders.id"), nullable=False),
        sa.Column("important", sa.Boolean(), nullable=False),
        sa.Column(
            "recurrence",
            sa.Enum("none", "daily", "weekly", "monthly", name="recurrence"),
            nullable=False,
        ),
        sa.Column("recurrence_anchor", sa.Date(), nullable=True),
        sa.Column("due_type", sa.Enum("deadline", "fixed", name="due_type"), nullable=True),
        sa.Column("due_date", sa.Date(), nullable=True),
        sa.Column("due_time", sa.Time(), nullable=True),
        sa.Column("planned_for", sa.Date(), nullable=True),
        sa.Column("completed_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.CheckConstraint("text <> ''", name="todo_text_not_empty"),
        sa.CheckConstraint("(due_type IS NULL) = (due_date IS NULL)", name="todo_due_both_or_none"),
        sa.CheckConstraint(
            "recurrence = 'none' OR recurrence_anchor IS NOT NULL",
            name="todo_recurrence_needs_anchor",
        ),
        sa.CheckConstraint(
            "recurrence = 'none' OR due_type IS NULL",
            name="todo_recurring_no_deadline",
        ),
    )

    op.create_table(
        "settings",
        sa.Column("id", sa.Integer(), primary_key=True),
        sa.Column("timezone", sa.String(64), nullable=False),
        sa.Column("reset_hour", sa.Integer(), nullable=False),
        # server_default nur hier: so haben Zeilen, die vor der Spalte existierten, sofort
        # einen gültigen Wert (entspricht dem früheren ALTER … ADD COLUMN … DEFAULT 2).
        sa.Column("urgent_days", sa.Integer(), nullable=False, server_default="2"),
        sa.CheckConstraint("id = 1", name="settings_single_row"),
        sa.CheckConstraint("reset_hour BETWEEN 0 AND 23", name="settings_reset_hour_range"),
        sa.CheckConstraint("urgent_days BETWEEN 0 AND 14", name="settings_urgent_days_range"),
    )


def downgrade() -> None:
    op.drop_table("todos")
    op.drop_table("folders")
    op.drop_table("settings")
    op.execute("DROP TYPE IF EXISTS due_type")
    op.execute("DROP TYPE IF EXISTS recurrence")
