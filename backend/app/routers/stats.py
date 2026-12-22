from datetime import timedelta

from fastapi import APIRouter, Depends, Query
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from app import schemas
from app.auth import current_profile
from app.database import get_db
from app.models import Completion, Profile
from app.serializers import logical_now

router = APIRouter(prefix="/stats", tags=["stats"])


@router.get("/completions", response_model=list[schemas.CompletionDay])
def completion_counts(
    days: int = Query(default=91, ge=1, le=366),
    db: Session = Depends(get_db),
    profile: Profile = Depends(current_profile),
):
    """Erledigungen je logischem Tag der letzten `days` Tage (inkl. heute), eigenes Profil, nur Tage
    mit count > 0, aufsteigend nach Tag. Grundlage der Heatmap auf der Fokus-Seite."""
    today, _ = logical_now(db)
    since = today - timedelta(days=days - 1)
    rows = db.execute(
        select(Completion.day, func.count())
        .where(Completion.profile_id == profile.id, Completion.day >= since, Completion.day <= today)
        .group_by(Completion.day)
        .order_by(Completion.day)
    ).all()
    return [schemas.CompletionDay(day=d, count=c) for d, c in rows]
