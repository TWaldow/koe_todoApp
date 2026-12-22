"""Admin-CLI für Profile (es gibt bewusst keinen öffentlichen Endpunkt dafür).

    docker compose exec backend python -m app.admin create-profile <name>
    docker compose exec backend python -m app.admin list-profiles
    docker compose exec backend python -m app.admin rotate-token <name>

Der Token wird nur beim Anlegen bzw. Rotieren ausgegeben und ist danach nicht mehr abrufbar.
"""

import argparse
import secrets
import sys

from sqlalchemy import select
from sqlalchemy.exc import IntegrityError

from app.auth import hash_token
from app.database import SessionLocal
from app.models import Profile
from app.profiles import create_profile

NAME_MAX = 40


def _create(name: str) -> int:
    name = name.strip()
    if not 1 <= len(name) <= NAME_MAX:
        print(f"Name muss 1-{NAME_MAX} Zeichen lang sein.", file=sys.stderr)
        return 2
    with SessionLocal() as db:
        try:
            profile, token = create_profile(db, name)
        except IntegrityError:
            db.rollback()
            print(f"Profil '{name}' existiert bereits.", file=sys.stderr)
            return 1
        print(f"Profil '{profile.name}' (id {profile.id}) angelegt.")
        print(f"Token (wird nur jetzt angezeigt): {token}")
    return 0


def _list() -> int:
    with SessionLocal() as db:
        for p in db.scalars(select(Profile).order_by(Profile.id)):
            print(f"{p.id}\t{p.name}\t{p.created_at:%Y-%m-%d}")
    return 0


def _rotate(name: str) -> int:
    with SessionLocal() as db:
        profile = db.scalar(select(Profile).where(Profile.name == name))
        if profile is None:
            print(f"Profil '{name}' nicht gefunden.", file=sys.stderr)
            return 1
        token = secrets.token_urlsafe(32)
        profile.token_hash = hash_token(token)
        db.commit()
        print(f"Neuer Token für '{name}' (wird nur jetzt angezeigt): {token}")
        print("Der alte Token ist ab sofort ungültig.")
    return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(prog="app.admin", description="Koe-Profile verwalten")
    sub = parser.add_subparsers(dest="cmd", required=True)
    sub.add_parser("create-profile", help="Profil samt Ordner „Allgemein“ anlegen").add_argument("name")
    sub.add_parser("list-profiles", help="Alle Profile auflisten")
    sub.add_parser("rotate-token", help="Neuen Token für ein Profil erzeugen").add_argument("name")
    args = parser.parse_args(argv)

    if args.cmd == "create-profile":
        return _create(args.name)
    if args.cmd == "list-profiles":
        return _list()
    return _rotate(args.name)


if __name__ == "__main__":
    sys.exit(main())
