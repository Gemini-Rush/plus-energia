"""Capa de decisiones: Jev, un LLM que lo imita, o reglas. (Portado de pluz-agentes.)

Las tres implementaciones tienen la misma forma:
    decidir(estado, instrucciones, opciones, ahora) -> Decision(opcion, p, fuente)
    si_no(estado, instrucciones) -> probabilidad de "sí"
Así se prueba gratis con reglas o con un LLM gratuito, y luego se activa Jev sin cambiar los agentes.
"""
from __future__ import annotations

import re
import unicodedata
from dataclasses import dataclass
from datetime import datetime

import httpx
from pydantic import BaseModel, Field

from . import config
from .franjas import DIAS, parsear

_CLAVE_FRANJA = re.compile(r"^\d{4}-\d{2}-\d{2}_\d{2}-\d{2}$")


@dataclass
class Decision:
    opcion: str
    p: float
    fuente: str


def norm(t: str) -> str:
    t = unicodedata.normalize("NFD", t.lower())
    return "".join(ch for ch in t if unicodedata.category(ch) != "Mn")


# ------------------------------------------------------------------ Reglas
PALABRAS = {
    "confirmar": ["confirmo", "si estare", "ahi estare", "de acuerdo", "perfecto", "dale", "ok", "listo",
                  "si, ", "si.", "si ", "claro"],
    "reprogramar": ["no puedo", "no podre", "no voy a poder", "no voy a estar", "cambiar", "otro dia",
                    "otra hora", "reprogram", "mover", "puede ser el", "mejor el", "se puede el"],
    "llego_tarde": ["llego tarde", "llegare tarde", "voy a llegar tarde", "me demoro", "me voy a demorar",
                    "demoro unos", "espere"],
    "cancelar": ["cancelar", "cancela", "ya no quiero", "anular", "no necesito"],
    "corregir_direccion": ["direccion", "no es ahi", "a la vuelta", "calle de atras", "ubicacion",
                           "mz", "lote", "otra casa"],
    "duda": ["?", "que tengo", "como ", "cuanto", "cuando", "donde", "tablero", "cable", "murete",
             "caja", "foto", "document", "plazo", "presupuesto", "precio", "por que"],
    "queja": ["reclamo", "queja", "pesimo", "malo", "molest", "abuso", "nadie me"],
    "asesor": ["asesor", "una persona", "humano", "hablar con alguien"],
    # respuestas de contexto
    "afuera": ["afuera", "fuera", "fachada", "exterior", "en la pared de la calle"],
    "adentro": ["adentro", "dentro", "interior", "en la casa", "patio"],
    "nose": ["no se", "nose", "ni idea", "no estoy seguro"],
    "acepta": ["si", "claro", "lo tomo", "me sirve", "acepto", "dale", "ok", "de acuerdo"],
    "rechaza": ["no gracias", "no puedo", "no me sirve", "no,", "no."],
    "estado_cita": ["cuando viene", "a que hora", "mi cita", "mi visita", "estado", "confirmad", "quien viene"],
    "preparacion": ["tablero", "cable", "murete", "caja", "medidor", "foto", "preparar", "comprar", "listo"],
    "presupuesto_o_rechazo": ["presupuesto", "precio", "caro", "cobr", "rechaz", "pago", "costo"],
    "confirma": ["si", "es ahi", "correcto", "exacto", "esa es", "asi es", "es aqui", "ahi mismo"],
    "corrige": ["no es ahi", "no es alli", "no es aqui", "no es esa", "esta mal", "otra direccion", "a la vuelta",
                "mas alla", "al costado", "al frente", "cuadra", "calle", "jr ", "av ", "mz", "lote",
                "referencia", "equivoc"],
    "referencia": ["casa", "porton", "frente", "al lado", "esquina", "color", "parque", "tienda", "verde",
                   "azul", "rejas", "numero"],
}


