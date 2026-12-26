from fastapi import APIRouter, Depends
from sqlalchemy.orm import Session

from app import schemas
from app.auth import current_profile
from app.database import get_db
from app.models import Profile

# Kein Endpunkt zum Anlegen von Profilen: das geht nur über die Admin-CLI (app/admin.py).
router = APIRouter(prefix="/profiles", tags=["profiles"])


@router.get("/me", response_model=schemas.ProfileRead)
def read_me(profile: Profile = Depends(current_profile)):
    """Das Profil zum Token (Prüfung beim Einstieg in der App)."""
    return profile


@router.patch("/me", response_model=schemas.ProfileRead)
def update_me(
    data: schemas.ProfileUpdate,
    db: Session = Depends(get_db),
    profile: Profile = Depends(current_profile),
):
    """Profil-Einstellungen ändern (bisher nur `auto_carry_over`)."""
    profile.auto_carry_over = data.auto_carry_over
    db.commit()
    db.refresh(profile)
    return profile
