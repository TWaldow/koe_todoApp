from datetime import datetime
from zoneinfo import ZoneInfo

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app import schemas
from app.auth import require_token
from app.color_palette import DEFAULT_COLOR_FAMILY, DEFAULT_COLOR_SHADE
from app.database import get_db
from app.enums import DueType, Recurrence
from app.models import Folder, ServerSettings, Todo
from app.serializers import to_read, logical_now, plan_date
from app import claude_client

import anthropic

import logging
import time

log = logging.getLogger(__name__)

router = APIRouter(prefix="/voice-todos", tags=["voice"], dependencies=[Depends(require_token)])

WEEKDAYS = ["Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag"]


# TODO: question-Rückfrage bei Unsicherheit noch nicht implementiert (siehe spec-v1.md)
@router.post("", response_model=schemas.VoiceResponse)
def create_voice_todos(data: schemas.VoiceRequest, db: Session = Depends(get_db)):
    """Transkript -> Haiku -> Todos.

    - Ist Haiku unsicher: `question` zurückgeben, nichts speichern.
    - Erkannte Termine (`fixed`) nicht verwerfen, sondern unter `skipped` melden.
    """

    if data.folder_id is not None and db.get(Folder, data.folder_id) is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Folder not found")

    settings = db.get(ServerSettings, 1)
    today = datetime.now(ZoneInfo(settings.timezone)).date()

    folders = db.scalars(select(Folder)).all()
    folder_by_name = {f.name: f.id for f in folders}
    current_folder = db.get(Folder, data.folder_id) if data.folder_id else None
    system_folder_id = db.scalar(select(Folder.id).where(Folder.is_system))
    current_folder_name = current_folder.name if current_folder else (
        db.get(Folder, system_folder_id).name if system_folder_id else "Allgemein"
    )
    # Ohne erkennbaren Ordner: aktueller Ordner, sonst "Allgemein" (per is_system gesucht,
    # da "Allgemein" umbenannt werden darf) - ein angelegtes Todo muss immer einen Ordner haben.
    default_folder_id = data.folder_id if current_folder else system_folder_id

    logical_today, _ = logical_now(db)

    log.debug("Transkript-Länge: %d", len(data.text))
    start = time.perf_counter()
    try:
        items = claude_client.parse_transcript(
            text=data.text,
            today_iso=today.isoformat(),
            weekday=WEEKDAYS[today.weekday()],
            folder_names=list(folder_by_name.keys()),
            current_folder=current_folder_name,
        )
    except (ValueError, KeyError, IndexError) as e:
        log.error("Haiku-Antwort nicht parsebar (%s)", type(e).__name__)
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY,
            detail="Could not parse response from Claude",
        )
    except anthropic.APIError as e:
        status_code = getattr(e, "status_code", None)
        log.error("Claude API Fehler (%s, status_code=%s)", type(e).__name__, status_code)
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY,
            detail="Claude API not reachable",
        )
    claude_ms = (time.perf_counter() - start) * 1000

    created: list[Todo] = []
    created_folders: list[Folder] = []
    skipped: list[dict] = []
    next_folder_position = max((f.position for f in folders), default=-1) + 1

    for item in items:
        due_type = item.get("due_type")

        if due_type == DueType.FIXED.value:
            skipped.append({"text": item["text"], "reason": "fixed_not_supported"})
            continue

        folder_name = item.get("folder")
        if folder_name in folder_by_name:
            folder_id = folder_by_name[folder_name]
        elif item.get("new_folder") and folder_name:
            new_folder = Folder(
                name=folder_name,
                color_family=DEFAULT_COLOR_FAMILY,
                color_shade=DEFAULT_COLOR_SHADE,
                position=next_folder_position,
            )
            db.add(new_folder)
            try:
                db.flush()
            except IntegrityError:
                # Name existiert doch schon (Race oder Groß-/Kleinschreibung) -> nachschlagen
                db.rollback()
                existing = db.scalar(select(Folder).where(Folder.name == folder_name))
                folder_id = existing.id if existing else default_folder_id
            else:
                next_folder_position += 1
                folder_by_name[folder_name] = new_folder.id
                created_folders.append(new_folder)
                folder_id = new_folder.id
        else:
            folder_id = default_folder_id

        recurrence = Recurrence(item.get("recurrence", "none"))

        todo = Todo(
            text=item["text"],
            folder_id=folder_id,
            important=item.get("important", False),
            recurrence=recurrence,
            recurrence_anchor=today if recurrence != Recurrence.NONE else None,
            due_type=DueType(due_type) if due_type else None,
            due_date=item.get("due_date"),
            # Fokus-Ansicht: nur einmalige Todos werden direkt eingeplant.
            planned_for=plan_date(logical_today, data.plan) if recurrence == Recurrence.NONE else None,
        )
        db.add(todo)
        created.append(todo)

        db.commit()
    today, day_start = logical_now(db)
    for todo in created:
        db.refresh(todo)
    for folder in created_folders:
        db.refresh(folder)

    log.info(
        "Haiku-Call %.0f ms, %d Todos erzeugt, %d übersprungen",
        claude_ms, len(created), len(skipped),
    )
    return schemas.VoiceResponse(
        created=[to_read(t, today, day_start) for t in created],
        skipped=skipped,
        created_folders=[schemas.FolderRead.model_validate(f) for f in created_folders],
        question=None,
    )


