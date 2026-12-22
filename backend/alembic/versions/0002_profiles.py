"""Profile: Tabelle `profiles`, `profile_id` an folders und todos.

Legt das Startprofil „Terry“ an (token_hash = SHA-256 von API_TOKEN aus der Umgebung), ordnet
alle bestehenden Ordner und Todos zu und setzt dann NOT NULL und die neuen Constraints
(Ordnername eindeutig je Profil statt global). Fehlt API_TOKEN, bricht die Migration ab.
Nach dieser Revision braucht nichts mehr API_TOKEN.

Downgrade: entfernt Profile und `profile_id`; der globale UNIQUE(name) auf folders kommt
zurück und schlägt fehl, wenn zwei Profile gleich benannte Ordner haben. Dann vorher
umbenennen.

Revision ID: 0002
Revises: 0001
Create Date: 2026-12-22
"""
import hashlib
import os

from alembic import op
import sqlalchemy as sa

revision = "0002"
down_revision = "0001"
branch_labels = None
depends_on = None

STARTER_PROFILE = "Terry"


def upgrade() -> None:
    api_token = os.environ.get("API_TOKEN", "")
    if not api_token:
        # Auch aus backend/.env lesen, falls die Migration außerhalb des Containers läuft.
        from app.config import env

        api_token = env.api_token
    if not api_token:
        raise RuntimeError(
            "Migration 0002 braucht API_TOKEN (Umgebung oder backend/.env): der bisherige "
            "Token wird zum Token des Startprofils 'Terry'. Setze API_TOKEN und starte neu."
        )
    token_hash = hashlib.sha256(api_token.encode()).hexdigest()

    op.create_table(
        "profiles",
        sa.Column("id", sa.Integer(), primary_key=True),
        sa.Column("name", sa.String(40), nullable=False),
        sa.Column("token_hash", sa.String(64), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), server_default=sa.func.now(), nullable=False),
        sa.UniqueConstraint("name"),
        sa.UniqueConstraint("token_hash"),
        sa.CheckConstraint("char_length(name) BETWEEN 1 AND 40", name="profile_name_length"),
    )

    bind = op.get_bind()
    profile_id = bind.execute(
        sa.text("INSERT INTO profiles (name, token_hash) VALUES (:name, :hash) RETURNING id"),
        {"name": STARTER_PROFILE, "hash": token_hash},
    ).scalar_one()

    # Spalten zuerst nullable, befüllen, dann NOT NULL.
    op.add_column("folders", sa.Column("profile_id", sa.Integer(), nullable=True))
    op.add_column("todos", sa.Column("profile_id", sa.Integer(), nullable=True))
    bind.execute(sa.text("UPDATE folders SET profile_id = :p"), {"p": profile_id})
    bind.execute(sa.text("UPDATE todos SET profile_id = :p"), {"p": profile_id})

    # Frische Datenbank: es gab nie einen Systemordner (das Seeding im Backend entfällt).
    has_system = bind.execute(
        sa.text("SELECT 1 FROM folders WHERE profile_id = :p AND is_system"), {"p": profile_id}
    ).first()
    if has_system is None:
        bind.execute(
            sa.text(
                "INSERT INTO folders (profile_id, name, color_family, color_shade, is_system, position) "
                "VALUES (:p, 'Allgemein', 'steel', 1, true, 0)"
            ),
            {"p": profile_id},
        )

    op.alter_column("folders", "profile_id", nullable=False)
    op.alter_column("todos", "profile_id", nullable=False)
    op.create_foreign_key("fk_folders_profile_id", "folders", "profiles", ["profile_id"], ["id"])
    op.create_foreign_key("fk_todos_profile_id", "todos", "profiles", ["profile_id"], ["id"])
    op.create_index("ix_todos_profile_id", "todos", ["profile_id"])

    # Name nicht mehr global eindeutig, sondern je Profil. Der Name des alten Constraints ist
    # der Postgres-Standard (so auch auf Prod, das per create_all entstand).
    op.execute("ALTER TABLE folders DROP CONSTRAINT IF EXISTS folders_name_key")
    op.create_unique_constraint("folder_name_unique_per_profile", "folders", ["profile_id", "name"])


def downgrade() -> None:
    op.drop_constraint("folder_name_unique_per_profile", "folders", type_="unique")
    op.create_unique_constraint("folders_name_key", "folders", ["name"])
    op.drop_index("ix_todos_profile_id", table_name="todos")
    op.drop_constraint("fk_todos_profile_id", "todos", type_="foreignkey")
    op.drop_constraint("fk_folders_profile_id", "folders", type_="foreignkey")
    op.drop_column("todos", "profile_id")
    op.drop_column("folders", "profile_id")
    op.drop_table("profiles")
