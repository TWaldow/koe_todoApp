from datetime import date, datetime, time, timedelta, timezone
from typing import Literal
from zoneinfo import ZoneInfo

from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy import and_, or_, select
from sqlalchemy.orm import Session

from app import schemas
from app.database import get_db
from app.enums import DueType, Recurrence
from app.models import Completion, Folder, Profile, ServerSettings, Todo

from app.auth import current_profile
from app import recurrence
from app.serializers import carry_over, to_read, logical_now, plan_date

router = APIRouter(prefix="/todos", tags=["todos"])
# ---------- Hilfsfunktionen (wandern später nach recurrence.py) ----------


def get_todo_or_404(db: Session, profile: Profile, todo_id: int) -> Todo:
    carry_over(db, profile)  # Plan-Stand vor dem Lesen aktualisieren (Profil-Schalter)
    todo = db.scalar(select(Todo).where(Todo.id == todo_id, Todo.profile_id == profile.id))
    if todo is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Todo not found")
    return todo


def require_folder(db: Session, profile: Profile, folder_id: int) -> None:
    """404, wenn der Ordner nicht existiert oder zu einem anderen Profil gehört."""
    if db.scalar(select(Folder.id).where(Folder.id == folder_id, Folder.profile_id == profile.id)) is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Folder not found")


def is_urgent(today: date, urgent_days: int):
    """Dringend-Bedingung (spec-v1.md Abschnitt 2): einmalig, Deadline, offen,
    <= `urgent_days` Tage bis fällig. `important` spielt keine Rolle. Genutzt von
    `/todos/urgent` und zum Ausschluss aus `GET /todos`, damit Dringende nicht
    zusätzlich unter „Einmalig“ erscheinen."""
    return and_(
        Todo.recurrence == Recurrence.NONE,
        Todo.due_type == DueType.DEADLINE,
        Todo.completed_at.is_(None),
        Todo.due_date <= today + timedelta(days=urgent_days),
    )


# ---------- Lesen ----------

@router.get("", response_model=list[schemas.TodoRead])
def list_todos(
    folder_id: int | None = None,
    view: Literal["routine"] | None = None,
    db: Session = Depends(get_db),
    profile: Profile = Depends(current_profile),
):
    """Sichtbare Todos eines Ordners (`folder_id`) oder alle wiederkehrenden (`view=routine`)."""
    if (view is None) == (folder_id is None):
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Exactly one of folder_id or view=routine is required",
        )

    carry_over(db, profile)
    today, day_start = logical_now(db)
    urgent_days = db.get(ServerSettings, 1).urgent_days
    stmt = select(Todo).where(Todo.profile_id == profile.id)

    if view == "routine":
        stmt = stmt.where(Todo.recurrence != Recurrence.NONE)
    else:
        require_folder(db, profile, folder_id)
        # Einmalige sind sichtbar, solange offen oder heute erledigt. Wiederkehrende immer.
        # Dringende werden ausgeschlossen, die haben ihren eigenen Bereich (spec-v1.md Abschnitt 2).
        stmt = stmt.where(
            Todo.folder_id == folder_id,
            or_(
                Todo.recurrence != Recurrence.NONE,
                Todo.completed_at.is_(None),
                Todo.completed_at >= day_start,
            ),
            # NULL-sicher: Ohne Deadline ist die Dringend-Bedingung NULL (nicht FALSE), und
            # NOT NULL wuerde das Todo faelschlich ausfiltern - daher "IS NOT true".
            is_urgent(today, urgent_days).is_not(True),
        )

    # Wichtig vor nicht wichtig, dann Deadline (nächste Fälligkeit zuerst, ohne Deadline ans
    # Ende), dann Erstellungsdatum (ältestes zuerst). Erledigte werden danach ans Ende jedes
    # Abschnitts verschoben (siehe unten) - is_done ist aus completed_at berechnet und bei
    # Wiederkehrenden periodenabhängig, daher kein SQL-Kriterium.
    todos = db.scalars(
        stmt.order_by(
            Todo.important.desc(),
            Todo.due_date.is_(None),
            Todo.due_date,
            Todo.created_at,
            Todo.id,
        )
    ).all()
    # Stabil (behält obige Reihenfolge innerhalb von offen/erledigt bei).
    todos.sort(key=lambda t: recurrence.is_done(t, today, day_start))
    return [to_read(t, today, day_start) for t in todos]


