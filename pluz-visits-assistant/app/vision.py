"""Llamadas al modelo de visión con reintentos, modelo de respaldo y tiempo máximo.

- Solo los errores temporales se reintentan: 503 (saturado), 429 (límite de uso), timeouts y errores de conexión.
  Un 400/401/403/404 (petición mala, clave o modelo incorrectos) falla en el acto: reintentar no lo arregla.
- Hasta 3 intentos con el modelo principal, con esperas de 1 s y 2 s. Si sigue fallando y hay modelo de
  respaldo (VISION_MODEL_RESPALDO), un intento con él.
- Todo dentro de 20 s: el cliente no espera de más. Si se acaba el tiempo, se corta y la foto queda para
  revisión manual.
- Cada fallo va a logging.warning (tipo de error y modelo) para que se vea en los logs de Railway.
"""
from __future__ import annotations

import logging
import re
import time
from concurrent.futures import ThreadPoolExecutor
from concurrent.futures import TimeoutError as TiempoAgotadoFuturo
from typing import Any, Callable

log = logging.getLogger("pluz.vision")

INTENTOS = 3
ESPERAS = (1.0, 2.0)               # entre el intento 1 y 2, y entre el 2 y 3
LIMITE_TOTAL = 20.0                # segundos para toda la revisión

# Se pueden reemplazar en los tests para no esperar de verdad.
dormir: Callable[[float], None] = time.sleep
reloj: Callable[[], float] = time.monotonic

_TEMPORALES = {429, 500, 502, 503, 504}
_TEXTO_TEMPORAL = re.compile(r"\b(429|500|502|503|504)\b|unavailable|overloaded|resource[_ ]exhausted|"
                             r"rate.?limit|timed? ?out|timeout|temporar|try again", re.IGNORECASE)


class VisionAgotada(Exception):
    """El modelo de visión no respondió (ni el principal ni el de respaldo)."""


class TiempoAgotado(Exception):
    """Se acabó el tiempo total de la revisión."""


def codigo_http(ex: BaseException) -> int | None:
    """El código HTTP del error, venga del SDK que venga (httpx, google-genai, groq, anthropic...)."""
    for attr in ("status_code", "code", "status"):
        v = getattr(ex, attr, None)
        if isinstance(v, int) and 100 <= v <= 599:
            return v
    resp = getattr(ex, "response", None)
    v = getattr(resp, "status_code", None)
    if isinstance(v, int):
        return v
    causa = ex.__cause__ or ex.__context__
    if causa is not None and causa is not ex:
        return codigo_http(causa)
    return None


def es_temporal(ex: BaseException) -> bool:
    if isinstance(ex, (TiempoAgotado, TimeoutError, ConnectionError)):
        return True
    nombre = type(ex).__name__
    if any(p in nombre for p in ("Timeout", "ConnectError", "ConnectionError", "ServiceUnavailable",
                                 "RateLimit", "Overloaded", "InternalServer")):
        return True
    codigo = codigo_http(ex)
    if codigo is not None:
        return codigo in _TEMPORALES
    return bool(_TEXTO_TEMPORAL.search(str(ex)))


def nombre_modelo(modelo: Any) -> str:
    for attr in ("model", "model_name", "nombre"):
        v = getattr(modelo, attr, None)
        if isinstance(v, str) and v:
            return v
    return type(modelo).__name__


def _describir(ex: BaseException) -> str:
    codigo = codigo_http(ex)
    return f"{type(ex).__name__}" + (f" (HTTP {codigo})" if codigo else "")


def _con_tiempo(fn: Callable[[], Any], segundos: float) -> Any:
    """Corre fn con un tiempo máximo. Si no termina, se abandona (el hilo sigue, pero no se espera)."""
    if segundos <= 0:
        raise TiempoAgotado()
    hilo = ThreadPoolExecutor(max_workers=1, thread_name_prefix="vision")
    futuro = hilo.submit(fn)
    try:
        return futuro.result(timeout=segundos)
    except TiempoAgotadoFuturo:
        # Desde Python 3.11 es el mismo TimeoutError que puede lanzar el SDK: si la tarea terminó, el timeout
        # es del modelo (temporal, se reintenta); si no, es nuestro límite total.
        if futuro.done():
            raise
        raise TiempoAgotado() from None
    finally:
        hilo.shutdown(wait=False, cancel_futures=True)


def invocar(principal: Any, mensaje: Any, esquema: type, respaldo: Any = None,
            intentos: int = INTENTOS, esperas: tuple[float, ...] = ESPERAS,
            limite: float = LIMITE_TOTAL, traza: Callable[[str], None] | None = None) -> tuple[Any, str]:
    """Pide al modelo de visión la respuesta con `esquema`. Devuelve (respuesta, nombre del modelo que respondió).

    Lanza VisionAgotada si nada funcionó (con el último error como causa)."""
    fin = reloj() + limite
    ultimo: BaseException | None = None

    def intento(modelo: Any, n: int, total: int) -> Any:
        nombre = nombre_modelo(modelo)
        try:
            return _con_tiempo(lambda: modelo.with_structured_output(esquema).invoke(mensaje), fin - reloj())
        except Exception as ex:
            log.warning("Revisor de fotos: %s con el modelo %s (intento %d de %d)", _describir(ex), nombre, n, total)
            if traza:
                traza(f"{_describir(ex)} con {nombre} (intento {n} de {total})")
            raise

    for n in range(1, intentos + 1):
        try:
            return intento(principal, n, intentos), nombre_modelo(principal)
        except Exception as ex:
            ultimo = ex
            if not es_temporal(ex) or isinstance(ex, TiempoAgotado):
                break
            if n < intentos:
                espera = esperas[min(n - 1, len(esperas) - 1)]
                if reloj() + espera >= fin:
                    break
                dormir(espera)

    # El respaldo ayuda si el principal está saturado o no existe (404). Con 401/403 la clave es la misma: no.
    if (respaldo is not None and ultimo is not None and not isinstance(ultimo, TiempoAgotado)
            and codigo_http(ultimo) not in (401, 403) and reloj() < fin):
        try:
            return intento(respaldo, 1, 1), nombre_modelo(respaldo)
        except Exception as ex:
            ultimo = ex
    raise VisionAgotada(_describir(ultimo) if ultimo else "sin respuesta") from ultimo
