import logging
import time
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from sqlalchemy import select

from app import models
from app.color_palette import DEFAULT_COLOR_FAMILY, DEFAULT_COLOR_SHADE
from app.config import env
from app.database import SessionLocal
from app.logging_setup import setup_logging
from app.routers import calender, folders, settings, todos, voice
from app.version import VERSION

setup_logging()
access_log = logging.getLogger("koe.access")
logging.getLogger("koe").info("Koe Backend v%s (%s)", VERSION, env.koe_env)


@asynccontextmanager
async def lifespan(app: FastAPI):
    """Seeding: Systemordner und settings-Zeile. Das Schema legt Alembic an (app/db_migrate.py,
    läuft vor uvicorn), nicht mehr das Backend."""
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
    return {"status": "ok", "version": VERSION, "env": env.koe_env}


for r in (folders, todos, settings, voice, calender):
    koe.include_router(r.router)