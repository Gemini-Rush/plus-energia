"""Revisor de fotos: cadena de modelos de visión con tiempo por intento, dos claves y reglas para saltar.

Candidatos, en orden (se saltan los que no estén configurados):
  a) VISION_MODEL con la clave 1          c) VISION_MODEL con la clave 2 (GOOGLE_API_KEY_RESPALDO)
  b) VISION_MODEL_RESPALDO con la clave 1 d) VISION_MODEL_RESPALDO con la clave 2

Tiempo: cada intento tiene como máximo VISION_TIMEOUT_INTENTO (6 s) y toda la revisión VISION_LIMITE_TOTAL (24 s).
Un intento que se pasa de su tiempo cuenta como error temporal: se pasa al siguiente candidato, no se repite.
Solo un 503 que llega rápido (< 2 s) se reintenta una vez en el mismo candidato, tras 1 s, si queda tiempo.

Reglas para saltar:
  - 429 / cuota agotada, o 401/403: esa clave no sirve → se saltan todos sus candidatos.
  - 404 (el modelo no existe): se salta ese modelo en las dos claves.
  - 400 (la foto es el problema): no se sigue; la foto queda para revisión manual.
  - Cualquier otro error (500, conexión, respuesta mal formada): siguiente candidato.

Cada fallo va a logging.warning (modelo, «clave 1/2», tipo de error y lo que tardó) y el éxito a logging.info.
Nunca se registran las claves: solo «clave 1» o «clave 2».
"""
from __future__ import annotations

import logging
import re
import time
from concurrent.futures import ThreadPoolExecutor
from concurrent.futures import TimeoutError as TiempoAgotadoFuturo
from dataclasses import dataclass
from typing import Any, Callable

log = logging.getLogger("pluz.vision")
log.setLevel(logging.INFO)          # el «respondió X» también debe verse en los logs de Railway

TIMEOUT_INTENTO = 6.0
LIMITE_TOTAL = 24.0
RAPIDO_503 = 2.0                    # un 503 que llega antes de esto se reintenta una vez
ESPERA_503 = 1.0

# Se reemplazan en los tests para no esperar de verdad.
dormir: Callable[[float], None] = time.sleep
reloj: Callable[[], float] = time.monotonic


@dataclass
class Candidato:
    modelo: Any                     # modelo de LangChain (o un falso en los tests)
    nombre: str                     # id del modelo, p. ej. gemini-3.1-flash-lite
    clave: int = 1                  # 1 = GOOGLE_API_KEY, 2 = GOOGLE_API_KEY_RESPALDO

    @property
    def etiqueta(self) -> str:
        return f"{self.nombre} (clave {self.clave})"


class VisionAgotada(Exception):
    """Ningún candidato respondió: la foto queda para revisión manual."""


class TiempoAgotado(Exception):
    """El intento pasó de su tiempo máximo (o se acabó el tiempo total)."""


# ------------------------------------------------------------------ clasificación de errores
def codigo_http(ex: BaseException) -> int | None:
    """El código HTTP del error, venga del SDK que venga (httpx, google-genai, LangChain...)."""
    for attr in ("status_code", "code", "status"):
        v = getattr(ex, attr, None)
        if isinstance(v, int) and 100 <= v <= 599:
            return v
    v = getattr(getattr(ex, "response", None), "status_code", None)
    if isinstance(v, int):
        return v
    causa = ex.__cause__ or ex.__context__
    if causa is not None and causa is not ex:
        return codigo_http(causa)
    return None


_POR_TEXTO = [
    ("cuota", re.compile(r"\b429\b|resource[_ ]?exhausted|quota|rate.?limit", re.IGNORECASE)),
    ("clave", re.compile(r"\b(401|403)\b|api[_ ]?key not valid|permission[_ ]denied|unauthenticated",
                         re.IGNORECASE)),
    ("no_existe", re.compile(r"\b404\b|not[_ ]found", re.IGNORECASE)),
    ("saturado", re.compile(r"\b503\b|unavailable|overloaded", re.IGNORECASE)),
    ("imagen", re.compile(r"\b400\b|invalid[_ ]argument", re.IGNORECASE)),
]


