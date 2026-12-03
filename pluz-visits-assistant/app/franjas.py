"""Franjas: plazo de tres días hábiles, texto para el cliente y validaciones de teléfono y zona.

Las franjas libres siempre vienen del backend (B1). Aquí solo se decide qué días se piden, cómo se muestran
y se valida lo que escribe el cliente. Todo texto sale en español peruano.
"""
from __future__ import annotations

import re
import unicodedata
from datetime import date, datetime, timedelta

DIAS = ["lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo"]
DIAS_CORTOS = ["lun", "mar", "mié", "jue", "vie", "sáb", "dom"]
MESES = ["enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto",
         "septiembre", "octubre", "noviembre", "diciembre"]
MESES_CORTOS = ["ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "set", "oct", "nov", "dic"]

BLOQUES = [(9, 11), (11, 13), (14, 16), (16, 18)]   # mismas ventanas que el backend (B1)
DIAS_PLAZO = 3                                       # días hábiles que se ofrecen
DIAS_PEDIDOS_BACKEND = 7                             # días calendario que se piden a B1
HORA_CORTE = 17                                      # después de esta hora, mañana ya no se ofrece
MAX_BOTONES_FRANJA = 4

# §5 del documento de especificación: distrito → zona (valores del enum Zone del backend)
ZONAS = {
    "los olivos": "PANAMERICANA", "independencia": "PANAMERICANA", "comas": "PANAMERICANA",
    "san martin de porres": "PANAMERICANA", "carabayllo": "PANAMERICANA", "puente piedra": "PANAMERICANA",
    "cercado de lima": "COLONIAL", "breña": "COLONIAL", "brena": "COLONIAL", "rimac": "COLONIAL",
    "san miguel": "COLONIAL", "pueblo libre": "COLONIAL", "callao": "COLONIAL", "bellavista": "COLONIAL",
    "la perla": "COLONIAL", "carmen de la legua": "COLONIAL",
    "huaral": "NORTE_CHICO", "huacho": "NORTE_CHICO", "huaura": "NORTE_CHICO", "barranca": "NORTE_CHICO",
    "supe": "NORTE_CHICO", "chancay": "NORTE_CHICO",
}


def _sin_tildes(t: str) -> str:
    t = unicodedata.normalize("NFD", t.strip().lower())
    return "".join(ch for ch in t if unicodedata.category(ch) != "Mn")


def zona_de(distrito: str) -> str | None:
    return ZONAS.get(_sin_tildes(distrito or ""))


# ------------------------------------------------------------------ plazo
def es_habil(d: date) -> bool:
    return d.weekday() < 5


def siguiente_habil(d: date) -> date:
    d = d + timedelta(days=1)
    while not es_habil(d):
        d += timedelta(days=1)
    return d


def primer_dia_ofrecible(ahora: datetime) -> date:
    """Mañana, o pasado mañana si ya pasó la hora de corte (17:00)."""
    d = siguiente_habil(ahora.date())
    if ahora.hour >= HORA_CORTE:
        d = siguiente_habil(d)
    return d


def ventana_de_plazo(ahora: datetime) -> tuple[date, int, list[date]]:
    """Devuelve (desde, días calendario a pedir al backend, los 3 primeros días hábiles del plazo).

    El backend cuenta `days` en días calendario y salta sábados y domingos: pedimos 7 (siempre trae
    al menos 5 días hábiles) y nos quedamos con los 3 primeros hábiles.
    """
    primero = primer_dia_ofrecible(ahora)
    dias = [primero]
    while len(dias) < DIAS_PLAZO:
        dias.append(siguiente_habil(dias[-1]))
    return primero, DIAS_PEDIDOS_BACKEND, dias


# ------------------------------------------------------------------ claves y textos
def clave(fecha: date | str, inicio: int, fin: int) -> str:
    f = fecha.isoformat() if isinstance(fecha, date) else fecha
    return f"{f}_{inicio:02d}-{fin:02d}"


def parsear(clave_: str) -> tuple[date, int, int]:
    fecha, ventana = clave_.split("_")
    ini, fin = ventana.split("-")
    return date.fromisoformat(fecha), int(ini), int(fin)


def _h12(h: int) -> int:
    return h if h <= 12 else h - 12


def _periodo(h: int) -> str:
    return "a. m." if h < 12 else "p. m."


def ventana_txt(inicio: int, fin: int) -> str:
    """«9–11 a. m.», «2–4 p. m.», «11 a. m. a 1 p. m.»"""
    p_ini, p_fin = _periodo(inicio), _periodo(fin if fin != 12 else 11)
    if p_ini == p_fin:
        return f"{_h12(inicio)}–{_h12(fin)} {p_fin}"
    return f"{_h12(inicio)} {p_ini} a {_h12(fin)} {p_fin}"


def franja_corta(fecha: date, inicio: int, fin: int) -> str:
    """Para los botones: «mié 3 dic · 9–11 a. m.»"""
    return f"{DIAS_CORTOS[fecha.weekday()]} {fecha.day} {MESES_CORTOS[fecha.month - 1]} · {ventana_txt(inicio, fin)}"


def franja_larga(fecha: date, inicio: int, fin: int) -> str:
    """Para los mensajes: «miércoles 3 de diciembre, de 9 a 11 a. m.»"""
    return f"{DIAS[fecha.weekday()]} {fecha.day} de {MESES[fecha.month - 1]}, de {ventana_txt(inicio, fin)}"


def fecha_larga(fecha: date) -> str:
    return f"{DIAS[fecha.weekday()]} {fecha.day} de {MESES[fecha.month - 1]}"


def de_slot(slot: dict) -> tuple[date, int, int]:
    """Convierte una franja del backend {visitDate, windowStart, windowEnd} en (fecha, inicio, fin)."""
    return (date.fromisoformat(slot["visitDate"]),
            int(str(slot["windowStart"])[:2]), int(str(slot["windowEnd"])[:2]))


def botones_de_slots(slots: list[dict]) -> list[dict]:
    """Hasta cuatro botones de franjas más «Otro día». El id es la clave de la franja."""
    botones = []
    for s in slots[:MAX_BOTONES_FRANJA]:
        f, ini, fin = de_slot(s)
        botones.append({"id": f"fr:{clave(f, ini, fin)}", "label": franja_corta(f, ini, fin)})
    botones.append({"id": "menu:otro_dia", "label": "Otro día"})
    return botones


# ------------------------------------------------------------------ validación de lo que escribe el cliente
def telefono_valido(telefono: str | None) -> str | None:
    """Devuelve el número de 9 dígitos que empieza en 9, o None. Acepta +51 y espacios."""
    if not telefono:
        return None
    t = re.sub(r"[\s\-().]", "", telefono)
    if t.startswith("+51"):
        t = t[3:]
    elif t.startswith("51") and len(t) == 11:
        t = t[2:]
    return t if re.fullmatch(r"9\d{8}", t) else None
