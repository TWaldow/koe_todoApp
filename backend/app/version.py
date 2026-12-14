import os

"""Version kommt beim Image-Build als Umgebungsvariable rein (siehe scripts/deploy.sh,
Dockerfile) - einzige Quelle ist VERSION im Repo-Root. Lokal ohne Docker (kein KOE_VERSION
gesetzt) fällt das auf "dev" zurück."""

VERSION = os.getenv("KOE_VERSION", "dev")
