from fastapi import APIRouter, Depends

from app import schemas
from app.auth import current_profile
from app.models import Profile

# Kein Endpunkt zum Anlegen von Profilen: das geht nur über die Admin-CLI (app/admin.py).
router = APIRouter(prefix="/profiles", tags=["profiles"])


@router.get("/me", response_model=schemas.ProfileRead)
def read_me(profile: Profile = Depends(current_profile)):
    """Das Profil zum Token (Prüfung beim Einstieg in der App)."""
    return profile
