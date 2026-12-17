from pydantic_settings import BaseSettings, SettingsConfigDict

class Settings(BaseSettings):
    database_url: str = "postgresql+psycopg://sitediary:sitediary@db:5432/sitediary"
    jwt_secret: str = "CHANGE_ME_TO_A_LONG_RANDOM_SECRET_BEFORE_DEPLOYMENT"
    jwt_expire_minutes: int = 60 * 24 * 7
    attachment_dir: str = "/data/attachments"
    max_upload_mb: int = 30
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

settings = Settings()
