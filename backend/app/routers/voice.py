import logging
import time

import anthropic
from fastapi import APIRouter, Depends, HTTPException, status
from pydantic import ValidationError
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError, SQLAlchemyError
from sqlalchemy.orm import Session

from app import claude_client, schemas
from app.auth import current_profile
from app.color_palette import DEFAULT_COLOR_FAMILY, DEFAULT_COLOR_SHADE
from app.database import get_db
from app.enums import DueType, Recurrence
from app.models import Folder, Profile, Todo
from app.serializers import to_read, logical_now, plan_date

log = logging.getLogger(__name__)

router = APIRouter(prefix="/voice-todos", tags=["voice"])

WEEKDAYS = ["Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag"]

# Feste Fehlertexte (keine Details nach außen, siehe describeError in der App).
ERR_CLAUDE_UNUSABLE = "Could not parse response from Claude"
ERR_CLAUDE_UNREACHABLE = "Claude API not reachable"
ERR_CLAUDE_TIMEOUT = "Claude API timed out"
ERR_SAVE_FAILED = "Could not save todos"


def _own_folder_or_404(db: Session, profile: Profile, folder_id: int | None) -> Folder | None:
    """Der angegebene Ordner, wenn er zum Profil gehört (sonst 404); ohne `folder_id` None."""
    if folder_id is None:
        return None
    folder = db.scalar(select(Folder).where(Folder.id == folder_id, Folder.profile_id == profile.id))
    if folder is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Folder not found")
    return folder


def _skipped_text(raw) -> str:
    """Text für `skipped` aus einem (evtl. kaputten) Haiku-Eintrag; nie ein Fehler."""
    text = raw.get("text") if isinstance(raw, dict) else None
    return text.strip()[:200] if isinstance(text, str) else ""


def _validate_items(raw_items) -> tuple[list[schemas.HaikuTodo], list[dict]]:
    """Prüft die Haiku-Liste. Gültige Einträge, dazu `skipped` für Termine (`fixed`) und
    ungültige Einträge. Eine Antwort ohne verwertbaren Eintrag (keine Liste oder lauter
    ungültige) wirft ValueError -> 502, es wird nichts gespeichert."""
    if not isinstance(raw_items, list):
        raise ValueError("Haiku response is not a list")

    valid: list[schemas.HaikuTodo] = []
    skipped: list[dict] = []
    understood = 0  # gültige + Termine; 0 bei nicht-leerer Liste = unbrauchbar
    for raw in raw_items:
        if isinstance(raw, dict) and raw.get("due_type") == DueType.FIXED.value:
            skipped.append({"text": _skipped_text(raw), "reason": "fixed_not_supported"})
            understood += 1
            continue
        try:
            valid.append(schemas.HaikuTodo.model_validate(raw))
            understood += 1
        except ValidationError:
            skipped.append({"text": _skipped_text(raw), "reason": "invalid_item"})
    if raw_items and understood == 0:
        raise ValueError("Haiku response has no usable item")
    return valid, skipped


