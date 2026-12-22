"""Admin-CLI für Profile (es gibt bewusst keinen öffentlichen Endpunkt dafür).

    docker compose exec backend python -m app.admin create-profile <name>
    docker compose exec backend python -m app.admin list-profiles
    docker compose exec backend python -m app.admin rotate-token <name>
    docker compose exec backend python -m app.admin seed-demo [--name Demo] [--reset]

Der Token wird nur beim Anlegen bzw. Rotieren ausgegeben und ist danach nicht mehr abrufbar.

`seed-demo` füllt ein Demo-Profil mit Beispieldaten für Screenshots (siehe app/demo_seed.py).
"""

import argparse
import secrets
import sys

from sqlalchemy import select
from sqlalchemy.exc import IntegrityError

from app.auth import hash_token
from app.database import SessionLocal
from app.demo_seed import has_data, seed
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


def _seed_demo(name: str, reset: bool) -> int:
    name = name.strip()
    if not 1 <= len(name) <= NAME_MAX:
        print(f"Name muss 1-{NAME_MAX} Zeichen lang sein.", file=sys.stderr)
        return 2
    with SessionLocal() as db:
        profile = db.scalar(select(Profile).where(Profile.name == name))
        token = None
        if profile is None:
            token = secrets.token_urlsafe(32)
            profile = Profile(name=name, token_hash=hash_token(token))
            db.add(profile)
            db.flush()
        elif has_data(db, profile.id) and not reset:
            print(f"Profil '{name}' hat schon Daten. Mit --reset neu befüllen (löscht nur dessen Ordner, Todos und Erledigungen).", file=sys.stderr)
            return 1
        try:
            summary = seed(db, profile.id)
            db.commit()
        except Exception:
            db.rollback()
            raise
        print(f"Profil '{name}' (id {profile.id}) befüllt: {summary['folders']} Ordner, {summary['todos']} Todos, {summary['completions']} Erledigungen.")
        if token is not None:
            print(f"Token (wird nur jetzt angezeigt): {token}")
    return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(prog="app.admin", description="Koe-Profile verwalten")
    sub = parser.add_subparsers(dest="cmd", required=True)
    sub.add_parser("create-profile", help="Profil samt Ordner „Allgemein“ anlegen").add_argument("name")
    sub.add_parser("list-profiles", help="Alle Profile auflisten")
    sub.add_parser("rotate-token", help="Neuen Token für ein Profil erzeugen").add_argument("name")
    demo = sub.add_parser("seed-demo", help="Demo-Profil mit Beispieldaten füllen (für Screenshots)")
    demo.add_argument("--name", default="Demo")
    demo.add_argument("--reset", action="store_true", help="vorhandene Daten dieses Profils ersetzen")
    args = parser.parse_args(argv)

    if args.cmd == "create-profile":
        return _create(args.name)
    if args.cmd == "list-profiles":
        return _list()
    if args.cmd == "seed-demo":
        return _seed_demo(args.name, args.reset)
    return _rotate(args.name)


if __name__ == "__main__":
    sys.exit(main())