def solo_cliente(estado: str) -> str:
    """Las reglas solo miran lo que escribió el cliente, no el contexto."""
    m = re.search(r"Respuesta del cliente: «(.*)»\s*$", estado, re.S)
    return m.group(1) if m else estado


def _horas_mencionadas(t: str) -> list[int]:
    hs = []
    for m in re.finditer(r"\b(?:a las |las )?(\d{1,2})(?::\d{2})?\s*(am|pm|de la tarde|de la manana)?", t):
        h = int(m.group(1))
        if h > 23:
            continue
        suf = m.group(2) or ""
        if ("pm" in suf or "tarde" in suf or (h < 8)) and h < 12:
            h += 12
        hs.append(h)
    return hs


def _puntaje_franja(msg: str, clave: str, ahora: datetime) -> float:
    d, ini, fin = parsear(clave)
    s = 0.0
    dia = norm(DIAS[d.weekday()])
    if dia in msg:
        s += 3
    hoy = ahora.date()
    manana_es_dia = re.search(r"(?<!la )(?<!por la )(?<!en la )(?<!de la )\bmanana\b", msg) and "pasado manana" not in msg
    niega_manana = re.search(r"\bmanana\s+(no|tampoco)\b|\bno\s+(puedo|podre|voy a poder|estare|estoy)\s+manana", msg)
    if manana_es_dia and (d - hoy).days == 1:
        s += -3 if niega_manana else 3
    if "pasado manana" in msg and (d - hoy).days == 2:
        s += 3
    if "tarde" in msg and ini >= 14:
        s += 1.5
    if re.search(r"(en|por|de) la manana|temprano", msg) and ini < 13:
        s += 1.5
    for h in _horas_mencionadas(msg):
        if ini <= h < fin:
            s += 2
    return s


class DecisorReglas:
    nombre = "reglas"

    def decidir(self, estado: str, instrucciones: str, opciones: dict[str, str], ahora: datetime) -> Decision:
        msg = norm(solo_cliente(estado))
        if opciones and all(_CLAVE_FRANJA.match(k) for k in opciones):     # elegir horario
            puntajes = {k: _puntaje_franja(msg, k, ahora) for k in opciones}
        else:
            puntajes = {k: sum(1 for w in PALABRAS.get(k, []) if w in msg) for k in opciones}
            if "queja" in puntajes and puntajes["queja"]:
                puntajes["queja"] += 1
            if "confirma" in puntajes and re.match(r"\s*no\b", msg):
                puntajes["confirma"] = 0       # "no es ahí" no confirma
        orden = sorted(puntajes.items(), key=lambda kv: -kv[1])
        mejor, s1 = orden[0]
        s2 = orden[1][1] if len(orden) > 1 else 0
        if s1 <= 0:
            k = "otro" if "otro" in opciones else mejor
            return Decision(k, 0.35, self.nombre)
        p = 0.93 if s1 - s2 >= 1 else 0.62
        return Decision(mejor, p, self.nombre)

    def si_no(self, estado: str, instrucciones: str) -> float:
        if "referencia" in instrucciones:
            n = sum(1 for w in PALABRAS["referencia"] if w in norm(estado))
            return 0.9 if n >= 2 else (0.6 if n == 1 else 0.1)
        return 0.9


# ------------------------------------------------------------------ LLM que imita a Jev
class _Eleccion(BaseModel):
    opcion: str = Field(description="La clave exacta de una de las opciones permitidas")
    probabilidad: float = Field(ge=0, le=1, description="Qué tan seguro estás, de 0 a 1")


class _SiNo(BaseModel):
    probabilidad_si: float = Field(ge=0, le=1)


