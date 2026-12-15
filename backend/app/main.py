import logging
import time
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from sqlalchemy import select, text

from app import models
from app.color_palette import DEFAULT_COLOR_FAMILY, DEFAULT_COLOR_SHADE
from app.database import Base, SessionLocal, engine
from app.logging_setup import setup_logging
from app.routers import calender, folders, settings, todos, voice
from app.version import VERSION

setup_logging()
access_log = logging.getLogger("koe.access")
logging.getLogger("koe").info("Koe Backend v%s", VERSION)


@asynccontextmanager
async def lifespan(app: FastAPI):
    """Erstellt die Tabellen, falls sie noch nicht existieren."""
    Base.metadata.create_all(bind=engine)

    with engine.begin() as connection:
        # create_all legt neue Spalten auf einer bereits existierenden Tabelle nicht an.
        connection.execute(
            text("ALTER TABLE settings ADD COLUMN IF NOT EXISTS urgent_days INTEGER NOT NULL DEFAULT 2")
        )
        # UI-Themes Phase 3: color (Hex) -> color_family/color_shade (Palettenverweis). Neue
        # Spalten mit Default, damit bestehende Zeilen sofort gültig sind; die eigentliche
        # Migration der alten Hex-Werte macht migrate_folder_colors.py (siehe dort).
        connection.execute(
            text(
                f"ALTER TABLE folders ADD COLUMN IF NOT EXISTS color_family VARCHAR(16) "
                f"NOT NULL DEFAULT '{DEFAULT_COLOR_FAMILY}'"
            )
        )
        connection.execute(
            text(
                f"ALTER TABLE folders ADD COLUMN IF NOT EXISTS color_shade INTEGER "
                f"NOT NULL DEFAULT {DEFAULT_COLOR_SHADE}"
            )
        )
        # Fokus-Ansicht (v0.4.0): Plantag am Todo.
        connection.execute(text("ALTER TABLE todos ADD COLUMN IF NOT EXISTS planned_for DATE"))

    with SessionLocal() as database:
        folder = database.scalar(select(models.Folder).where(models.Folder.is_system))
        # Systemordner und settings anlegen
        if folder is None:
            database.add_all(
                [
                    models.Folder(
                        name="Allgemein",
                        color_family=DEFAULT_COLOR_FAMILY,
                        color_shade=DEFAULT_COLOR_SHADE,
                        is_system=True,
                        position=0,
                    ),
                ]
            )

        if database.get(models.ServerSettings, 1) is None:
            database.add(models.ServerSettings())

        database.commit()

    yield


koe = FastAPI(title="Koe", lifespan=lifespan)


@koe.middleware("http")
async def log_requests(request: Request, call_next):
    start = time.perf_counter()
    try:
        response = await call_next(request)
    except Exception as exc:
        ms = (time.perf_counter() - start) * 1000
        access_log.error(
            "%s %s -> 500 (%.0f ms) (%s)",
            request.method, request.url.path, ms, type(exc).__name__,
        )
        raise
    ms = (time.perf_counter() - start) * 1000
    access_log.info("%s %s %d %.0fms", request.method, request.url.path, response.status_code, ms)
    return response


@koe.get("/health")
def health():
    return {"status": "ok", "version": VERSION}


for r in (folders, todos, settings, voice, calender):
    koe.include_router(r.router)