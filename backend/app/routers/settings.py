from fastapi import APIRouter, Depends
from sqlalchemy.orm import Session

from app import schemas
from app.auth import current_profile
from app.database import get_db
from app.models import ServerSettings

# Die settings-Zeile ist global (Zeitzone, Reset-Stunde, Dringend-Schwelle); der Zugriff
# erfordert aber ein gültiges Profil.
router = APIRouter(
    prefix="/settings", tags=["settings"], dependencies=[Depends(current_profile)]
)


@router.get("", response_model=schemas.SettingsRead)
def read_settings(db: Session = Depends(get_db)):
    """Server-Settings lesen (Zeitzone, Reset-Stunde, Dringend-Schwelle)."""
    return db.get(ServerSettings, 1)


@router.patch("", response_model=schemas.SettingsRead)
def update_settings(data: schemas.SettingsUpdate, db: Session = Depends(get_db)):
    """Server-Settings ändern."""
    settings = db.get(ServerSettings, 1)
    for field, value in data.model_dump(exclude_unset=True).items():
        setattr(settings, field, value)
    db.commit()
    db.refresh(settings)
    return settings