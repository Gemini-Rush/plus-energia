"""Configuración por variables de entorno (archivo .env).

Cambiar de modelo, de decisor o de backend es cambiar una línea del .env: el código no se toca.
"""
from __future__ import annotations

import os
from datetime import datetime, timezone
from zoneinfo import ZoneInfo

from dotenv import load_dotenv

load_dotenv()


def _flag(nombre: str) -> bool:
    return os.getenv(nombre, "0").strip().lower() in ("1", "true", "yes", "si", "sí")


# OFFLINE=1: sin backend y sin IA. Usa PluzApiFake, LLM apagado y decisor por reglas.
OFFLINE = _flag("OFFLINE")

# Backend Spring (pluz-visits-web-services) y cuenta de servicio del asistente.
PLUZ_API_URL = os.getenv("PLUZ_API_URL", "http://localhost:8080/api/v1").strip().rstrip("/")
PLUZ_ASSISTANT_USER = os.getenv("PLUZ_ASSISTANT_USER", "asistente").strip()
PLUZ_ASSISTANT_PASSWORD = os.getenv("PLUZ_ASSISTANT_PASSWORD", "").strip()

# Sesiones de conversación (solo la conversación; la cita vive en el backend).
SESIONES_DB = os.getenv("SESIONES_DB", "data/sesiones.db").strip()

# Proveedor del LLM que redacta y revisa fotos.
#   offline       -> sin IA: plantillas y reglas (sirve para probar sin clave)
#   groq          -> gratis (console.groq.com), muy rápido, sin visión en el modelo por defecto
#   google_genai  -> gratis (aistudio.google.com), con visión para las fotos
#   ollama        -> gratis y local (los datos no salen de tu máquina)
#   anthropic     -> Claude Haiku 5.5 (de pago, para la demo final)
LLM_PROVIDER = "offline" if OFFLINE else os.getenv("LLM_PROVIDER", "offline").strip()
LLM_MODEL = os.getenv("LLM_MODEL", "").strip()

# Modelo con visión para el Revisor de fotos (opcional). Si se deja vacío, usa el LLM principal.
VISION_PROVIDER = os.getenv("VISION_PROVIDER", "").strip()
VISION_MODEL = os.getenv("VISION_MODEL", "").strip()
# Modelo del mismo proveedor que se prueba una vez si el principal sigue fallando tras los reintentos.
VISION_MODEL_RESPALDO = os.getenv("VISION_MODEL_RESPALDO", "").strip()
# Segunda clave de Gemini (de OTRA cuenta o proyecto de Google: las del mismo proyecto comparten la cuota).
# Solo aplica con el proveedor google_genai. Nunca se imprime: en logs y /health es «clave 2».
GOOGLE_API_KEY_RESPALDO = os.getenv("GOOGLE_API_KEY_RESPALDO", "").strip()
# Segundos máximos por intento y para toda la revisión de una foto.
VISION_TIMEOUT_INTENTO = float(os.getenv("VISION_TIMEOUT_INTENTO", "6"))
VISION_LIMITE_TOTAL = float(os.getenv("VISION_LIMITE_TOTAL", "24"))

DEFAULT_MODELS = {
    "groq": "openai/gpt-oss-120b",
    "google_genai": "gemini-3-flash",      # copia el ID exacto desde Google AI Studio
    "ollama": "qwen3:8b",
    "anthropic": "claude-haiku-5-5",
}

# Quién toma las decisiones cortas (intención, horario preferido, alcance, verificación).
#   auto   -> Jev si hay clave; si no, el LLM; si no hay LLM, reglas
#   jev    -> API de decisiones de Jev
#   llm    -> el LLM imita a Jev (elige entre opciones y da una probabilidad)
#   reglas -> palabras clave, sin IA
DECIDER = "reglas" if OFFLINE else os.getenv("DECIDER", "auto").strip()

JEV_API_KEY = os.getenv("JEV_API_KEY", "").strip()
JEV_URL = os.getenv("JEV_URL", "https://api.aimlapi.com/v1/decisions").strip()
JEV_MODEL = os.getenv("JEV_MODEL", "typesafe/jev").strip()

# Zona horaria del negocio. Railway (y casi todo servidor) corre en UTC: sin esto los horarios, el corte de las
# 17:00 y la demo «visita hoy» saldrían corridos cinco horas. tzdata trae la base de zonas en el contenedor.
APP_TZ = os.getenv("APP_TZ", "America/Lima").strip() or "America/Lima"
ZONA = ZoneInfo(APP_TZ)


def _utc_ahora() -> datetime:
    return datetime.now(timezone.utc)


def ahora() -> datetime:
    """Hora local de APP_TZ, sin tzinfo (naive), para no cambiar las comparaciones existentes."""
    return _utc_ahora().astimezone(ZONA).replace(tzinfo=None)


# Clave de las rutas de demo (reset, rondas, demo/*). Vacía = sin protección, como en local.
def demo_key() -> str:
    return os.getenv("DEMO_KEY", "").strip()


# Orígenes permitidos por CORS (simulador). "*" permite todos: sirve para abrir el simulador desde un
# celular en la misma red (con uvicorn --host 0.0.0.0).
CORS_POR_DEFECTO = "http://localhost:5173,http://localhost:4200"


def origenes_cors(valor: str | None = None) -> list[str]:
    valor = os.getenv("CORS_ORIGINS", CORS_POR_DEFECTO) if valor is None else valor
    origenes = [o.strip().rstrip("/") for o in valor.split(",") if o.strip()]
    if "*" in origenes:
        return ["*"]
    return origenes or [o for o in CORS_POR_DEFECTO.split(",")]


CORS_ORIGINS = origenes_cors()

# Si la seguridad de una decisión es menor, no se actúa: se pregunta con botones.
UMBRAL = float(os.getenv("UMBRAL", "0.85"))


def modelo_llm(provider: str = "", model: str = "") -> str:
    provider = provider or LLM_PROVIDER
    return model or (LLM_MODEL if provider == LLM_PROVIDER else "") or DEFAULT_MODELS.get(provider, "")


def decisor_activo(hay_llm: bool) -> str:
    if DECIDER != "auto":
        return DECIDER
    if JEV_API_KEY and not OFFLINE:
        return "jev"
    if hay_llm:
        return "llm"
    return "reglas"
