FROM python:3.12-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY alembic.ini .
COPY alembic ./alembic
COPY app ./app
COPY web ./web
ARG KOE_VERSION=dev
ENV KOE_VERSION=${KOE_VERSION}
EXPOSE 8000
# Erst das Schema auf head bringen (stamp bei bestehender DB, dann upgrade), dann uvicorn.
# Schlägt die Migration fehl, startet der Container nicht (restart-Schleife, sichtbar in Dozzle).
CMD ["sh", "-c", "python -m app.db_migrate && exec uvicorn app.main:koe --host 0.0.0.0 --port 8000"]