# Zuletzt angelegte Todos als Kontext für die Korrektur: Gesamtlänge begrenzt, damit der
# Haiku-Call klein und schnell bleibt.
RECENT_TODOS_LIMIT = 50
RECENT_TODOS_CHAR_BUDGET = 2000


@router.post("/correct", response_model=schemas.CorrectResponse)
def correct_voice_text(data: schemas.CorrectRequest, db: Session = Depends(get_db)):
    """Korrigiert Spracherkennungsfehler im Transkript, bevor der Bestätigungsschritt es zeigt.

    Speichert nichts. Schlägt der Haiku-Call fehl oder ist die Antwort nicht parsbar, kommt
    der Originaltext mit `changed=false` zurück (Gesagtes darf nie verloren gehen).
    """

    if data.folder_id is not None and db.get(Folder, data.folder_id) is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Folder not found")

    folders = db.scalars(select(Folder)).all()
    folder_names = [f.name for f in folders]
    current_folder = db.get(Folder, data.folder_id) if data.folder_id else None
    current_folder_name = current_folder.name if current_folder else "Allgemein"

    recent_rows = db.scalars(
        select(Todo.text).order_by(Todo.created_at.desc()).limit(RECENT_TODOS_LIMIT)
    ).all()
    recent_todos: list[str] = []
    seen: set[str] = set()
    budget = RECENT_TODOS_CHAR_BUDGET
    for todo_text in recent_rows:
        if todo_text in seen or len(todo_text) > budget:
            continue
        seen.add(todo_text)
        recent_todos.append(todo_text)
        budget -= len(todo_text)

    start = time.perf_counter()
    try:
        corrected_text = claude_client.correct_transcript(
            text=data.text,
            current_folder=current_folder_name,
            folder_names=folder_names,
            recent_todos=recent_todos,
        )
    except Exception:
        ms = (time.perf_counter() - start) * 1000
        log.exception("Haiku-Korrektur fehlgeschlagen (%.0f ms)", ms)
        return schemas.CorrectResponse(corrected_text=data.text, changed=False)

    ms = (time.perf_counter() - start) * 1000
    changed = corrected_text != data.text
    log.info("Korrektur-Call %.0f ms, changed=%s", ms, changed)
    log.debug("Original: %r Korrektur: %r", data.text, corrected_text)
    return schemas.CorrectResponse(corrected_text=corrected_text, changed=changed)