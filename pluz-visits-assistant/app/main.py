"""API del asistente de WhatsApp (§4 de la especificación). Ejecutar:  uvicorn app.main:app --port 8000

Lo usan el simulador web (localhost:5173 / 4200) y el backend Spring (POST /whatsapp/outbound).
"""
from __future__ import annotations

import dataclasses
import logging
import hmac
from pathlib import Path
from typing import Any, Literal

from fastapi import Depends, FastAPI, Header, HTTPException, Response
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

from . import config
from .agentes import (Contexto, DatosInvalidos, TelefonoInvalido, atender, demo_visita_hoy, iniciar_solicitud,
                      registrar_saliente, ronda_dia_antes, ronda_dia_visita, ronda_recordatorio,
                      ronda_sin_contacto)
from .decisor import crear_decisor
from .franjas import telefono_valido, zona_de
from .llm import describir, obtener_llm, obtener_vision, obtener_vision_respaldo
from .pluz_api import ErrorBackend, PluzApiClient, ReglaNegocio
from .pluz_api_fake import PluzApiFake
from .sesiones import Sesiones

# Los avisos (p. ej. fallos del modelo de visión) salen por stderr: es lo que muestra Railway en sus logs.
logging.basicConfig(level=logging.WARNING, format="%(asctime)s %(levelname)s %(name)s: %(message)s")

RAIZ = Path(__file__).resolve().parent.parent
ZONAS_VALIDAS = {"PANAMERICANA", "COLONIAL", "NORTE_CHICO"}
SIN_SESION = ("No encontramos una visita registrada con este número. "
              "Escríbenos desde el celular que registraste en tu solicitud.")


def construir_contexto() -> Contexto:
    if config.OFFLINE:
        api = PluzApiFake(ahora=config.ahora)
        llm, vision, vision_respaldo = None, None, None
    else:
        api = PluzApiClient(config.PLUZ_API_URL, config.PLUZ_ASSISTANT_USER, config.PLUZ_ASSISTANT_PASSWORD)
        llm = obtener_llm()
        vision = obtener_vision() if llm is not None or config.VISION_PROVIDER else None
        vision_respaldo = obtener_vision_respaldo() if vision is not None else None
    ruta = Path(config.SESIONES_DB)
    if not ruta.is_absolute():
        ruta = RAIZ / ruta
    return Contexto(api=api, sesiones=Sesiones(str(ruta)), decisor=crear_decisor(llm), llm=llm,
                    vision=vision, vision_respaldo=vision_respaldo, ahora=config.ahora)


CTX = construir_contexto()
app = FastAPI(title="Asistente de WhatsApp de Pluz", version="0.1.0")
app.add_middleware(CORSMiddleware, allow_origins=config.CORS_ORIGINS, allow_methods=["*"], allow_headers=["*"])


# ------------------------------------------------------------------ modelos de entrada
class Ubicacion(BaseModel):
    latitude: float
    longitude: float


class SolicitudIn(BaseModel):
    customerName: str = Field(min_length=2, max_length=120)
    customerPhone: str
    street: str = Field(min_length=3, max_length=200)
    reference: str | None = None
    district: str
    zone: str | None = None
    latitude: float
    longitude: float


class InboundIn(BaseModel):
    phone: str
    text: str | None = None
    buttonId: str | None = None
    location: Ubicacion | None = None
    imageBase64: str | None = None
    imageType: Literal["FACHADA", "MEDIDOR"] | None = None    # opcional: toda foto se registra como FACHADA


class OutboundIn(BaseModel):
    """Formato del backend. Sigue aceptando el antiguo {phone, text, sentAt, origen}."""
    phone: str
    text: str
    sentAt: str | None = None
    appointmentId: int | None = None
    kind: str | None = None                 # NotificationKind del backend, p. ej. ON_THE_WAY
    origin: str | None = None               # pluz | tecnico (también TECHNICIAN / SYSTEM)
    origen: Literal["pluz", "tecnico"] = "pluz"
    data: dict[str, Any] | None = None

    def origen_final(self) -> str:
        if self.origin:
            return "tecnico" if self.origin.strip().lower() in ("tecnico", "técnico", "technician") else "pluz"
        return self.origen