@router.get("/urgent", response_model=list[schemas.TodoRead])
def list_urgent(
    folder_id: int | None = None,
    within_days: int | None = Query(default=None, ge=0, le=14),
    db: Session = Depends(get_db),
    profile: Profile = Depends(current_profile),
):
    """Dringend-Bereich eines Ordners: einmalig, Deadline, offen, <= `urgent_days` Tage bis
    fällig (Einstellungen). Ohne `folder_id` nicht angefragt - jeder Ordner zeigt nur seine
    eigenen Dringenden (auch Allgemein nur seine, nicht die anderer Ordner). Sortierung:
    `due_date` aufsteigend (am längsten Überfälliges oben), dann wichtig vor nicht wichtig.
    Optional `within_days` (0-14) ersetzt `urgent_days` für diese Anfrage."""
    carry_over(db, profile)
    today, day_start = logical_now(db)
    urgent_days = db.get(ServerSettings, 1).urgent_days
    if within_days is not None:
        urgent_days = within_days
    stmt = select(Todo).where(Todo.profile_id == profile.id, is_urgent(today, urgent_days))
    if folder_id is not None:
        require_folder(db, profile, folder_id)
        stmt = stmt.where(Todo.folder_id == folder_id)
    todos = db.scalars(stmt.order_by(Todo.due_date, Todo.important.desc())).all()
    return [to_read(t, today, day_start) for t in todos]


def _sorted_open_first(todos: list[Todo], today: date, day_start: datetime) -> list[Todo]:
    """Standardsortierung (spec-v1.md Abschnitt 2): wichtig, Deadline, Alter; Erledigte ans Ende."""
    todos.sort(
        key=lambda t: (
            recurrence.is_done(t, today, day_start),
            not t.important,
            t.due_date is None,
            t.due_date or date.max,
            t.created_at,
            t.id,
        )
    )
    return todos


@router.get("/planned", response_model=list[schemas.TodoRead])
def list_planned(
    day: Literal["today", "tomorrow"],
    db: Session = Depends(get_db),
    profile: Profile = Depends(current_profile),
):
    """Fokus-Ansicht: einmalige Todos mit `planned_for` = dieser logische Tag. Offene zuerst,
    bei `today` dahinter die heute erledigten. Ein vergangener Plan zählt nicht (er matcht
    nie `planned_for == Tag`), daher kein Reset-Job."""
    carry_over(db, profile)
    today, day_start = logical_now(db)
    stmt = select(Todo).where(
        Todo.profile_id == profile.id,
        Todo.recurrence == Recurrence.NONE,
        Todo.planned_for == plan_date(today, day),
    )
    if day == "today":
        stmt = stmt.where(or_(Todo.completed_at.is_(None), Todo.completed_at >= day_start))
    else:
        stmt = stmt.where(Todo.completed_at.is_(None))
    todos = _sorted_open_first(list(db.scalars(stmt).all()), today, day_start)
    return [to_read(t, today, day_start) for t in todos]


SUGGESTION_DAYS = 7
SUGGESTION_LIMIT = 10


@router.get("/suggestions", response_model=list[schemas.TodoRead])
def list_suggestions(db: Session = Depends(get_db), profile: Profile = Depends(current_profile)):
    """Vorschläge für Morgen: erst „gestern geplant, nicht geschafft“ (`planned_for` < heute, offen,
    auch ohne Deadline; `carried_over = true`), dann offene einmalige Todos aller Ordner mit
    Deadline in den nächsten 7 Tagen (inkl. überfällig); zusammen max. 10. Dringend+wichtig,
    dringend, wichtig, normal; innerhalb nach `due_date`. Für HEUTE Geplante fehlen (sie stehen
    in `/todos/planned?day=today`); für morgen Geplante sind enthalten (`planned_day` zeigt das)."""
    carry_over(db, profile)
    today, day_start = logical_now(db)
    urgent_days = db.get(ServerSettings, 1).urgent_days
    not_planned_today = or_(Todo.planned_for.is_(None), Todo.planned_for != today)

    def rank(t: Todo) -> int:
        if t.due_date is None:
            return 4
        urgent = t.due_date <= today + timedelta(days=urgent_days)
        return 0 if urgent and t.important else 1 if urgent else 2 if t.important else 3

    def order(t: Todo):
        return (rank(t), t.due_date or date.max, t.created_at, t.id)

    carried = sorted(
        db.scalars(
            select(Todo).where(
                Todo.profile_id == profile.id,
                Todo.recurrence == Recurrence.NONE,
                Todo.completed_at.is_(None),
                Todo.planned_for < today,
            )
        ).all(),
        key=order,
    )
    carried_ids = {t.id for t in carried}
    by_deadline = sorted(
        (
            t
            for t in db.scalars(
                select(Todo).where(
                    Todo.profile_id == profile.id,
                    Todo.recurrence == Recurrence.NONE,
                    Todo.completed_at.is_(None),
                    Todo.due_type == DueType.DEADLINE,
                    Todo.due_date <= today + timedelta(days=SUGGESTION_DAYS),
                    not_planned_today,
                )
            ).all()
            if t.id not in carried_ids
        ),
        key=order,
    )
    todos = (carried + by_deadline)[:SUGGESTION_LIMIT]
    return [to_read(t, today, day_start) for t in todos]


