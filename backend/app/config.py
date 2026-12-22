from typing import Literal

from pydantic_settings import BaseSettings, SettingsConfigDict


class EnvSettings(BaseSettings): #liest die .env-Datei und 

    model_config = SettingsConfigDict(env_file=".env", extra="ignore")
    database_url: str
    test_database_url: str = ""
    # Nur noch für die Alembic-Revision 0002 (Startprofil), danach nicht mehr nötig.
    api_token: str = ""
    anthropic_api_key: str = ""
    # Umgebung dieses Backends (prod = main, dev = Branch dev), siehe docs/ARCHITECTURE.md.
    koe_env: Literal["prod", "dev"] = "prod"


env = EnvSettings()
