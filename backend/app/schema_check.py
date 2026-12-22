"""Vergleicht die Datenbank mit den Modellen (`Base.metadata`) und listet Abweichungen.

Prüft Tabellen, Spalten, Unique-Constraints, Fremdschlüssel und Indizes per
`alembic.autogenerate.compare_metadata`. Check-Constraints erkennt Alembic nicht von selbst,
deshalb werden sie hier zusätzlich über `pg_constraint` abgeglichen (nur der Name).

Exit-Code 0 = Schema stimmt, 1 = Abweichungen. Aufruf (Container):
    docker compose exec backend python -m app.schema_check
"""

import sys

from alembic.autogenerate import compare_metadata
from alembic.migration import MigrationContext
from sqlalchemy import CheckConstraint, create_engine

from app import models  # noqa: F401  (registriert alle Tabellen an Base.metadata)
from app.config import env
from app.database import Base


def _flatten(diffs):
    for diff in diffs:
        if isinstance(diff, list):
            yield from _flatten(diff)
        else:
            yield diff


def _describe(diff) -> str:
    kind = diff[0]
    obj = diff[-1] if kind.startswith(("add_", "remove_")) else diff[3:]
    name = getattr(obj, "name", None) or getattr(obj, "key", None)
    table = getattr(getattr(obj, "table", None), "name", None)
    if kind in ("add_table", "remove_table"):
        return f"{kind}: {name}"
    if kind in ("add_column", "remove_column"):
        return f"{kind}: {diff[2]}.{name}"
    return f"{kind}: {table + '.' if table else ''}{name or obj}"


def find_differences() -> list[str]:
    engine = create_engine(env.database_url)
    try:
        with engine.connect() as connection:
            context = MigrationContext.configure(connection)
            problems = [_describe(d) for d in _flatten(compare_metadata(context, Base.metadata))]

            existing = {
                (row[0], row[1])
                for row in connection.exec_driver_sql(
                    "SELECT c.conname, t.relname FROM pg_constraint c "
                    "JOIN pg_class t ON t.oid = c.conrelid WHERE c.contype = 'c'"
                )
            }
            for table in Base.metadata.tables.values():
                for constraint in table.constraints:
                    if isinstance(constraint, CheckConstraint) and constraint.name:
                        if (constraint.name, table.name) not in existing:
                            problems.append(f"missing_check_constraint: {table.name}.{constraint.name}")
    finally:
        engine.dispose()
    return problems


def main() -> int:
    problems = find_differences()
    if not problems:
        print("Schema stimmt mit den Modellen überein.")
        return 0
    print(f"{len(problems)} Abweichung(en) zwischen Datenbank und Modellen:")
    for line in problems:
        print(f"  - {line}")
    return 1


if __name__ == "__main__":
    sys.exit(main())