def _error(codigo: int, error: str, mensaje: str) -> HTTPException:
    return HTTPException(codigo, detail={"error": error, "message": mensaje})


def exigir_demo_key(x_demo_key: str | None = Header(default=None)) -> None:
    """Con DEMO_KEY definida, las rutas de demo exigen el header X-Demo-Key. Sin la variable, todo sigue abierto."""
    clave = config.demo_key()
    if clave and not hmac.compare_digest((x_demo_key or "").encode(), clave.encode()):
        raise _error(401, "demo_key_invalida", "Falta el header X-Demo-Key o no es correcto.")


SOLO_DEMO = [Depends(exigir_demo_key)]


def _resumen_ctx(ctx: Contexto, telefono: str) -> dict:
    return {"phone": telefono, "replies": ctx.respuestas, "trace": ctx.traza}


# ------------------------------------------------------------------ endpoints
@app.get("/health")
def salud():
    backend_ok = CTX.api.ping()
    modelos = describir()
    return {"ok": True, "backend": "up" if backend_ok else "down", "offline": config.OFFLINE,
            "llm": modelos["llm"], "vision": modelos["vision"], "vision_respaldo": modelos["vision_respaldo"],
            "decider": CTX.decisor.nombre, "umbral": config.UMBRAL}


@app.post("/api/v1/assistant/requests", status_code=201)
def nueva_solicitud(body: SolicitudIn):
    zona = body.zone or zona_de(body.district)
    if zona is None or (body.zone and body.zone not in ZONAS_VALIDAS):
        raise _error(422, "zona_no_atendida", "No atendemos ese distrito todavía.")
    if telefono_valido(body.customerPhone) is None:
        raise _error(422, "telefono_invalido", "El teléfono debe tener 9 dígitos y empezar en 9.")
    datos = body.model_dump() | {"zone": zona}
    try:
        ses, ctx = iniciar_solicitud(CTX, datos)
    except TelefonoInvalido:
        raise _error(422, "telefono_invalido", "El teléfono debe tener 9 dígitos y empezar en 9.")
    except DatosInvalidos as e:
        raise _error(422, "zona_no_atendida", str(e))
    return _resumen_ctx(ctx, ses.telefono)


@app.post("/api/v1/whatsapp/inbound")
def mensaje_entrante(body: InboundIn):
    telefono = telefono_valido(body.phone)
    if telefono is None:
        raise _error(422, "telefono_invalido", "El teléfono debe tener 9 dígitos y empezar en 9.")
    if body.imageBase64:
        entrada = {"tipo": "foto", "imagen_b64": body.imageBase64}
    elif body.location is not None:
        entrada = {"tipo": "ubicacion", "lat": body.location.latitude, "lon": body.location.longitude}
    elif body.buttonId:
        entrada = {"tipo": "boton", "id": body.buttonId, "label": _etiqueta_boton(telefono, body.buttonId)}
    elif body.text:
        entrada = {"tipo": "texto", "texto": body.text}
    else:
        raise _error(422, "mensaje_vacio", "Envía texto, botón, ubicación o foto.")
    ctx = atender(CTX, telefono, entrada)
    if ctx is None:
        return {"replies": [{"text": SIN_SESION, "buttons": []}], "trace": []}
    return {"replies": ctx.respuestas, "trace": ctx.traza}


def _etiqueta_boton(telefono: str, boton_id: str) -> str:
    ses = CTX.sesiones.obtener(telefono)
    if ses is None:
        return boton_id
    for m in reversed(ses.historial):
        for b in m.get("botones", []):
            if b["id"] == boton_id:
                return b["label"]
    return boton_id


@app.post("/api/v1/whatsapp/outbound", status_code=204)
def mensaje_saliente(body: OutboundIn):
    telefono = telefono_valido(body.phone) or body.phone
    registrar_saliente(CTX, telefono, body.text, origen=body.origen_final(),
                       tipo=(body.kind or "").strip().upper() or None, datos=body.data, cita_id=body.appointmentId)
    return Response(status_code=204)


