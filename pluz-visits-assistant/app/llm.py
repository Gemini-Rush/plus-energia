"""Conexión a modelos con LangChain. Un solo punto para cambiar de proveedor."""
from __future__ import annotations

import logging
from functools import lru_cache

from . import config
from .vision import Candidato

log = logging.getLogger("pluz.vision")


@lru_cache
def obtener_llm(provider: str = "", model: str = ""):
    provider = provider or config.LLM_PROVIDER
    if provider == "offline":
        return None
    from langchain.chat_models import init_chat_model   # requiere el paquete del proveedor
    return init_chat_model(f"{provider}:{config.modelo_llm(provider, model)}", temperature=0)


def proveedor_vision() -> str:
    return config.VISION_PROVIDER or config.LLM_PROVIDER


def modelo_vision() -> str:
    """Id del modelo de visión principal (VISION_MODEL, o el del LLM si no hay proveedor de visión propio)."""
    if config.VISION_PROVIDER:
        return config.modelo_llm(config.VISION_PROVIDER, config.VISION_MODEL)
    return config.modelo_llm()


def claves_vision() -> int:
    """1 o 2: la segunda clave solo existe con google_genai y GOOGLE_API_KEY_RESPALDO."""
    return 2 if proveedor_vision() == "google_genai" and config.GOOGLE_API_KEY_RESPALDO else 1


def _modelo_google(modelo: str, clave: str):
    """Gemini con una clave explícita (la clave 2). La clave no se registra en ningún lado."""
    from langchain_google_genai import ChatGoogleGenerativeAI
    return ChatGoogleGenerativeAI(model=modelo, google_api_key=clave, temperature=0)


def candidatos_vision() -> list[Candidato]:
    """Cadena del revisor de fotos: principal y respaldo con la clave 1, luego los mismos con la clave 2."""
    proveedor = proveedor_vision()
    if proveedor == "offline":
        return []
    modelos = [modelo_vision()]
    if config.VISION_MODEL_RESPALDO and config.VISION_MODEL_RESPALDO not in modelos:
        modelos.append(config.VISION_MODEL_RESPALDO)
    candidatos = []
    for clave in range(1, claves_vision() + 1):
        for nombre in modelos:
            try:
                modelo = (obtener_llm(proveedor, nombre) if clave == 1
                          else _modelo_google(nombre, config.GOOGLE_API_KEY_RESPALDO))
            except Exception as ex:                       # sin paquete o configuración inválida: se salta
                log.warning("Revisor de fotos: no se pudo crear %s con clave %d (%s)", nombre, clave,
                            type(ex).__name__)
                continue
            candidatos.append(Candidato(modelo, nombre, clave))
    return candidatos


def describir() -> dict:
    proveedor = proveedor_vision()
    if proveedor == "offline":
        vision = "offline"
    elif config.VISION_PROVIDER:
        vision = f"{proveedor}:{config.modelo_llm(proveedor, config.VISION_MODEL)}"
    else:
        vision = f"{proveedor}:{config.modelo_llm()}"
    respaldo = (f"{proveedor}:{config.VISION_MODEL_RESPALDO}"
                if config.VISION_MODEL_RESPALDO and proveedor != "offline" else None)
    return {
        "llm": config.LLM_PROVIDER if config.LLM_PROVIDER == "offline"
        else f"{config.LLM_PROVIDER}:{config.modelo_llm()}",
        "vision": vision,
        "vision_respaldo": respaldo,
        "vision_claves": claves_vision(),
        "umbral": config.UMBRAL,
    }
