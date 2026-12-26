from datetime import date, datetime, time

from sqlalchemy import CheckConstraint, DateTime, false, Enum as SAEnum, ForeignKey, Index, String, Text, UniqueConstraint, func, select
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.color_palette import DEFAULT_COLOR_SHADE, DEFAULT_COLOR_SLOT, SHADE_COUNT, SLOT_COUNT
from app.database import Base
from app.enums import DueType, Recurrence


class Profile(Base):
    """Eine Person/ein Gerät mit eigenen Ordnern und Todos. Der Token wird nie im Klartext
    gespeichert, nur sein SHA-256 (siehe app/auth.py)."""

    __tablename__ = "profiles"

    id: Mapped[int] = mapped_column(primary_key=True)
    name: Mapped[str] = mapped_column(String(40), unique=True)
    token_hash: Mapped[str] = mapped_column(String(64), unique=True)
    # Schalter „Unerledigtes automatisch übernehmen“ (siehe serializers.carry_over).
    auto_carry_over: Mapped[bool] = mapped_column(default=False, server_default=false())
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), server_default=func.now()
    )

    __table_args__ = (
        CheckConstraint("char_length(name) BETWEEN 1 AND 40", name="profile_name_length"),
    )


class Folder(Base):
    __tablename__ = "folders"

    id: Mapped[int] = mapped_column(primary_key=True)
    profile_id: Mapped[int] = mapped_column(ForeignKey("profiles.id"))
    name: Mapped[str] = mapped_column(String(100))
    # Farb-Platz (1-6) + Stufe (1-5) statt Hex-Wert - die App löst sie je Theme
    # in einen Hex-Wert auf.
    color_slot: Mapped[int] = mapped_column(default=DEFAULT_COLOR_SLOT)
    color_shade: Mapped[int] = mapped_column(default=DEFAULT_COLOR_SHADE)
    is_system: Mapped[bool] = mapped_column(default=False)
    position: Mapped[int] = mapped_column(default=0)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), server_default=func.now()
    )

    todos: Mapped[list["Todo"]] = relationship(back_populates="folder")

    __table_args__ = (
        UniqueConstraint("profile_id", "name", name="folder_name_unique_per_profile"),
        CheckConstraint("name <> ''", name="folder_name_not_empty"),
        CheckConstraint(f"color_slot BETWEEN 1 AND {SLOT_COUNT}", name="folder_color_slot_range"),
        CheckConstraint(f"color_shade BETWEEN 1 AND {SHADE_COUNT}", name="folder_color_shade_range"),
    )


class Todo(Base):
    __tablename__ = "todos"

    id: Mapped[int] = mapped_column(primary_key=True)
    profile_id: Mapped[int] = mapped_column(ForeignKey("profiles.id"), index=True)
    text: Mapped[str] = mapped_column(Text)
    folder_id: Mapped[int] = mapped_column(ForeignKey("folders.id"))
    important: Mapped[bool] = mapped_column(default=False)
    recurrence: Mapped[Recurrence] = mapped_column(
        SAEnum(Recurrence, name="recurrence", values_callable=lambda e: [m.value for m in e]),
        default=Recurrence.NONE,
    )
    recurrence_anchor: Mapped[date | None]
    due_type: Mapped[DueType | None] = mapped_column(
        SAEnum(DueType, name="due_type", values_callable=lambda e: [m.value for m in e]))
    due_date: Mapped[date | None]
    due_time: Mapped[time | None]  # erst mit Kalender-Feature
    # Fokus-Ansicht: logischer Tag, für den das Todo eingeplant ist (nur einmalige Todos).
    planned_for: Mapped[date | None]
    # Ursprünglicher Plantag, an dem das Todo zum ersten Mal automatisch übernommen wurde.
    carried_since: Mapped[date | None]
    completed_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True))
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), server_default=func.now()
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), server_default=func.now(), onupdate=func.now()
    )

    folder: Mapped[Folder] = relationship(back_populates="todos")

    __table_args__ = (
        CheckConstraint("text <> ''", name="todo_text_not_empty"),
        # due_type und due_date: beide gesetzt oder beide null
        CheckConstraint("(due_type IS NULL) = (due_date IS NULL)", name="todo_due_both_or_none"),
        # wiederkehrend braucht einen Anker
        CheckConstraint(
            "recurrence = 'none' OR recurrence_anchor IS NOT NULL",
            name="todo_recurrence_needs_anchor",
        ),
        # wiederkehrende Todos haben in v1 keine Deadline
        CheckConstraint(
            "recurrence = 'none' OR due_type IS NULL",
            name="todo_recurring_no_deadline",
        ),
    )


class ServerSettings(Base):
    """Genau eine Zeile (id = 1). Die Logik braucht Zeitzone und Reset-Stunde."""

    __tablename__ = "settings"

    id: Mapped[int] = mapped_column(primary_key=True, default=1)
    timezone: Mapped[str] = mapped_column(String(64), default="Europe/Berlin")
    reset_hour: Mapped[int] = mapped_column(default=4)
    urgent_days: Mapped[int] = mapped_column(default=2)

    __table_args__ = (
        CheckConstraint("id = 1", name="settings_single_row"),
        CheckConstraint("reset_hour BETWEEN 0 AND 23", name="settings_reset_hour_range"),
        CheckConstraint("urgent_days BETWEEN 0 AND 14", name="settings_urgent_days_range"),
    )

class Completion(Base):
    """Eine Erledigung (Historie für die Heatmap). `completed_at` am Todo wird bei Routinen
    pro Periode überschrieben und bei „uncomplete“ geleert; hier bleibt jede Erledigung erhalten.
    `todo_id` wird beim Löschen des Todos null, die Historie bleibt. `day` ist der logische Tag
    (reset_hour, Zeitzone) zum Zeitpunkt des Abhakens."""

    __tablename__ = "completions"

    id: Mapped[int] = mapped_column(primary_key=True)
    profile_id: Mapped[int] = mapped_column(ForeignKey("profiles.id"))
    todo_id: Mapped[int | None] = mapped_column(ForeignKey("todos.id", ondelete="SET NULL"))
    completed_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    day: Mapped[date]

    __table_args__ = (Index("ix_completions_profile_day", "profile_id", "day"),)
