from datetime import date, datetime, time, timedelta
from zoneinfo import ZoneInfo

from sqlalchemy import func, update
from sqlalchemy.orm import Session

from app import schemas
from app.enums import Recurrence
from app.models import Profile, ServerSettings, Todo
from app.recurrence import is_done as _is_done


def logical_now(db: Session) -> tuple[date, datetime]:
    """Heutiger logischer Tag und dessen Beginn (reset_hour, Ortszeit)."""
    settings = db.get(ServerSettings, 1)
    tz = ZoneInfo(settings.timezone)
    now = datetime.now(tz)
    today = (now - timedelta(hours=settings.reset_hour)).date()
    day_start = datetime.combine(today, time(settings.reset_hour), tzinfo=tz)
    return today, day_start


def carry_over(db: Session, profile: Profile) -> None:
    """Automatisch übernehmen (Profil-Schalter `auto_carry_over`): offene einmalige Todos mit
    `planned_for` < heutiger logischer Tag werden für heute geplant. `carried_since` bekommt beim
    ersten Mal den ursprünglichen Plantag und bleibt danach erhalten. Läuft beim Abruf (kein Cron),
    ist idempotent und committet nur, wenn etwas zu übernehmen war. Ist der Schalter aus: nichts."""
    if not profile.auto_carry_over:
        return
    today, _ = logical_now(db)
    result = db.execute(
        update(Todo)
        .where(
            Todo.profile_id == profile.id,
            Todo.recurrence == Recurrence.NONE,
            Todo.completed_at.is_(None),
            Todo.planned_for < today,
        )
        .values(carried_since=func.coalesce(Todo.carried_since, Todo.planned_for), planned_for=today)
    )
    if result.rowcount:
        db.commit()


def plan_date(today: date, day: str | None) -> date | None:
    """`"today"`/`"tomorrow"` -> logischer Tag (None = nicht geplant)."""
    if day == "today":
        return today
    if day == "tomorrow":
        return today + timedelta(days=1)
    return None


def to_read(todo: Todo, today: date, day_start: datetime) -> schemas.TodoRead:
    data = {name: getattr(todo, name) for name in schemas.TodoRead.model_fields if hasattr(todo, name)}
    # Ein Plan in der Vergangenheit gilt als nicht geplant (beim Lesen berechnet, kein Reset-Job).
    planned = todo.planned_for if todo.recurrence == Recurrence.NONE else None
    data["carried_over"] = planned is not None and planned < today and todo.completed_at is None
    if planned is not None and planned < today:
        planned = None
    data["planned_for"] = planned
    carried = planned is not None and todo.completed_at is None and todo.carried_since is not None
    data["carried_since"] = todo.carried_since if carried else None
    data["carried_days"] = (today - todo.carried_since).days if carried else None
    data["planned_day"] = (
        "today" if planned == today else "tomorrow" if planned == today + timedelta(days=1) else None
    )
    data["is_done"] = _is_done(todo, today, day_start)
    data["days_until_due"] = (todo.due_date - today).days if todo.due_date else None
    return schemas.TodoRead(**data)