@router.get("/open", response_model=list[schemas.TodoRead])
def list_open(db: Session = Depends(get_db), profile: Profile = Depends(current_profile)):
    """Alle offenen einmaligen Todos aller Ordner („Alle offenen“), nach Ordner-`position`,
    dann Standardsortierung. Ohne die für HEUTE Geplanten (die gehören zu Heute)."""
    carry_over(db, profile)
    today, day_start = logical_now(db)
    rows = db.execute(
        select(Todo, Folder.position)
        .join(Folder, Folder.id == Todo.folder_id)
        .where(
            Todo.profile_id == profile.id,
            Todo.recurrence == Recurrence.NONE,
            Todo.completed_at.is_(None),
            or_(Todo.planned_for.is_(None), Todo.planned_for != today),
        )
    ).all()
    position = {t.id: p for t, p in rows}
    todos = _sorted_open_first([t for t, _ in rows], today, day_start)
    todos.sort(key=lambda t: (position[t.id], t.folder_id))  # stabil: Standardsortierung bleibt
    return [to_read(t, today, day_start) for t in todos]


# ---------- Anlegen / Ändern / Löschen ----------

@router.post("", response_model=schemas.TodoRead, status_code=status.HTTP_201_CREATED)
def create_todo(
    data: schemas.TodoCreate,
    db: Session = Depends(get_db),
    profile: Profile = Depends(current_profile),
):
    """Manuell anlegen. Ohne `folder_id` -> Allgemein. Bei Wiederholung: Anker = heute."""
    if data.due_type == DueType.FIXED:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail="due_type 'fixed' is not supported in v1",
        )

    if data.folder_id is None:
        folder_id = db.scalar(
            select(Folder.id).where(Folder.is_system, Folder.profile_id == profile.id)
        )
    else:
        require_folder(db, profile, data.folder_id)
        folder_id = data.folder_id

    today, day_start = logical_now(db)
    todo = Todo(
        profile_id=profile.id,
        text=data.text,
        folder_id=folder_id,
        important=data.important,
        recurrence=data.recurrence,
        recurrence_anchor=today if data.recurrence != Recurrence.NONE else None,
        due_type=data.due_type,
        due_date=data.due_date,
    )
    db.add(todo)
    db.commit()
    db.refresh(todo)
    return to_read(todo, today, day_start)


