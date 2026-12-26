from datetime import date, datetime
from typing import Annotated, Literal
from zoneinfo import ZoneInfo

from pydantic import BaseModel, ConfigDict, Field, field_validator, model_validator

from app.color_palette import DEFAULT_COLOR_SHADE, DEFAULT_COLOR_SLOT, SHADE_COUNT, SLOT_COUNT
from app.enums import DueType, Recurrence

HexColor = Annotated[str, Field(pattern=r"^#[0-9A-Fa-f]{6}$")]
ColorSlot = Annotated[int, Field(ge=1, le=SLOT_COUNT)]
ColorShade = Annotated[int, Field(ge=1, le=SHADE_COUNT)]


# ---------- Folder ----------


class FolderCreate(BaseModel):
    name: str = Field(min_length=1, max_length=100)
    color_slot: ColorSlot = DEFAULT_COLOR_SLOT
    color_shade: ColorShade = DEFAULT_COLOR_SHADE


class FolderUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=100)
    color_slot: ColorSlot | None = None
    color_shade: ColorShade | None = None
    position: int | None = None


class FolderOrder(BaseModel):
    """Neue Reihenfolge: alle Ordner-IDs des Profils, jede genau einmal (Index = `position`)."""

    folder_ids: list[int]


class FolderRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    name: str
    color_slot: int
    color_shade: int
    is_system: bool
    position: int
    created_at: datetime


# ---------- Todo ----------


class TodoCreate(BaseModel):
    text: str = Field(min_length=1)
    folder_id: int | None = None  # None -> Ordner "Allgemein" (setzt der Router)
    important: bool = False
    recurrence: Recurrence = Recurrence.NONE
    due_type: DueType | None = None
    due_date: date | None = None
    # recurrence_anchor kommt nicht vom Client, der Server setzt ihn auf heute.

    @model_validator(mode="after")
    def check_due_rules(self):
        if (self.due_type is None) != (self.due_date is None):
            raise ValueError("due_type und due_date müssen beide gesetzt oder beide leer sein")
        if self.recurrence != Recurrence.NONE and self.due_type is not None:
            raise ValueError("Wiederkehrende Todos haben in v1 keine Deadline")
        return self


class TodoUpdate(BaseModel):
    """PATCH: nur gesendete Felder ändern.

    Im Router mit `model_dump(exclude_unset=True)` auslesen, damit "nicht gesendet"
    und "explizit null" (z. B. Deadline entfernen) unterscheidbar bleiben.
    Die Deadline-Regeln müssen dort gegen den bestehenden Datensatz geprüft
    werden, weil hier nur die gesendeten Felder vorliegen.
    """

    text: str | None = Field(default=None, min_length=1)
    folder_id: int | None = None
    important: bool | None = None
    recurrence: Recurrence | None = None
    due_type: DueType | None = None
    due_date: date | None = None


class TodoRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    text: str
    folder_id: int
    important: bool
    recurrence: Recurrence
    recurrence_anchor: date | None
    due_type: DueType | None
    due_date: date | None
    completed_at: datetime | None
    created_at: datetime
    updated_at: datetime
    # Fokus-Ansicht: nur gesetzt, solange der Plantag heute oder in der Zukunft liegt
    # (ein vergangener Plan zählt als nicht geplant, siehe serializers.to_read).
    planned_for: date | None = None
    planned_day: Literal["today", "tomorrow"] | None = None
    # Gestern (oder früher) geplant, nicht geschafft und noch offen (Kennzeichen in den Vorschlägen).
    carried_over: bool = False
    # Automatisch übernommen (Profil-Schalter): ursprünglicher Plantag und Tage seitdem.
    carried_since: date | None = None
    carried_days: int | None = None
    # Berechnete Felder: stehen nicht in der DB, werden beim Lesen ergänzt
    # (Logik kommt später nach recurrence.py).
    is_done: bool
    days_until_due: int | None


class PlanRequest(BaseModel):
    day: Literal["today", "tomorrow"] | None


# ---------- Voice ----------


class HaikuTodo(BaseModel):
    """Ein Eintrag aus der Haiku-Antwort (`/voice-todos`). Die Antwort ist externe, unsichere
    Eingabe: Sie wird hier geprüft, bevor etwas in die Datenbank geht. Unbekannte Felder
    werden ignoriert; `null` bei optionalen Feldern zählt als Standardwert."""

    text: str = Field(min_length=1, max_length=2000)
    folder: str | None = Field(default=None, max_length=100)
    new_folder: bool = False
    important: bool = False
    recurrence: Recurrence = Recurrence.NONE
    due_type: DueType | None = None
    due_date: date | None = None

    @field_validator("text", "folder", mode="before")
    @classmethod
    def strip_text(cls, v):
        if isinstance(v, str):
            v = v.strip()
            return v
        return v

    @field_validator("new_folder", "important", mode="before")
    @classmethod
    def none_is_false(cls, v):
        return False if v is None else v

    @field_validator("recurrence", mode="before")
    @classmethod
    def none_is_no_recurrence(cls, v):
        return Recurrence.NONE if v is None else v

    @field_validator("folder", mode="after")
    @classmethod
    def empty_folder_is_none(cls, v):
        return v or None

    @model_validator(mode="after")
    def check_due_rules(self):
        if (self.due_type is None) != (self.due_date is None):
            raise ValueError("due_type und due_date müssen beide gesetzt oder beide leer sein")
        if self.recurrence != Recurrence.NONE and self.due_type is not None:
            raise ValueError("Wiederkehrende Todos haben in v1 keine Deadline")
        return self


class VoiceRequest(BaseModel):
    text: str = Field(min_length=1)
    folder_id: int | None = None
    plan: Literal["today", "tomorrow"] | None = None  # angelegte einmalige Todos direkt einplanen
    answer: str | None = None  # Antwort auf eine Rückfrage von Haiku


class SkippedItem(BaseModel):
    text: str
    reason: str  # z. B. "fixed_not_supported"


class VoiceResponse(BaseModel):
    created: list[TodoRead]
    skipped: list[SkippedItem]
    created_folders: list[FolderRead] = []  # per Sprache neu angelegte Ordner
    question: str | None = None  # gesetzt -> nichts wurde gespeichert


class CorrectRequest(BaseModel):
    text: str = Field(min_length=1)
    folder_id: int | None = None


class CorrectResponse(BaseModel):
    corrected_text: str
    changed: bool


# ---------- Settings ----------


class SettingsRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    timezone: str
    reset_hour: int
    urgent_days: int


class SettingsUpdate(BaseModel):
    timezone: str | None = None
    reset_hour: int | None = Field(default=None, ge=0, le=23)
    urgent_days: int | None = Field(default=None, ge=0, le=14)

    @field_validator("timezone")
    @classmethod
    def check_timezone(cls, v: str | None) -> str | None:
        if v is not None:
            try:
                ZoneInfo(v)
            except Exception:
                raise ValueError(f"Unbekannte Zeitzone: {v}")
        return v

# ---------- Profile ----------

class ProfileRead(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    name: str
    auto_carry_over: bool


class ProfileUpdate(BaseModel):
    auto_carry_over: bool


# ---------- Statistik ----------


class CompletionDay(BaseModel):
    """Anzahl Erledigungen an einem logischen Tag (nur Tage mit count > 0)."""

    day: date
    count: int
