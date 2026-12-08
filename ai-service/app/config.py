import os
from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict

BASE_DIR = Path(__file__).resolve().parent.parent

# Load ai-service/.env into the process environment (real environment variables,
# e.g. on Render, still take precedence). Everything below reads os.getenv.
try:
    from dotenv import load_dotenv

    load_dotenv(BASE_DIR / ".env", override=False)
except ImportError:  # python-dotenv is listed in requirements.txt
    pass


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    # Empty means "don't store predictions or feedback" (handy for local runs and tests).
    mongodb_uri: str = ""
    internal_api_key: str = ""
    models_dir: str = str(BASE_DIR / "models")
    port: int = 8000
    cors_allowed_origins: str = "http://localhost:8080,http://localhost:3000"
    log_level: str = "INFO"


settings = Settings(
    mongodb_uri=os.getenv("MONGODB_URI", ""),
    internal_api_key=os.getenv("AI_INTERNAL_API_KEY", ""),
    models_dir=os.getenv("MODELS_DIR", str(BASE_DIR / "models")),
    port=int(os.getenv("PORT", "8000")),
    cors_allowed_origins=os.getenv("CORS_ALLOWED_ORIGINS", "http://localhost:8080,http://localhost:3000"),
    log_level=os.getenv("LOG_LEVEL", "INFO"),
)