@router.patch("/{todo_id}", response_model=schemas.TodoRead)
def update_todo(
    todo_id: int,
    data: schemas.TodoUpdate,
    db: Session = Depends(get_db),
    profile: Profile = Depends(current_profile),
):
    """Bearbeiten. Ändert sich `recurrence`, wird der Anker auf heute gesetzt."""
    todo = get_todo_or_404(db, profile, todo_id)
    changes = data.model_dump(exclude_unset=True)

    # Diese Felder dürfen nicht explizit null sein (Deadline entfernen ist dagegen erlaubt)
    for field in ("text", "folder_id", "important", "recurrence"):
        if field in changes and changes[field] is None:
            raise HTTPException(
                status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
                detail=f"{field} must not be null",
            )

    if "folder_id" in changes:
        require_folder(db, profile, changes["folder_id"])

    # Deadline-Regeln gegen den Zustand NACH der Änderung prüfen
    new_recurrence = changes.get("recurrence", todo.recurrence)
    new_due_type = changes.get("due_type", todo.due_type)
    new_due_date = changes.get("due_date", todo.due_date)
    if (new_due_type is None) != (new_due_date is None):
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail="due_type and due_date must both be set or both be empty",
        )
    if new_recurrence != Recurrence.NONE and new_due_type is not None:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail="Recurring todos cannot have a deadline in v1",
        )
    if new_due_type == DueType.FIXED:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail="due_type 'fixed' is not supported in v1",
        )

    today, day_start = logical_now(db)
    if "recurrence" in changes and changes["recurrence"] != todo.recurrence:
        todo.recurrence_anchor = today if new_recurrence != Recurrence.NONE else None

    for field, value in changes.items():
        setattr(todo, field, value)
    if todo.recurrence != Recurrence.NONE:
        todo.planned_for = None  # Routinen laufen von selbst, werden nie eingeplant
        todo.carried_since = None

    db.commit()
    db.refresh(todo)
    return to_read(todo, today, day_start)


@router.delete("/{todo_id}", status_code=status.HTTP_204_NO_CONTENT)
def delete_todo(
    todo_id: int, db: Session = Depends(get_db), profile: Profile = Depends(current_profile)
):
    """Löschen (die App fragt vorher nach)."""
    todo = get_todo_or_404(db, profile, todo_id)
    db.delete(todo)
    db.commit()


# ---------- Einplanen ----------

@router.post("/{todo_id}/plan", response_model=schemas.TodoRead)
def plan_todo(
    todo_id: int,
    data: schemas.PlanRequest,
    db: Session = Depends(get_db),
    profile: Profile = Depends(current_profile),
):
    """Fokus-Ansicht: für heute/morgen einplanen oder (`day = null`) wieder austragen.
    Ein Todo ist nur an einem Tag geplant, neues Einplanen überschreibt. Nur einmalige Todos."""
    todo = get_todo_or_404(db, profile, todo_id)
    if data.day is not None and todo.recurrence != Recurrence.NONE:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail="Recurring todos cannot be planned",
        )
    today, day_start = logical_now(db)
    todo.planned_for = plan_date(today, data.day)
    todo.carried_since = None  # manuell (neu) eingeplant oder aus Heute entfernt
    db.commit()
    db.refresh(todo)
    return to_read(todo, today, day_start)


# ---------- Abhaken ----------

@router.post("/{todo_id}/complete", response_model=schemas.TodoRead)
def complete_todo(
    todo_id: int, db: Session = Depends(get_db), profile: Profile = Depends(current_profile)
):
    """Abhaken: `completed_at = now` und eine Zeile in `completions` (Heatmap-Historie), in einer
    Transaktion. Ein erneutes Abhaken eines schon erledigten Todos zählt nicht doppelt."""
    todo = get_todo_or_404(db, profile, todo_id)
    today, day_start = logical_now(db)
    already_done = recurrence.is_done(todo, today, day_start)
    now = datetime.now(timezone.utc)
    todo.completed_at = now
    todo.carried_since = None
    if not already_done:
        db.add(Completion(profile_id=profile.id, todo_id=todo.id, completed_at=now, day=today))
    db.commit()
    db.refresh(todo)
    return to_read(todo, today, day_start)


@router.post("/{todo_id}/uncomplete", response_model=schemas.TodoRead)
def uncomplete_todo(
    todo_id: int, db: Session = Depends(get_db), profile: Profile = Depends(current_profile)
):
    """Haken entfernen: `completed_at = null` und die jüngste Erledigung dieses Todos im aktuellen
    logischen Tag aus `completions` löschen (falls vorhanden), in einer Transaktion."""
    todo = get_todo_or_404(db, profile, todo_id)
    todo.completed_at = None
    today, day_start = logical_now(db)
    latest = db.scalar(
        select(Completion)
        .where(Completion.todo_id == todo.id, Completion.profile_id == profile.id, Completion.day == today)
        .order_by(Completion.completed_at.desc(), Completion.id.desc())
        .limit(1)
    )
    if latest is not None:
        db.delete(latest)
    db.commit()
    db.refresh(todo)
    return to_read(todo, today, day_start)