def clasificar(ex: BaseException) -> str:
    """tiempo | cuota | clave | no_existe | saturado | imagen | otro"""
    if isinstance(ex, TiempoAgotado):
        return "tiempo"
    nombre = type(ex).__name__
    if "ResourceExhausted" in nombre or "RateLimit" in nombre:
        return "cuota"
    codigo = codigo_http(ex)
    if codigo is not None:
        return {429: "cuota", 401: "clave", 403: "clave", 404: "no_existe", 503: "saturado",
                400: "imagen"}.get(codigo, "otro")
    texto = f"{nombre} {ex}"
    for tipo, patron in _POR_TEXTO:
        if patron.search(texto):
            return tipo
    return "otro"


def _describir(ex: BaseException) -> str:
    codigo = codigo_http(ex)
    return f"{type(ex).__name__}" + (f" (HTTP {codigo})" if codigo else "")


# ------------------------------------------------------------------ ejecución con tiempo máximo
def _con_tiempo(fn: Callable[[], Any], segundos: float) -> Any:
    """Corre fn con un tiempo máximo. Si no termina, se abandona (el hilo sigue, pero no se le espera)."""
    if segundos <= 0:
        raise TiempoAgotado()
    hilo = ThreadPoolExecutor(max_workers=1, thread_name_prefix="vision")
    futuro = hilo.submit(fn)
    try:
        return futuro.result(timeout=segundos)
    except TiempoAgotadoFuturo:
        # Desde Python 3.11 es el mismo TimeoutError que puede lanzar el SDK: si la tarea terminó, el error es
        # del modelo; si no, es nuestro tiempo máximo.
        if futuro.done():
            raise
        raise TiempoAgotado() from None
    finally:
        hilo.shutdown(wait=False, cancel_futures=True)


ejecutar: Callable[[Callable[[], Any], float], Any] = _con_tiempo     # reemplazable en los tests


# ------------------------------------------------------------------ la cadena
def invocar(candidatos: list[Candidato], mensaje: Any, esquema: type,
            timeout_intento: float = TIMEOUT_INTENTO, limite: float = LIMITE_TOTAL,
            traza: Callable[[str], None] | None = None) -> tuple[Any, str]:
    """Pide la respuesta con `esquema` recorriendo los candidatos. Devuelve (respuesta, «modelo (clave n)»).

    Lanza VisionAgotada si ninguno respondió (con el último error como causa)."""
    fin = reloj() + limite
    claves_caidas: set[int] = set()
    modelos_caidos: set[str] = set()
    ultimo: BaseException | None = None

    def fallo(c: Candidato, ex: BaseException, tardo: float, tipo: str) -> None:
        log.warning("Revisor de fotos: falló %s con %s: %s (%s) tras %.1f s",
                    c.nombre, f"clave {c.clave}", _describir(ex), tipo, tardo)
        if traza:
            traza(f"{c.etiqueta}: {_describir(ex)} ({tipo}) tras {tardo:.1f} s")

    for c in candidatos:
        if c.clave in claves_caidas or c.nombre in modelos_caidos:
            continue
        reintentado = False
        while True:
            restante = fin - reloj()
            if restante <= 0:
                raise VisionAgotada("se acabó el tiempo total") from ultimo
            inicio = reloj()
            try:
                r = ejecutar(lambda: c.modelo.with_structured_output(esquema).invoke(mensaje),
                             min(timeout_intento, restante))
            except Exception as ex:
                tardo = reloj() - inicio
                tipo = clasificar(ex)
                ultimo = ex
                fallo(c, ex, tardo, tipo)
                if tipo == "imagen":
                    raise VisionAgotada("el servicio rechazó la imagen (400)") from ex
                if tipo in ("cuota", "clave"):
                    claves_caidas.add(c.clave)
                elif tipo == "no_existe":
                    modelos_caidos.add(c.nombre)
                elif (tipo == "saturado" and tardo < RAPIDO_503 and not reintentado
                      and fin - reloj() > ESPERA_503 + 1.0):
                    reintentado = True
                    dormir(ESPERA_503)
                    continue
                break                                   # siguiente candidato
            log.info("Revisor de fotos: respondió %s con %s en %.1f s", c.nombre, f"clave {c.clave}",
                     reloj() - inicio)
            return r, c.etiqueta
    raise VisionAgotada(_describir(ultimo) if ultimo else "sin modelos de visión") from ultimo
