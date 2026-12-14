#!/usr/bin/env bash
# Baut und startet das Backend mit der aktuellen Version aus VERSION (Repo-Root).
#
# VERSION liegt im Repo-Root, der Docker-Build-Kontext ist aber backend/ (siehe
# backend/docker-compose.yml) - Compose selbst kann keine Datei außerhalb des Kontexts lesen.
# Dieses Skript liest VERSION deshalb hier und reicht sie als Umgebungsvariable weiter, die
# docker-compose.yml als Build-Arg (KOE_VERSION, landet im Image/Container) und als Image-Tag
# (KOE_IMAGE_TAG, "v<VERSION>") verwendet.
#
# Nutzung (auf dem Pi, nach git pull):
#   ./scripts/deploy.sh

set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
version="$(tr -d '[:space:]' < "$repo_root/VERSION")"

export KOE_VERSION="$version"
export KOE_IMAGE_TAG="v$version"

echo "Deploying Koe Backend v$version ..."
cd "$repo_root/backend"
docker compose up -d --build
