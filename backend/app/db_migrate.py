"""Start-Schritt im Container (vor uvicorn): bringt die Datenbank auf den Stand `head`.

- Tabellen vorhanden, aber keine `alembic_version` → bestehende Datenbank von vor Alembic
  (z. B. Prod): auf die Baseline 0001 stempeln, damit nichts neu angelegt wird.
- Danach immer `upgrade head` (auf einer leeren Datenbank legt das alles an).

Manuell:  docker compose exec backend python -m app.db_migrate
"""

import logging
from pathlib import Path

from alembic import command
from alembic.config import Config
from sqlalchemy import create_engine, inspect

from app.config import env
from app.logging_setup import setup_logging

BASELINE = "0001"
APP_TABLES = {"folders", "todos", "settings"}

log = logging.getLogger("koe.migrate")


def run() -> None:
    config = Config(str(Path(__file__).resolve().parent.parent / "alembic.ini"))

    engine = create_engine(env.database_url)
    try:
        tables = set(inspect(engine).get_table_names())
    finally:
        engine.dispose()

    if "alembic_version" not in tables and tables & APP_TABLES:
        log.info("Bestehende Datenbank ohne alembic_version: stamp %s", BASELINE)
        command.stamp(config, BASELINE)

    log.info("alembic upgrade head")
    command.upgrade(config, "head")
    log.info("Datenbank ist aktuell")


if __name__ == "__main__":
    setup_logging()
    run()
