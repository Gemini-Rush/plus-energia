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


def describir() -> dict:
    return {
        "llm": config.LLM_PROVIDER if config.LLM_PROVIDER == "offline"
        else f"{config.LLM_PROVIDER}:{config.modelo_llm()}",
        "vision": (f"{config.VISION_PROVIDER}:{config.modelo_llm(config.VISION_PROVIDER, config.VISION_MODEL)}"
                   if config.VISION_PROVIDER else "la misma del LLM"),
        "umbral": config.UMBRAL,
    }