@app.get("/api/v1/whatsapp/conversations")
def conversaciones():
    lista = []
    for ses in CTX.sesiones.todas():
        estado, cita = "SIN_CITA", None
        if ses.cita_id is not None:
            try:
                cita = CTX.api.get(ses.cita_id)
                estado = cita["status"]
            except (ReglaNegocio, ErrorBackend):
                estado = "SIN_CONEXION"
        ultimo = ses.historial[-1]["texto"] if ses.historial else ""
        lista.append({"phone": ses.telefono, "name": ses.nombre, "lastMessage": ultimo,
                      "appointmentId": ses.cita_id, "status": estado})
    return lista


@app.get("/api/v1/whatsapp/conversations/{telefono}")
def conversacion(telefono: str):
    telefono = telefono_valido(telefono) or telefono
    ses = CTX.sesiones.obtener(telefono)
    if ses is None:
        raise _error(404, "sin_conversacion", "No hay conversación con ese número.")
    cita = None
    if ses.cita_id is not None:
        try:
            cita = CTX.api.get(ses.cita_id)
        except (ReglaNegocio, ErrorBackend):
            cita = None
    return {"phone": ses.telefono, "name": ses.nombre, "appointment": cita,
            "messages": [{"de": m["de"], "texto": m["texto"], "botones": m.get("botones", []), "hora": m["hora"],
                          "tipo": m.get("tipo"), "datos": m.get("datos")}
                         for m in ses.historial]}


@app.post("/api/v1/assistant/rounds/{ronda}", dependencies=SOLO_DEMO)
def rondas(ronda: Literal["reminder", "no-contact", "day-before", "visit-day"], phone: str | None = None):
    """Rondas de la demo. day-before y visit-day aceptan ?phone= (sin fecha: se envía a esa cita)."""
    telefono = None
    if phone:
        telefono = telefono_valido(phone)
        if telefono is None:
            raise _error(422, "telefono_invalido", "El teléfono debe tener 9 dígitos y empezar en 9.")
    if ronda == "day-before":
        afectados = ronda_dia_antes(CTX, telefono)
    elif ronda == "visit-day":
        afectados = ronda_dia_visita(CTX, telefono)
    elif ronda == "reminder":
        afectados = ronda_recordatorio(CTX)
    else:
        afectados = ronda_sin_contacto(CTX)
    return {"affected": afectados}


@app.post("/api/v1/assistant/demo/visit-today", dependencies=SOLO_DEMO)
def demo_visita_de_hoy(phone: str):
    """Solo para la demo: la cita abierta de ese teléfono pasa a hoy (ventana de dos horas desde la hora en punto
    siguiente; de noche, 21:00–23:00) y se envía el aviso del día de la visita."""
    telefono = telefono_valido(phone)
    if telefono is None:
        raise _error(422, "telefono_invalido", "El teléfono debe tener 9 dígitos y empezar en 9.")
    try:
        resultado = demo_visita_hoy(CTX, telefono)
    except ReglaNegocio as e:
        raise _error(409, "regla_de_negocio", e.mensaje)
    except ErrorBackend as e:
        raise _error(503, "backend_no_disponible", str(e))
    if resultado is None:
        raise _error(404, "sin_cita_abierta", f"El teléfono {telefono} no tiene una cita abierta para mover a hoy.")
    return resultado


@app.post("/api/v1/assistant/reset", dependencies=SOLO_DEMO)
def reiniciar():
    global CTX
    CTX.sesiones.borrar_todas()
    if isinstance(CTX.api, PluzApiFake):                 # solo el backend simulado vuelve a su estado inicial
        CTX = dataclasses.replace(CTX, api=PluzApiFake(ahora=CTX.ahora), traza=[], respuestas=[])
    return {"ok": True, "nota": "Se borraron las conversaciones. Con backend real, las citas siguen en Spring."}
