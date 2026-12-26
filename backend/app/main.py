import logging
import time
from contextlib import asynccontextmanager

from pathlib import Path

from fastapi import FastAPI, Request
from fastapi.staticfiles import StaticFiles
from app import models
from app.config import env
from app.database import SessionLocal
from app.logging_setup import setup_logging
from app.routers import calender, folders, profiles, settings, stats, todos, voice
from app.version import VERSION

setup_logging()
access_log = logging.getLogger("koe.access")
logging.getLogger("koe").info("Koe Backend v%s (%s)", VERSION, env.koe_env)


@asynccontextmanager
async def lifespan(app: FastAPI):
    """Seeding: nur die globale settings-Zeile. Das Schema legt Alembic an (app/db_migrate.py,
    läuft vor uvicorn); den Ordner „Allgemein“ bekommt jedes Profil beim Anlegen
    (app/profiles.py)."""
    with SessionLocal() as database:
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


for r in (profiles, folders, todos, settings, voice, calender, stats):
    koe.include_router(r.router)

# Web-Ansicht (statische Dateien in backend/web/, im Image unter /app/web). Ohne Auth erreichbar;
# die Daten holt die Seite über die geschützte API.
WEB_DIR = Path(__file__).resolve().parent.parent / "web"
if WEB_DIR.is_dir():
    koe.mount("/web", StaticFiles(directory=WEB_DIR, html=True), name="web")