class DecisorLLM:
    nombre = "llm"

    def __init__(self, llm):
        self.llm = llm
        self.respaldo = DecisorReglas()

    def decidir(self, estado, instrucciones, opciones, ahora):
        lista = "\n".join(f"- {k}: {v}" for k, v in opciones.items())
        prompt = (f"Eres un clasificador. {instrucciones}\nElige exactamente UNA clave de esta lista:\n{lista}\n\n"
                  f"Hoy es {DIAS[ahora.weekday()]} {ahora.date().isoformat()}.\n"
                  f"Contexto y mensaje del cliente:\n{estado}\n"
                  "Responde la clave y tu probabilidad de acierto.")
        try:
            r: _Eleccion = self.llm.with_structured_output(_Eleccion).invoke(prompt)
            if r.opcion not in opciones:
                raise ValueError(f"opción inválida: {r.opcion}")
            return Decision(r.opcion, float(r.probabilidad), self.nombre)
        except Exception:     # nunca se cae el flujo por el modelo
            return self.respaldo.decidir(estado, instrucciones, opciones, ahora)

    def si_no(self, estado, instrucciones):
        try:
            r: _SiNo = self.llm.with_structured_output(_SiNo).invoke(
                f"{instrucciones}\n\n{estado}\n\nDa la probabilidad de que la respuesta sea sí.")
            return float(r.probabilidad_si)
        except Exception:
            return 0.5


# ------------------------------------------------------------------ Jev (TypeSafe)
class DecisorJev:
    """API de decisiones de Jev (formato de docs.aimlapi.com, tipos `choice` y `noul`)."""
    nombre = "jev"

    def __init__(self, respaldo, api_key: str = "", url: str = "", model: str = "", transport=None):
        self.cliente = httpx.Client(timeout=8, headers={"Authorization": f"Bearer {api_key}"},
                                    transport=transport)
        self.url = url or config.JEV_URL
        self.model = model or config.JEV_MODEL
        self.respaldo = respaldo

    def _llamar(self, estado, preguntas: dict) -> dict:
        r = self.cliente.post(self.url, json={"model": self.model, "state": estado,
                                              "questions": preguntas, "images": []})
        r.raise_for_status()
        return r.json()["answers"]

    def decidir(self, estado, instrucciones, opciones, ahora):
        try:
            a = self._llamar(estado, {"q": {"type": "choice", "instructions": instrucciones,
                                            "criteria": opciones}})["q"]
            return Decision(a["choice"], float(a["confidence"]), self.nombre)
        except Exception:
            return self.respaldo.decidir(estado, instrucciones, opciones, ahora)

    def si_no(self, estado, instrucciones):
        try:
            a = self._llamar(estado, {"q": {"type": "noul", "instructions": instrucciones}})["q"]
            return float(a["noul"])
        except Exception:
            return self.respaldo.si_no(estado, instrucciones)


def crear_decisor(llm):
    """Elige el decisor según el .env (DECIDER) y si hay LLM disponible."""
    tipo = config.decisor_activo(hay_llm=llm is not None)
    if tipo == "jev":
        respaldo = DecisorLLM(llm) if llm is not None else DecisorReglas()
        return DecisorJev(respaldo, api_key=config.JEV_API_KEY)
    if tipo == "llm" and llm is not None:
        return DecisorLLM(llm)
    return DecisorReglas()


def decidir(ctx, estado: str, instrucciones: str, opciones: dict[str, str], pieza: str) -> Decision:
    """Decide con el decisor del contexto y deja huella en la traza."""
    d = ctx.decisor.decidir(estado, instrucciones, opciones, ctx.ahora())
    etiqueta = {"jev": "Jev", "llm": "LLM (imitando a Jev)", "reglas": "Reglas (sin IA)"}.get(d.fuente, d.fuente)
    ctx.tr("jev", f"{pieza} → {etiqueta}", f"{instrucciones} → {d.opcion} · {d.p:.2f}")
    return d


def si_no(ctx, estado: str, instrucciones: str, pieza: str) -> float:
    p = ctx.decisor.si_no(estado, instrucciones)
    ctx.tr("jev", pieza, f"{instrucciones} → sí {p:.2f}")
    return p
