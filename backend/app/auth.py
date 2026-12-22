import hashlib

from fastapi import Depends, HTTPException, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.database import get_db
from app.models import Profile

bearer = HTTPBearer()


def hash_token(token: str) -> str:
    """SHA-256 (hex) des Tokens. Nur dieser Hash steht in der Datenbank."""
    return hashlib.sha256(token.encode()).hexdigest()


def current_profile(
    creds: HTTPAuthorizationCredentials = Depends(bearer),
    db: Session = Depends(get_db),
) -> Profile:
    """Prüft `Authorization: Bearer <Token>` und liefert das Profil dazu (sonst 401).
    Jeder Endpunkt filtert und schreibt mit `profile.id`."""
    profile = db.scalar(select(Profile).where(Profile.token_hash == hash_token(creds.credentials)))
    if profile is None:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid token")
    return profile
