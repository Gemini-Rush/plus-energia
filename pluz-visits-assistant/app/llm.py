"""Conexión a modelos con LangChain. Un solo punto para cambiar de proveedor."""
from __future__ import annotations

from functools import lru_cache

from . import config


@lru_cache
def obtener_llm(provider: str = "", model: str = ""):
    provider = provider or config.LLM_PROVIDER
    if provider == "offline":
        return None
    from langchain.chat_models import init_chat_model   # requiere el paquete del proveedor
    return init_chat_model(f"{provider}:{config.modelo_llm(provider, model)}", temperature=0)


def obtener_vision():
    if config.VISION_PROVIDER:
        return obtener_llm(config.VISION_PROVIDER, config.VISION_MODEL)
    return obtener_llm()


def proveedor_vision() -> str:
    return config.VISION_PROVIDER or config.LLM_PROVIDER


def obtener_vision_respaldo():
    """Modelo de respaldo para fotos (VISION_MODEL_RESPALDO), del mismo proveedor. None si no hay."""
    if not config.VISION_MODEL_RESPALDO or proveedor_vision() == "offline":
        return None
    return obtener_llm(proveedor_vision(), config.VISION_MODEL_RESPALDO)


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
        "umbral": config.UMBRAL,
    }