# TODO: question-Rückfrage bei Unsicherheit noch nicht implementiert (siehe spec-v1.md)
@router.post("", response_model=schemas.VoiceResponse)
def create_voice_todos(
    data: schemas.VoiceRequest,
    db: Session = Depends(get_db),
    profile: Profile = Depends(current_profile),
):
    """Transkript -> Haiku -> Todos.

    - Ist Haiku unsicher: `question` zurückgeben, nichts speichern.
    - Erkannte Termine (`fixed`) und ungültige Einträge nicht verwerfen, sondern unter
      `skipped` melden.
    - Alles (Todos und neue Ordner) wird in EINER Transaktion gespeichert: bei einem Fehler
      bleibt nichts zurück, ein erneutes Senden erzeugt keine Teil-Duplikate.
    """

    current_folder = _own_folder_or_404(db, profile, data.folder_id)

    # Logischer Tag (reset_hour, Zeitzone): Anker, Haiku-Datum und Einplanen nutzen denselben Tag.
    today, day_start = logical_now(db)

    folders = db.scalars(select(Folder).where(Folder.profile_id == profile.id)).all()
    folder_by_name = {f.name: f.id for f in folders}
    system_folder = db.scalar(
        select(Folder).where(Folder.is_system, Folder.profile_id == profile.id)
    )
    system_folder_id = system_folder.id if system_folder else None
    current_folder_name = current_folder.name if current_folder else (
        system_folder.name if system_folder else "Allgemein"
    )
    # Ohne erkennbaren Ordner: aktueller Ordner, sonst "Allgemein" (per is_system gesucht,
    # da "Allgemein" umbenannt werden darf) - ein angelegtes Todo muss immer einen Ordner haben.
    default_folder_id = data.folder_id if current_folder else system_folder_id

    log.debug("Transkript-Länge: %d", len(data.text))
    start = time.perf_counter()
    try:
        raw_items = claude_client.parse_transcript(
            text=data.text,
            today_iso=today.isoformat(),
            weekday=WEEKDAYS[today.weekday()],
            folder_names=list(folder_by_name.keys()),
            current_folder=current_folder_name,
        )
        items, skipped = _validate_items(raw_items)
    except (ValueError, KeyError, IndexError) as e:
        log.error("Haiku-Antwort nicht verwertbar (%s)", type(e).__name__)
        raise HTTPException(status_code=status.HTTP_502_BAD_GATEWAY, detail=ERR_CLAUDE_UNUSABLE)
    except anthropic.APITimeoutError:
        log.error("Claude API Timeout nach %.0f s", claude_client.PARSE_TIMEOUT_S)
        raise HTTPException(status_code=status.HTTP_504_GATEWAY_TIMEOUT, detail=ERR_CLAUDE_TIMEOUT)
    except anthropic.APIError as e:
        status_code = getattr(e, "status_code", None)
        log.error("Claude API Fehler (%s, status_code=%s)", type(e).__name__, status_code)
        raise HTTPException(status_code=status.HTTP_502_BAD_GATEWAY, detail=ERR_CLAUDE_UNREACHABLE)
    claude_ms = (time.perf_counter() - start) * 1000
    if skipped:
        log.warning("%d Haiku-Einträge übersprungen", len(skipped))

    created: list[Todo] = []
    created_folders: list[Folder] = []
    next_folder_position = max((f.position for f in folders), default=-1) + 1

    try:
        for item in items:
            folder_name = item.folder
            if folder_name in folder_by_name:
                folder_id = folder_by_name[folder_name]
            elif item.new_folder and folder_name:
                new_folder = Folder(
                    profile_id=profile.id,
                    name=folder_name,
                    color_family=DEFAULT_COLOR_FAMILY,
                    color_shade=DEFAULT_COLOR_SHADE,
                    position=next_folder_position,
                )
                try:
                    # Savepoint: nur ein Namenskonflikt wird abgefangen, der Rest der
                    # Transaktion bleibt erhalten.
                    with db.begin_nested():
                        db.add(new_folder)
                        db.flush()
                except IntegrityError:
                    # Name existiert doch schon (Race oder Groß-/Kleinschreibung) -> nachschlagen
                    existing = db.scalar(
                        select(Folder).where(
                            Folder.name == folder_name, Folder.profile_id == profile.id
                        )
                    )
                    folder_id = existing.id if existing else default_folder_id
                else:
                    next_folder_position += 1
                    folder_by_name[folder_name] = new_folder.id
                    created_folders.append(new_folder)
                    folder_id = new_folder.id
            else:
                folder_id = default_folder_id

            todo = Todo(
                profile_id=profile.id,
                text=item.text,
                folder_id=folder_id,
                important=item.important,
                recurrence=item.recurrence,
                recurrence_anchor=today if item.recurrence != Recurrence.NONE else None,
                due_type=item.due_type,
                due_date=item.due_date,
                # Fokus-Ansicht: nur einmalige Todos werden direkt eingeplant.
                planned_for=plan_date(today, data.plan) if item.recurrence == Recurrence.NONE else None,
            )
            db.add(todo)
            created.append(todo)

        db.commit()  # ein einziger Commit für alles
        for todo in created:
            db.refresh(todo)
        for folder in created_folders:
            db.refresh(folder)
    except SQLAlchemyError as e:
        db.rollback()
        log.error("Sprach-Todos nicht gespeichert, Rollback (%s)", type(e).__name__)
        raise HTTPException(status_code=status.HTTP_500_INTERNAL_SERVER_ERROR, detail=ERR_SAVE_FAILED)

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
def correct_voice_text(
    data: schemas.CorrectRequest,
    db: Session = Depends(get_db),
    profile: Profile = Depends(current_profile),
):
    """Korrigiert Spracherkennungsfehler im Transkript, bevor der Bestätigungsschritt es zeigt.

    Speichert nichts. Schlägt der Haiku-Call fehl oder ist die Antwort nicht parsbar, kommt
    der Originaltext mit `changed=false` zurück (Gesagtes darf nie verloren gehen).
    """

    current_folder = _own_folder_or_404(db, profile, data.folder_id)

    folders = db.scalars(select(Folder).where(Folder.profile_id == profile.id)).all()
    folder_names = [f.name for f in folders]
    current_folder_name = current_folder.name if current_folder else "Allgemein"

    recent_rows = db.scalars(
        select(Todo.text)
        .where(Todo.profile_id == profile.id)
        .order_by(Todo.created_at.desc())
        .limit(RECENT_TODOS_LIMIT)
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