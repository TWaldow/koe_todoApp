#!/usr/bin/env bash
# Kopiert die Prod-Datenbank in die Dev-Datenbank (zum Testen von Migrationen vor einem Release).
#
# Prod wird nur GELESEN (pg_dump). Die Dev-Datenbank wird komplett geleert und überschrieben.
# Danach wird das Dev-Backend über scripts/deploy.sh neu gebaut und gestartet (damit die Version
# stimmt, nicht "vdev"); dabei läuft app.db_migrate (stamp/upgrade head), so wird genau der
# Migrationsweg getestet, der später auf Prod läuft.
#
# Nutzung (auf dem Pi):
#   ./scripts/copy_prod_to_dev.sh
# Standard: Dev = der Checkout, in dem dieses Skript liegt; Prod = der Nachbarordner "koe-prod".
# Anpassbar:
#   KOE_PROD_DIR=/pfad/zu/koe-prod KOE_DEV_DIR=/pfad/zu/koe-dev ./scripts/copy_prod_to_dev.sh

set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
dev_root="${KOE_DEV_DIR:-$repo_root}"
prod_root="${KOE_PROD_DIR:-$repo_root/../koe-prod}"
prod_dir="$prod_root/backend"
dev_dir="$dev_root/backend"

for d in "$prod_dir" "$dev_dir"; do
    [ -f "$d/.env" ] || { echo "Fehler: $d/.env fehlt." >&2; exit 1; }
    [ -f "$d/docker-compose.yml" ] || { echo "Fehler: $d/docker-compose.yml fehlt." >&2; exit 1; }
done

# Wert aus einer .env lesen (letzter Treffer, ohne Anführungszeichen/Leerzeichen).
env_value() { # <dir> <key> <default>
    local v
    v="$(grep -E "^$2=" "$1/.env" | tail -n 1 | cut -d= -f2- | tr -d '[:space:]"'"'" || true)"
    echo "${v:-$3}"
}

prod_env="$(env_value "$prod_dir" KOE_ENV prod)"
dev_env="$(env_value "$dev_dir" KOE_ENV prod)"
prod_vol="$(env_value "$prod_dir" PGDATA_VOLUME backend_pgdata)"
dev_vol="$(env_value "$dev_dir" PGDATA_VOLUME backend_pgdata)"

# Sicherungen gegen Verwechslung: niemals in die Prod-Datenbank schreiben.
if [ "$prod_env" != "prod" ]; then
    echo "Abbruch: $prod_dir hat KOE_ENV=$prod_env (erwartet: prod)." >&2; exit 1
fi
if [ "$dev_env" != "dev" ]; then
    echo "Abbruch: $dev_dir hat KOE_ENV=$dev_env (erwartet: dev)." >&2; exit 1
fi
if [ "$prod_vol" = "$dev_vol" ]; then
    echo "Abbruch: prod und dev nutzen dasselbe Volume ($prod_vol)." >&2; exit 1
fi

echo "Quelle (nur lesen): $prod_dir  (Volume $prod_vol)"
echo "Ziel (wird GELEERT und überschrieben): $dev_dir  (Volume $dev_vol)"
read -r -p "Dev-Datenbank wirklich überschreiben? Zum Bestätigen 'dev' eingeben: " answer
[ "$answer" = "dev" ] || { echo "Abgebrochen."; exit 1; }

dump_file="$(mktemp /tmp/koe-prod-dump.XXXXXX.sql)"
trap 'rm -f "$dump_file"' EXIT

echo "1/4 Dump aus Prod ..."
(
    cd "$prod_dir"
    pg_user="$(env_value . POSTGRES_USER koe)"; pg_db="$(env_value . POSTGRES_DB koe)"
    docker compose exec -T db pg_dump -U "$pg_user" -d "$pg_db" --no-owner --no-acl > "$dump_file"
)
[ -s "$dump_file" ] || { echo "Fehler: Dump ist leer, Dev bleibt unverändert." >&2; exit 1; }

echo "2/4 Dev-Backend stoppen, Dev-DB leeren ..."
(
    cd "$dev_dir"
    pg_user="$(env_value . POSTGRES_USER koe)"; pg_db="$(env_value . POSTGRES_DB koe)"
    docker compose up -d --wait db
    docker compose stop backend
    docker compose exec -T db psql -v ON_ERROR_STOP=1 -U "$pg_user" -d "$pg_db" \
        -c "DROP SCHEMA public CASCADE; CREATE SCHEMA public;"

    echo "3/4 Dump in Dev einspielen ..."
    docker compose exec -T db psql -v ON_ERROR_STOP=1 -q -U "$pg_user" -d "$pg_db" < "$dump_file"

)

echo "4/4 Dev-Backend über deploy.sh neu bauen und starten (db_migrate läuft dabei) ..."
bash "$dev_root/scripts/deploy.sh"

echo "Fertig. Migration prüfen: docker compose logs backend  (im Dev-Checkout) bzw. Dozzle."
