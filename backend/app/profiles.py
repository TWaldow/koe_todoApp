"""Profile anlegen: gemeinsam genutzt von der Admin-CLI (app/admin.py)."""

import secrets

from sqlalchemy.orm import Session

from app.auth import hash_token
from app.color_palette import DEFAULT_COLOR_FAMILY, DEFAULT_COLOR_SHADE
from app.models import Folder, Profile


def create_profile(db: Session, name: str) -> tuple[Profile, str]:
    """Legt Profil und dessen Systemordner „Allgemein“ an. Gibt (Profil, Klartext-Token)
    zurück; der Klartext wird nirgends gespeichert. Der Aufrufer committet nicht: das
    passiert hier (eine Transaktion)."""
    token = secrets.token_urlsafe(32)
    profile = Profile(name=name, token_hash=hash_token(token))
    db.add(profile)
    db.flush()
    db.add(
        Folder(
            profile_id=profile.id,
            name="Allgemein",
            color_family=DEFAULT_COLOR_FAMILY,
            color_shade=DEFAULT_COLOR_SHADE,
            is_system=True,
            position=0,
        )
    )
    db.commit()
    db.refresh(profile)
    return profile, token
