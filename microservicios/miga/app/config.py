"""Configuración de Miga. Todo sale de variables de entorno (en Docker, del docker-compose y del .env)."""
import os
from dataclasses import dataclass, field


def _lista(valor: str) -> list[str]:
    """Convierte "a,b,c" en ["a", "b", "c"] sin espacios ni vacíos."""
    return [v.strip() for v in valor.split(",") if v.strip()]


@dataclass(frozen=True)
class Config:
    # --- PostgreSQL (conocimiento del RAG y embeddings de productos) ---
    pg_host: str = os.getenv("PG_HOST", "localhost")
    pg_puerto: int = int(os.getenv("PG_PUERTO", "15432"))
    pg_base: str = os.getenv("PG_BASE", "emprendulce")
    pg_usuario: str = os.getenv("PG_USUARIO", "emprendulce")
    pg_clave: str = os.getenv("PG_CLAVE", "")

    # --- Redis (marca de los dos pasos, memoria corta y límite diario) ---
    redis_host: str = os.getenv("REDIS_HOST", "localhost")
    redis_puerto: int = int(os.getenv("REDIS_PUERTO", "6379"))
    redis_clave: str = os.getenv("REDIS_CLAVE", "")

    # --- MongoDB (registro de conversaciones) ---
    mongo_uri: str = os.getenv("MONGO_URI", "mongodb://localhost:27017/emprendulce")

    # --- Firebase (para verificar el token) ---
    firebase_proyecto: str = os.getenv("FIREBASE_PROJECT_ID", "")
    jwk_uri: str = os.getenv("JWK_URI", "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com")

    # --- Modelo de lenguaje: Groq (gratis). Sin llave, Miga trabaja en modo prueba ---
    groq_llave: str = os.getenv("GROQ_API_KEY", "")
    groq_url: str = os.getenv("GROQ_URL", "https://api.groq.com/openai/v1/chat/completions")
    # Si un modelo se queda sin cupo del día, se usa el siguiente
    groq_modelos: list[str] = field(default_factory=lambda: _lista(
        os.getenv("GROQ_MODELOS", "openai/gpt-oss-120b,qwen/qwen3.8-27b,openai/gpt-oss-20b")))

    # --- Embeddings: Gemini (gratis). Sin llave, se usan embeddings locales ---
    gemini_llave: str = os.getenv("GEMINI_API_KEY", "")
    gemini_url: str = os.getenv("GEMINI_URL", "https://generativelanguage.googleapis.com/v1beta")
    gemini_modelo: str = os.getenv("GEMINI_MODELO_EMBEDDINGS", "gemini-embedding-001")

    # --- Otros microservicios (por la red de Docker) ---
    catalogo_url: str = os.getenv("CATALOGO_URL", "http://localhost:8082")
    pedidos_url: str = os.getenv("PEDIDOS_URL", "http://localhost:8083")

    # --- Límites ---
    limite_diario: int = int(os.getenv("MIGA_LIMITE_DIARIO", "40"))      # mensajes por persona al día
    largo_maximo: int = 500                                               # letras por mensaje
    carpeta_conocimiento: str = os.getenv("MIGA_CONOCIMIENTO", os.path.join(os.path.dirname(__file__), "..", "conocimiento"))

    @property
    def modo_ia(self) -> bool:
        """True si hay llave de Groq: Miga responde con el modelo. Si no, modo prueba."""
        return bool(self.groq_llave)


config = Config()
