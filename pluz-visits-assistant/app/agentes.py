"""Grafo de agentes con LangGraph (portado de pluz-agentes).

Cada mensaje del cliente recorre:  router → (accion | agendamiento | consulta | revisor_fotos | relevo | asesor
                                              | aclarar | respaldo)

Regla de oro: Jev (o su reemplazo) decide, el LLM redacta o mira fotos, y el código actúa.
Los agentes NUNCA guardan el estado de la cita: lo leen y lo cambian con PluzApiClient (backend Spring).
Lo único que guardan es la conversación (Sesion, en SQLite).
"""
from __future__ import annotations

import dataclasses
import re
from dataclasses import dataclass, field
from datetime import date, datetime, time
from typing import Any, Callable, Literal, TypedDict

from langgraph.graph import END, START, StateGraph
from pydantic import BaseModel, Field

from . import config
from . import franjas as fr
from . import vision as vis
from .config import UMBRAL
from .conocimiento import buscar
from .decisor import decidir, si_no
from .pluz_api import ErrorBackend, ReglaNegocio
from .sesiones import Sesion, Sesiones

INTENCIONES = {
    "confirmar": "Confirma o acepta su horario actual",
    "reprogramar": "Quiere cambiar el día u hora de la visita, o propone otro horario",
    "llego_tarde": "Avisa que llegará tarde o que el técnico espere",
    "cancelar": "Quiere cancelar la visita o la solicitud",
    "corregir_direccion": "Corrige su dirección o explica dónde queda su casa",
    "duda": "Hace una pregunta sobre su visita, la preparación, plazos o costos",
    "queja": "Se queja o reclama",
    "asesor": "Pide hablar con una persona",
    "otro": "Ninguna de las anteriores",
}
# Con el chat del técnico abierto, estas intenciones NO se reenvían al técnico.
ESCALA_CHAT = {"cancelar", "reprogramar", "asesor", "queja"}
# Con la cita agendada solo se atiende esto; lo demás recibe la respuesta fija (sin respaldo ni charla libre).
AGENDADA = {"CONFIRMADO", "REPROGRAMADO"}
PERMITIDAS_AGENDADA = {"reprogramar", "cancelar", "asesor", "queja", "llego_tarde", "duda"}
# Preguntas que el propio asistente abrió con la cita agendada: su respuesta se procesa normalmente.
ESPERAS_CON_CITA = {"franja", "cancelar", "direccion_ref"}

IDIOMAS = {"ESPANOL": "Español", "QUECHUA": "Quechua", "INGLES": "English"}        # etiqueta del botón
IDIOMA_EN_TEXTO = {"QUECHUA": "quechua", "INGLES": "inglés"}
PALABRAS_IDIOMA = {"QUECHUA": ("quechua", "runasimi", "runa simi"), "INGLES": ("ingles", "english"),
                   "ESPANOL": ("espanol", "castellano", "spanish")}

FOTO_PEDIDA = "Para que el técnico ubique tu casa, envíanos una foto de la fachada, de día y de frente."
AGENDAMIENTO_COMPLETO = "¡Listo! Tu agendamiento está completo. Te recordaremos tu visita un día antes."
FOTO_REPETIDA = "Ya recibimos tu foto. Tu agendamiento está completo."
MOTIVO_GENERICO = "está oscura o no se ve la fachada completa"
MAX_MOTIVO = 100

PREGUNTAS = {
    "idioma": "en qué idioma prefiere que lo atendamos",
    "foto_fachada": "una foto de la fachada de su casa, de día y de frente",
    "tarde": "si prefiere cambiar su visita a otro horario",
    "medidor": "dónde estará su medidor (afuera o adentro)",
    "direccion": "si su casa está en el punto que se le mostró en el mapa",
    "direccion_ref": "su ubicación o una referencia para llegar a su casa",
    "franja": "qué horario prefiere de los ofrecidos",
    "cancelar": "si confirma que quiere cancelar",
}


@dataclass
class Contexto:
    """Todo lo que usa un turno. Las dependencias entran aquí: el grafo no tiene globales."""
    api: Any                                   # PluzApiClient o PluzApiFake
    sesiones: Sesiones
    decisor: Any                               # DecisorReglas | DecisorLLM | DecisorJev
    llm: Any = None                            # None = sin IA (plantillas y reglas)
    vision: Any = None                         # modelo con visión para fotos (opcional)
    vision_respaldo: Any = None                # VISION_MODEL_RESPALDO (solo si no se da vision_candidatos)
    vision_candidatos: list = field(default_factory=list)   # cadena completa (vision.Candidato), con 2 claves
    ahora: Callable[[], datetime] = config.ahora
    traza: list = field(default_factory=list)
    respuestas: list = field(default_factory=list)

    def tr(self, tipo: str, nodo: str, detalle: str) -> None:
        self.traza.append({"tipo": tipo, "nodo": nodo, "detalle": detalle})


class Estado(TypedDict, total=False):
    ctx: Contexto
    ses: Sesion
    cita: dict | None          # snapshot de la cita en el backend al empezar el turno
    entrada: dict              # {"tipo": "texto"|"boton"|"foto"|"ubicacion", ...}
    ruta: str
    intencion: str


class TelefonoInvalido(Exception):
    pass


class DatosInvalidos(Exception):
    pass


def B(label: str, id_: str) -> dict:
    return {"id": id_, "label": label}


def _con_punto(texto: str) -> str:
    """Cierra una frase con punto sin duplicarlo (nombres como «Luis R.» ya traen punto)."""
    return texto if texto.endswith((".", "!", "?")) else texto + "."


def primer_nombre(ses: Sesion) -> str:
    return (ses.nombre or "").split(" ")[0] or "hola"


# ------------------------------------------------------------------ utilidades de contexto
def enviar(ctx: Contexto, ses: Sesion, texto: str, botones: list[dict] | None = None) -> None:
    botones = botones or []
    ctx.sesiones.agregar(ses, "asistente", texto, botones, hora=ctx.ahora().isoformat(timespec="minutes"))
    ctx.respuestas.append({"text": texto, "buttons": botones})
    ctx.tr("mensaje", "Asistente", texto)


def cita_actual(ctx: Contexto, ses: Sesion) -> dict | None:
    if ses.cita_id is None:
        return None
    return ctx.api.get(ses.cita_id)


def contexto(ses: Sesion, texto: str) -> str:
    """Lo que el decisor necesita para entender una respuesta corta como 'No es ahí'."""
    ultimo = next((m["texto"] for m in reversed(ses.historial[:-1])
                   if m["de"] in ("asistente", "pluz", "tecnico")), "")
    t = f"Último mensaje del asistente: «{ultimo[:300]}»\n"
    if ses.esperando:
        t += f"El asistente espera saber {PREGUNTAS.get(ses.esperando, ses.esperando)}.\n"
    return t + f"Respuesta del cliente: «{texto}»"


def botones_idioma() -> list[dict]:
    return [B(label, f"idi:{codigo}") for codigo, label in IDIOMAS.items()]


def botones_agendada() -> list[dict]:
    return [B("Reprogramar", "menu:horario"), B("Cancelar visita", "cancel:pedir"),
            B("Hablar con un asesor", "asesor")]


def botones_contexto(ses: Sesion) -> list[dict]:
    if ses.esperando == "idioma":
        return botones_idioma()
    if ses.esperando == "foto_fachada":
        return []
    if ses.esperando in ("direccion", "direccion_ref"):
        return [B("Sí, es ahí", "dir:ok"), B("No es ahí", "dir:no")]
    if ses.esperando == "medidor":
        return [B("Afuera", "med:afuera"), B("Adentro", "med:adentro"), B("No sé", "med:nose")]
    return [B("Cambiar mi horario", "menu:horario"), B("Tengo una pregunta", "menu:pregunta"),
            B("Hablar con un asesor", "asesor")]


def fecha_y_franja(cita: dict) -> tuple[str, str]:
    """(«jueves 3 de diciembre», «9–11 a. m.») a partir de la API."""
    f = date.fromisoformat(cita["visitDate"])
    return fr.fecha_larga(f), fr.ventana_txt(int(cita["windowStart"][:2]), int(cita["windowEnd"][:2]))


def esta_agendada(cita: dict | None) -> bool:
    return bool(cita) and cita.get("status") in AGENDADA and bool(cita.get("visitDate"))


def fachada_aceptada(cita: dict | None) -> bool:
    """Lee las fotos de GET appointment; si no vienen, el resumen del backend."""
    if not cita:
        return False
    fotos = cita.get("photos")
    if fotos is None:
        return cita.get("photosSummary") == "Fotos listas"
    return any(f.get("type") == "FACHADA" and f.get("reviewStatus") == "REVISADA_IA" for f in fotos)


def motivo_limpio(motivo: str | None) -> str:
    """El motivo del modelo de visión, en una línea, sin dígitos y hasta 100 caracteres."""
    m = " ".join((motivo or "").split()).strip(" .!¡¿?")
    if not m or re.search(r"\d", m):
        return MOTIVO_GENERICO
    if len(m) > MAX_MOTIVO:
        m = m[:MAX_MOTIVO].rsplit(" ", 1)[0].rstrip(" ,;:")
    return m[0].lower() + m[1:]


def texto_foto_rechazada(motivo: str | None) -> str:
    return f"La foto no se ve bien: {motivo_limpio(motivo)}. ¿Puedes tomarla de día, a un metro de la pared?"


def texto_agendada(cita: dict) -> str:
    fecha, franja = fecha_y_franja(cita)
    return _con_punto(f"Tu visita ya está agendada para el {fecha}, de {franja}") + " Si necesitas algo, elige una opción:"


def estado_texto(cita: dict | None) -> str:
    """Texto de estado a partir de la API. Las fechas y horas salen del backend, nunca del LLM."""
    if cita is None:
        return "Todavía no tienes una visita agendada."
    estado = cita.get("status")
    if estado in ("CONFIRMADO", "REPROGRAMADO") and cita.get("visitDate"):
        f = date.fromisoformat(cita["visitDate"])
        ini, fin = int(cita["windowStart"][:2]), int(cita["windowEnd"][:2])
        t = _con_punto(f"Tu visita está confirmada para el {fr.franja_larga(f, ini, fin)}")
        if cita.get("technicianName"):
            t += " " + _con_punto(f"Te visitará {cita['technicianName']}")
        if cita.get("chatOpen"):
            t += " Tu técnico ya va en camino."
        return t
    if estado == "PENDIENTE":
        return "Aún no tienes un horario confirmado. Escríbeme y te muestro los horarios."
    return f"El estado de tu visita es: {cita.get('statusLabel') or estado}."


def _payload_cita(ses: Sesion) -> dict:
    return {"customerName": ses.nombre, "customerPhone": ses.telefono, "street": ses.calle,
            "reference": ses.referencia, "district": ses.distrito, "zone": ses.zona,
            "latitude": ses.latitud, "longitude": ses.longitud, "language": ses.idioma or "ESPANOL"}


# ------------------------------------------------------------------ mensajes reutilizables
def ofrecer_franjas(ctx: Contexto, ses: Sesion, texto_cliente: str | None = None, intro: str | None = None):
    desde, dias_cal, habiles = fr.ventana_de_plazo(ctx.ahora())
    slots = [s for s in ctx.api.availability(ses.zona, desde, dias_cal)
             if fr.de_slot(s)[0] in habiles]
    if not slots:
        enviar(ctx, ses, "Por ahora no quedan horarios dentro de tu plazo. Te paso con un asesor.")
        a_asesor(ctx, ses, "Sin cupos dentro del plazo")
        return
    elegidas = slots[:fr.MAX_BOTONES_FRANJA]
    if texto_cliente:
        por_clave = {fr.clave(*fr.de_slot(s)): s for s in slots}
        opciones = {k: fr.franja_larga(*fr.de_slot(s)) for k, s in por_clave.items()}
        d = decidir(ctx, texto_cliente, "¿Qué horario de esta lista encaja mejor con lo que pide el cliente?",
                    opciones, "Agendamiento")
        if d.opcion in opciones and d.p >= 0.6:
            f, ini, _ = fr.parsear(d.opcion)
            mismo_dia = [s for s in slots if fr.de_slot(s)[0] == f and fr.clave(*fr.de_slot(s)) != d.opcion]
            tarde = ini >= 14
            vecinas = [s for s in mismo_dia if (fr.de_slot(s)[1] >= 14) == tarde] or mismo_dia
            elegidas = [por_clave[d.opcion]] + vecinas[:1]
            intro = intro or "Claro. Tengo estos horarios para lo que me pides:"
        else:
            intro = intro or "No encontré justo ese horario. Estos son los más cercanos:"
    ses.ofrecidas = elegidas
    ses.esperando = "franja"
    enviar(ctx, ses,
           intro or f"Estos son los horarios disponibles para tu visita (hasta el {fr.fecha_larga(habiles[-1])}):",
           fr.botones_de_slots(elegidas))


def a_asesor(ctx: Contexto, ses: Sesion, motivo: str) -> None:
    ses.con_asesor = True
    ses.motivo_asesor = motivo
    ctx.tr("codigo", "Traspaso a persona", f"{ses.telefono}: {motivo}")


def _preguntar_direccion(ctx: Contexto, ses: Sesion) -> None:
    ses.esperando = "direccion"
    enviar(ctx, ses, f"¿Tu casa está en este punto?\n[mapa] {ses.calle}",
           [B("Sí, es ahí", "dir:ok"), B("No es ahí", "dir:no")])


def idioma_de_texto(texto: str) -> str | None:
    t = fr._sin_tildes(texto)
    for codigo, palabras in PALABRAS_IDIOMA.items():
        if any(p in t for p in palabras):
            return codigo
    return None


def _fijar_idioma(ctx: Contexto, ses: Sesion, codigo: str) -> None:
    """El idioma se guarda para pedir un técnico que lo hable. La conversación sigue en español."""
    ses.idioma = codigo
    ctx.tr("codigo", "Solicitud", f"Idioma preferido: {codigo}")
    if codigo != "ESPANOL":
        enviar(ctx, ses, "Por ahora te escribiremos en español. Pediremos que te visite un técnico que hable "
                         f"{IDIOMA_EN_TEXTO[codigo]}.")
    _preguntar_direccion(ctx, ses)


def _seguir_tras_direccion(ctx: Contexto, ses: Sesion) -> None:
    if ses.cita_id is not None:
        return
    if ses.medidor is None:
        ses.esperando = "medidor"
        enviar(ctx, ses, "¿Dónde irá el medidor de luz?",
               [B("Afuera", "med:afuera"), B("Adentro", "med:adentro"), B("No sé", "med:nose")])
    else:
        ofrecer_franjas(ctx, ses)


def _no_es_ahi(ctx: Contexto, ses: Sesion) -> None:
    ses.direccion_confirmada = False
    ses.esperando = "direccion_ref"
    enviar(ctx, ses, "Gracias por avisar. Para que el técnico llegue bien, compártenos tu ubicación desde "
                     "WhatsApp (clip → Ubicación). Si no puedes, escríbeme una referencia: una calle o un "
                     "lugar cercano.", [B("Enviar mi ubicación", "dir:pin")])


def _direccion_ok(ctx: Contexto, ses: Sesion) -> None:
    ses.direccion_confirmada = True
    ses.esperando = None
    if ses.medidor is None:
        ses.esperando = "medidor"
        enviar(ctx, ses, "Perfecto. ¿Dónde irá el medidor de luz?",
               [B("Afuera", "med:afuera"), B("Adentro", "med:adentro"), B("No sé", "med:nose")])
    else:
        ofrecer_franjas(ctx, ses)


def _guardar_referencia(ctx: Contexto, ses: Sesion, texto: str) -> None:
    ses.referencia = texto
    ses.esperando = None
    if ses.cita_id is not None:
        ctx.api.update_address(ses.cita_id, reference=texto)
        enviar(ctx, ses, "Gracias, actualicé tu referencia para el técnico.")
        return
    ctx.tr("codigo", "Servicio de citas", "referencia guardada para el técnico")
    enviar(ctx, ses, "Gracias, guardé tu referencia para el técnico.")
    _seguir_tras_direccion(ctx, ses)


def _guardar_ubicacion(ctx: Contexto, ses: Sesion, lat: float, lon: float) -> None:
    ses.latitud, ses.longitud = lat, lon
    ses.direccion_confirmada = True
    ses.esperando = None
    if ses.cita_id is not None:
        ctx.api.update_address(ses.cita_id, latitude=lat, longitude=lon)
        enviar(ctx, ses, "Gracias, actualicé tu ubicación para el técnico.")
        return
    enviar(ctx, ses, "Gracias, guardé tu ubicación para el técnico.")
    _seguir_tras_direccion(ctx, ses)


def _fijar_medidor(ctx: Contexto, ses: Sesion, valor: str) -> None:
    ses.medidor = valor
    ses.esperando = None
    ctx.tr("codigo", "Servicio de citas", f"medidor {valor}")
    if valor == "adentro":
        enviar(ctx, ses, "Gracias. La visita dura entre 15 y 20 minutos y debe haber alguien mayor de edad "
                         "en casa para abrir.")
    elif valor == "afuera":
        enviar(ctx, ses, "Gracias. Como el medidor estará afuera, el técnico puede hacer la visita aunque no "
                         "estés.")
    else:
        enviar(ctx, ses, "No te preocupes, el técnico confirmará el lugar en la visita.")
    ofrecer_franjas(ctx, ses)


def _elegir_franja(ctx: Contexto, ses: Sesion, clave_: str) -> None:
    if clave_ not in {fr.clave(*fr.de_slot(s)) for s in ses.ofrecidas}:
        enviar(ctx, ses, "Ese horario ya no está en la lista. Te muestro otros.")
        ofrecer_franjas(ctx, ses)
        return
    f, ini, fin = fr.parsear(clave_)
    nueva = ses.cita_id is None
    try:
        if nueva:
            datos = {**_payload_cita(ses), "visitDate": f.isoformat(),
                     "windowStart": f"{ini:02d}:00:00", "windowEnd": f"{fin:02d}:00:00"}
            c = ctx.api.schedule(datos)
            ses.cita_id = c["id"]
            enviar(ctx, ses,
                   f"¡Listo, {primer_nombre(ses)}! " + _con_punto(f"Tu visita quedó para el {fr.franja_larga(f, ini, fin)}") + " "
                   "El técnico te pedirá un código de cuatro dígitos que te llegará el día de la visita.")
        else:
            c = ctx.api.reschedule(ses.cita_id, f, ini, fin)
            # El backend ya avisa al cliente de la reprogramación: aquí solo lo que el backend no dice.
            enviar(ctx, ses, "Recuerda que el técnico te pedirá un código de cuatro dígitos el día de la visita.")
    except ReglaNegocio as e:
        ctx.tr("codigo", "Servicio de citas", f"Rechazado por el backend: {e.mensaje}")
        enviar(ctx, ses, "Ese horario ya no está disponible. Te muestro otros.")
        ofrecer_franjas(ctx, ses)
        return
    ses.ofrecidas = []
    ses.esperando = None
    if nueva and not fachada_aceptada(c):
        ses.esperando = "foto_fachada"
        enviar(ctx, ses, FOTO_PEDIDA)


def _pedir_cancelacion(ctx: Contexto, ses: Sesion) -> None:
    ses.esperando = "cancelar"
    enviar(ctx, ses, "¿Seguro que quieres cancelar tu visita técnica?",
           [B("Sí, cancelar", "cancel:si"), B("No, mantener", "cancel:no")])


def _cancelar(ctx: Contexto, ses: Sesion, confirma: bool) -> None:
    ses.esperando = None
    if not confirma:
        enviar(ctx, ses, "Bien, mantenemos tu visita.")
        return
    if ses.cita_id is not None:
        antes = ctx.api.get(ses.cita_id)
        ctx.api.cancel(ses.cita_id)
        enviar(ctx, ses, "Si necesitas retomarla, escríbenos.")   # el backend ya avisó la cancelación
        try:
            ofrecer_horario_liberado(ctx, ses, antes)
        except (ReglaNegocio, ErrorBackend) as e:              # la oferta es opcional: no tumba la cancelación
            ctx.tr("codigo", "Horario liberado", f"No se pudo ofrecer: {e}")
    else:
        ses.cancelada = True
        enviar(ctx, ses, "Listo, cancelamos tu solicitud. Si necesitas retomarla, escríbenos.")


def _llegare_tarde(ctx: Contexto, ses: Sesion, cita: dict | None, texto: str = "Llegaré más tarde") -> None:
    if cita is not None and cita.get("chatOpen"):
        ctx.api.customer_message(cita["id"], texto)
        ctx.tr("codigo", "Relevo", "Aviso de demora enviado al técnico")
        enviar(ctx, ses, "Le avisé al técnico.")
        return
    ses.esperando = "tarde"
    enviar(ctx, ses, "¿Prefieres cambiar tu visita a otro horario?",
           [B("Sí, reprogramar", "tarde:si"), B("No, estaré a tiempo", "tarde:no")])


def _tecnico_en_camino(ses: Sesion) -> str | None:
    """Nombre del técnico del último aviso «en camino» guardado en el historial."""
    for m in reversed(ses.historial):
        if m.get("tipo") == "ON_THE_WAY" and (m.get("datos") or {}).get("technicianName"):
            return m["datos"]["technicianName"]
    return None


def _estoy_en_casa(ctx: Contexto, ses: Sesion, cita: dict | None) -> None:
    if cita is None:
        enviar(ctx, ses, "Todavía no tienes una visita agendada.")
        return
    try:
        ctx.api.customer_message(cita["id"], "Estoy en casa")
    except ReglaNegocio as e:
        ctx.tr("codigo", "Relevo", f"El backend no aceptó el mensaje: {e.mensaje}")
        enviar(ctx, ses, "No pude avisar al técnico. Intenta de nuevo en un momento.")
        return
    nombre = cita.get("technicianName") or _tecnico_en_camino(ses) or "tu técnico"
    enviar(ctx, ses, _con_punto(f"Le avisé a {nombre}"))


def ofrecer_horario_liberado(ctx: Contexto, ses_cancela: Sesion, liberada: dict) -> str | None:
    """Ofrece el horario que dejó una cancelación al siguiente cliente de la misma zona con cita más tarde."""
    if not esta_agendada(liberada):
        return None
    f, ini, fin = fr.de_slot(liberada)
    if datetime.combine(f, time(ini)) <= ctx.ahora():
        return None
    candidatos = []
    for otra in ctx.sesiones.todas():
        if otra.telefono == ses_cancela.telefono or otra.cita_id is None or otra.zona != ses_cancela.zona:
            continue
        try:
            c = ctx.api.get(otra.cita_id)
        except (ReglaNegocio, ErrorBackend):
            continue
        if not esta_agendada(c) or c.get("chatOpen") or not c.get("canReschedule", True):
            continue
        fo, io, _ = fr.de_slot(c)
        if (fo, io) > (f, ini):
            candidatos.append(((fo, io), otra))
    if not candidatos:
        return None
    otra = min(candidatos, key=lambda x: x[0])[1]
    otra.oferta = {"visitDate": f.isoformat(), "windowStart": f"{ini:02d}:00:00", "windowEnd": f"{fin:02d}:00:00"}
    aparte = dataclasses.replace(ctx, respuestas=[])     # el mensaje va al otro cliente, no a quien canceló
    enviar(aparte, otra, _con_punto(f"Se liberó un horario el {fr.fecha_larga(f)}, de {fr.ventana_txt(ini, fin)}")
           + " ¿Puedes adelantar tu visita?", [B("Sí", "adel:si"), B("No", "adel:no")])
    ctx.sesiones.guardar(otra)
    ctx.tr("codigo", "Horario liberado", f"Ofrecido a {otra.telefono}")
    return otra.telefono


def _adelantar(ctx: Contexto, ses: Sesion, acepta: bool) -> None:
    oferta, ses.oferta = ses.oferta, None
    if not acepta:
        enviar(ctx, ses, "Bien, mantenemos tu visita.")
        return
    if oferta is None or ses.cita_id is None:
        enviar(ctx, ses, "Ese horario ya no está disponible. Mantenemos tu visita.")
        return
    f, ini, fin = fr.de_slot(oferta)
    try:
        ctx.api.reschedule(ses.cita_id, f, ini, fin)
    except ReglaNegocio as e:
        ctx.tr("codigo", "Servicio de citas", f"Rechazado por el backend: {e.mensaje}")
        enviar(ctx, ses, "Ese horario ya no está disponible. Mantenemos tu visita.")
        return
    enviar(ctx, ses, "Listo, adelantamos tu visita.")       # la fecha nueva la avisa el backend


# ------------------------------------------------------------------ router
def router(st: Estado) -> Estado:
    ctx, ses, cita, e = st["ctx"], st["ses"], st.get("cita"), st["entrada"]
    if e["tipo"] == "boton":
        ctx.tr("codigo", "Router", f"Botón «{e.get('label') or e['id']}» → acción directa, sin IA")
        return {"ruta": "accion"}
    if e["tipo"] == "foto":
        ctx.tr("codigo", "Router", "Foto → revisor de fotos")
        return {"ruta": "revisor_fotos"}
    if e["tipo"] == "ubicacion":
        ctx.tr("codigo", "Router", "Ubicación compartida → agendamiento")
        return {"ruta": "agendamiento", "intencion": "ubicacion"}

    texto = e["texto"]
    if ses.con_asesor:
        ctx.tr("codigo", "Router", "El caso está con un asesor: el mensaje va a la bandeja")
        return {"ruta": "asesor", "intencion": "seguir"}
    if ses.esperando == "idioma":
        return {"ruta": "agendamiento", "intencion": "idioma"}

    d = None
    if cita and cita.get("chatOpen"):
        d = decidir(ctx, contexto(ses, texto), "¿Qué quiere el cliente?", INTENCIONES, "Router")
        if not (d.p >= UMBRAL and d.opcion in ESCALA_CHAT):
            ctx.tr("codigo", "Router", "Chat con el técnico abierto → el mensaje se reenvía al técnico")
            return {"ruta": "relevo"}

    if esta_agendada(cita) and ses.esperando not in ESPERAS_CON_CITA:
        if d is None:
            d = decidir(ctx, contexto(ses, texto), "¿Qué quiere el cliente?", INTENCIONES, "Router")
        if d.p < UMBRAL or d.opcion not in PERMITIDAS_AGENDADA:
            ctx.tr("codigo", "Router", "Agendamiento completo: fuera de las opciones → respuesta fija, sin LLM")
            return {"ruta": "agendada"}
        ruta = {"duda": "consulta", "queja": "asesor", "asesor": "asesor"}.get(d.opcion, "agendamiento")
        ctx.tr("codigo", "Router", f"Agendamiento completo: {d.opcion}")
        return {"ruta": ruta, "intencion": d.opcion}

    if ses.esperando == "medidor":
        return {"ruta": "agendamiento", "intencion": "medidor"}
    if ses.esperando == "direccion":
        d_dir = decidir(ctx, contexto(ses, texto), "¿Qué responde el cliente sobre la dirección que se le mostró en el mapa?",
                        {"confirma": "Confirma que su casa está en ese punto",
                         "corrige": "Dice que no es ahí, que está en otro lugar, o da otra dirección o referencia",
                         "otro": "Otra cosa"}, "Router")
        if d_dir.p >= UMBRAL and d_dir.opcion == "confirma":
            return {"ruta": "agendamiento", "intencion": "direccion_ok"}
        if d_dir.p >= UMBRAL and d_dir.opcion == "corrige":
            return {"ruta": "agendamiento", "intencion": "corregir_direccion"}

    if d is None:
        d = decidir(ctx, contexto(ses, texto), "¿Qué quiere el cliente?", INTENCIONES, "Router")
    if ses.esperando == "direccion_ref" and d.opcion not in ("duda", "queja", "asesor", "cancelar"):
        ctx.tr("codigo", "Router", "Se le pidió una referencia: el texto se guarda como referencia")
        return {"ruta": "agendamiento", "intencion": "referencia"}
    if d.p < UMBRAL or d.opcion == "otro":
        if ses.esperando == "franja" and d.opcion != "otro":
            return {"ruta": "agendamiento", "intencion": "reprogramar"}
        destino = "respaldo" if ctx.llm is not None else "aclarar"
        ctx.tr("codigo", "Router", f"Seguridad {d.p:.2f} < {UMBRAL} → "
               + ("respaldo conversacional (LLM)" if destino == "respaldo" else "pregunta con botones"))
        return {"ruta": destino}
    ruta = {"duda": "consulta", "queja": "asesor", "asesor": "asesor"}.get(d.opcion, "agendamiento")
    return {"ruta": ruta, "intencion": d.opcion}


# ------------------------------------------------------------------ nodos
def accion(st: Estado) -> Estado:
    ctx, ses = st["ctx"], st["ses"]
    tipo, _, valor = st["entrada"]["id"].partition(":")
    try:
        if tipo == "idi" and valor in IDIOMAS:
            _fijar_idioma(ctx, ses, valor)
        elif tipo == "dir" and valor == "ok":
            _direccion_ok(ctx, ses)
        elif tipo == "dir" and valor == "no":
            _no_es_ahi(ctx, ses)
        elif tipo == "dir" and valor == "pin":
            ses.esperando = "direccion_ref"
            enviar(ctx, ses, "Compártenos tu ubicación desde WhatsApp: clip → Ubicación → Enviar tu ubicación "
                             "actual. Si no puedes, escríbeme una referencia para llegar.")
        elif tipo == "med":
            _fijar_medidor(ctx, ses, valor)
        elif tipo == "fr":
            _elegir_franja(ctx, ses, valor)
        elif tipo == "menu" and valor == "horario":
            ofrecer_franjas(ctx, ses)
        elif tipo == "menu" and valor == "otro_dia":
            _, _, habiles = fr.ventana_de_plazo(ctx.ahora())
            ses.esperando = "franja"
            enviar(ctx, ses, "Escríbeme el día u hora que prefieres. Solo puedo ofrecerte estos días: "
                             + ", ".join(fr.fecha_larga(d) for d in habiles) + ".")
        elif tipo == "menu" and valor == "pregunta":
            enviar(ctx, ses, "Claro, escríbeme tu pregunta.")
        elif tipo == "conf" and valor == "si":
            cita = cita_actual(ctx, ses)
            if cita is not None and cita.get("visitDate"):
                enviar(ctx, ses, f"¡Perfecto! {estado_texto(cita)}")
            else:
                ofrecer_franjas(ctx, ses)
        elif tipo == "cancel" and valor == "pedir":
            _pedir_cancelacion(ctx, ses)
        elif tipo == "cancel":
            _cancelar(ctx, ses, valor == "si")
        elif tipo == "rec" and valor == "reprogramar":
            ofrecer_franjas(ctx, ses)
        elif tipo == "rec" and valor == "tarde":
            _llegare_tarde(ctx, ses, cita_actual(ctx, ses))
        elif tipo == "tarde":
            ses.esperando = None
            if valor == "si":
                ofrecer_franjas(ctx, ses)
            else:
                enviar(ctx, ses, "Perfecto, te esperamos en tu horario.")
        elif tipo == "casa":
            _estoy_en_casa(ctx, ses, cita_actual(ctx, ses))
        elif tipo == "adel":
            _adelantar(ctx, ses, valor == "si")
        elif tipo == "asesor":
            a_asesor(ctx, ses, "Pidió hablar con una persona")
            enviar(ctx, ses, "Te paso con un asesor de Pluz. Te escribirá por este mismo chat.")
        else:
            ctx.tr("codigo", "Router", f"Botón desconocido «{st['entrada']['id']}»")
    except ReglaNegocio as e:
        ctx.tr("codigo", "Servicio de citas", f"Rechazado por el backend: {e.mensaje}")
        enviar(ctx, ses, "No pude hacer ese cambio en este momento. Te muestro los horarios.")
        ofrecer_franjas(ctx, ses)
    return {}


def agendamiento(st: Estado) -> Estado:
    ctx, ses, e = st["ctx"], st["ses"], st["entrada"]
    i = st.get("intencion")
    texto = e.get("texto", "")
    ctx.tr("codigo", "Agente de Agendamiento", f"Intención: {i}")

    if i == "idioma":
        codigo = idioma_de_texto(texto)
        if codigo is None:
            ctx.tr("codigo", "Solicitud", "El cliente escribió sin elegir idioma: se toma español")
            codigo = "ESPANOL"
        _fijar_idioma(ctx, ses, codigo)
    elif i == "medidor":
        d = decidir(ctx, texto, "¿Dónde estará el medidor del cliente?",
                    {"afuera": "Afuera, en la fachada", "adentro": "Adentro del predio", "nose": "No sabe"},
                    "Agendamiento")
        if d.p >= UMBRAL:
            _fijar_medidor(ctx, ses, d.opcion)
        else:
            enviar(ctx, ses, "Perdona, ¿me confirmas con un toque?",
                   [B("Afuera", "med:afuera"), B("Adentro", "med:adentro"), B("No sé", "med:nose")])
    elif i == "direccion_ok":
        _direccion_ok(ctx, ses)
    elif i == "corregir_direccion":
        _no_es_ahi(ctx, ses)
    elif i == "ubicacion":
        _guardar_ubicacion(ctx, ses, e["lat"], e["lon"])
    elif i == "referencia":
        _guardar_referencia(ctx, ses, texto)
    elif i == "reprogramar":
        ofrecer_franjas(ctx, ses, texto_cliente=texto)
    elif i == "confirmar":
        cita = cita_actual(ctx, ses)
        if cita is not None and cita.get("visitDate"):
            enviar(ctx, ses, f"¡Perfecto! {estado_texto(cita)}")
        else:
            ofrecer_franjas(ctx, ses)
    elif i == "llego_tarde":
        cita = cita_actual(ctx, ses)
        if cita is not None and cita.get("visitDate"):
            _llegare_tarde(ctx, ses, cita, texto or "Llegaré más tarde")
        else:
            ofrecer_franjas(ctx, ses, texto_cliente=texto, intro="Si prefieres, podemos mover tu visita:")
    elif i == "cancelar":
        _pedir_cancelacion(ctx, ses)
    return {}


class _Redaccion(BaseModel):
    respuesta: str = Field(description="Respuesta breve en español sencillo, máximo 3 frases")


def consulta(st: Estado) -> Estado:
    ctx, ses = st["ctx"], st["ses"]
    texto = st["entrada"]["texto"]
    d = decidir(ctx, texto, "¿Sobre qué es la pregunta del cliente?",
                {"estado_cita": "Estado, fecha u hora de su visita",
                 "preparacion": "Cómo preparar el predio: medidor, tablero, cable, murete, fotos o plazos",
                 "presupuesto_o_rechazo": "Presupuesto, precios, cobros o rechazos",
                 "otro": "Otra cosa"}, "Agente de Consulta")
    if esta_agendada(st.get("cita")) and not (d.p >= UMBRAL and d.opcion == "estado_cita"):
        ctx.tr("codigo", "Agente de Consulta", "Agendamiento completo: solo se consulta la cita")
        return agendada(st)
    if d.p < UMBRAL or d.opcion in ("presupuesto_o_rechazo", "otro"):
        a_asesor(ctx, ses, f"Consulta fuera de alcance ({d.opcion})")
        enviar(ctx, ses, "Esa consulta la revisa un asesor de Pluz. Ya le pasé tu caso con el resumen de esta "
                         "conversación y te escribirá por este mismo chat.")
        return {}
    if d.opcion == "estado_cita":
        cita = st.get("cita")
        ctx.tr("codigo", "Agente de Consulta", "estado_cita (dato de la API)")
        if cita is None:
            enviar(ctx, ses, "Todavía no tienes una visita agendada. ¿Quieres elegir un horario?",
                   [B("Ver horarios", "menu:horario")])
        else:
            enviar(ctx, ses, estado_texto(cita))
        return {}

    hallado = buscar(texto)
    if not hallado:
        a_asesor(ctx, ses, "Sin fuente en la guía")
        enviar(ctx, ses, "No tengo ese dato en la guía. Te paso con un asesor.")
        return {}
    _, sec = hallado
    ctx.tr("codigo", "Agente de Consulta", f"buscar_guia → sección «{sec['titulo']}»")
    respuesta = sec["texto"]
    if ctx.llm is not None:
        try:
            r = ctx.llm.with_structured_output(_Redaccion).invoke(
                "Responde al cliente usando SOLO la información de la fuente. Si la fuente no responde, "
                f"dilo.\nFUENTE ({sec['titulo']}): {sec['texto']}\nESTADO DE SU CITA: "
                f"{estado_texto(st.get('cita'))}\nPREGUNTA: {texto}")
            msg = (r.respuesta or "").strip()
            if re.search(r"\d", msg):
                ctx.tr("codigo", "Guardarraíl", "La redacción del LLM traía números: se usa el texto de la guía")
            else:
                respuesta = msg
                ctx.tr("llm", "LLM redacta", "Respuesta redactada con la sección de la guía")
                p = si_no(ctx, f"FUENTE: {sec['texto']}\nRESPUESTA: {respuesta}",
                          "¿Cada dato de la RESPUESTA aparece en la FUENTE?", "Verificador → decisor")
                if p < UMBRAL:
                    respuesta = sec["texto"]
                    ctx.tr("codigo", "Verificador", "Sin respaldo suficiente: se envía el texto de la guía tal cual")
        except Exception as ex:
            ctx.tr("llm", "LLM redacta", f"Falló ({type(ex).__name__}); se envía el texto de la guía")
    enviar(ctx, ses, f"{respuesta}\n(Guía: {sec['titulo']})")
    return {}


class _Foto(BaseModel):
    sirve: bool = Field(description="True si la foto es nítida, con luz de día y muestra la fachada de frente")
    motivo: str = Field(description="Si no sirve, una indicación breve y concreta para repetirla, sin números")


def candidatos_vision(ctx: Contexto) -> list:
    """La cadena de modelos de visión. Sin cadena armada, el principal y su respaldo con la clave 1."""
    if ctx.vision_candidatos:
        return ctx.vision_candidatos
    return [vis.Candidato(m, vis_nombre(m), 1) for m in (ctx.vision, ctx.vision_respaldo) if m is not None]


def vis_nombre(modelo: Any) -> str:
    for attr in ("model", "model_name"):
        v = getattr(modelo, attr, None)
        if isinstance(v, str) and v:
            return v
    return type(modelo).__name__


def revisor_fotos(st: Estado) -> Estado:
    """Solo se pide la foto de la FACHADA: toda foto que llega se registra como FACHADA."""
    ctx, ses, e = st["ctx"], st["ses"], st["entrada"]
    cita = cita_actual(ctx, ses)
    if cita is None:
        enviar(ctx, ses, "Primero agendemos tu visita. Luego puedes enviarnos la foto.")
        return {}
    if fachada_aceptada(cita):
        if ses.esperando == "foto_fachada":
            ses.esperando = None
        enviar(ctx, ses, FOTO_REPETIDA)
        return {}
    sirve, motivo = True, ""
    if e.get("calidad") == "oscura":                               # foto simulada en la demo
        sirve, motivo = False, "se ve oscura y no se distingue la fachada"
    revisada = False
    candidatos = candidatos_vision(ctx)
    if e.get("imagen_b64") and candidatos:
        try:
            r, modelo = vis.invocar(candidatos, [{
                "role": "user", "content": [
                    {"type": "text", "text": "¿Esta foto muestra la fachada de una casa, de frente, nítida y con luz "
                                             "de día? Sirve para que el técnico ubique la casa."},
                    {"type": "image_url", "image_url": {"url": f"data:image/jpeg;base64,{e['imagen_b64']}"}}]}],
                _Foto, timeout_intento=config.VISION_TIMEOUT_INTENTO, limite=config.VISION_LIMITE_TOTAL,
                traza=lambda d: ctx.tr("llm", "Revisor de fotos", f"Falló: {d}"))
            sirve, motivo = r.sirve, r.motivo
            revisada = True
            ctx.tr("llm", "Revisor de fotos (visión)", f"{modelo} · sirve={sirve} · {motivo}")
        except Exception as ex:
            vis.log.warning("Revisor de fotos: sin respuesta del modelo de visión (%s); la foto queda para "
                            "revisión manual", ex)
            ctx.tr("llm", "Revisor de fotos", f"Visión no disponible ({ex}); queda para revisión manual")
            revisada = False
    elif e.get("calidad") is not None:
        revisada = True
        ctx.tr("codigo", "Revisor de fotos", f"Foto simulada «{e['calidad']}» (sin modelo de visión)")
    if revisada:
        nota = None if sirve else motivo_limpio(motivo)
        ctx.api.register_photo(cita["id"], "FACHADA", "REVISADA_IA" if sirve else "RECHAZADA_IA", nota=nota)
    if not revisada:
        enviar(ctx, ses, "Recibimos tu foto. El técnico la revisará antes de la visita.")
    elif sirve:
        ses.esperando = None
        enviar(ctx, ses, AGENDAMIENTO_COMPLETO)
    else:
        ses.esperando = "foto_fachada"
        enviar(ctx, ses, texto_foto_rechazada(motivo))
    return {}


def agendada(st: Estado) -> Estado:
    """Respuesta fija con la cita agendada: fecha y franja de la API y tres botones. Sin LLM."""
    ctx, ses, cita = st["ctx"], st["ses"], st.get("cita")
    if not esta_agendada(cita):
        return aclarar(st)
    enviar(ctx, ses, texto_agendada(cita), botones_agendada())
    return {}


def relevo(st: Estado) -> Estado:
    ctx, ses, cita = st["ctx"], st["ses"], st["cita"]
    try:
        ctx.api.customer_message(cita["id"], st["entrada"]["texto"])
    except ReglaNegocio as e:
        ctx.tr("codigo", "Relevo", f"El backend no aceptó el mensaje: {e.mensaje}")
        enviar(ctx, ses, "No pude enviar tu mensaje al técnico. Intenta de nuevo en un momento.")
        return {}
    ctx.tr("codigo", "Relevo", f"Mensaje enviado a {cita.get('technicianName') or 'el técnico'}")
    enviar(ctx, ses, _con_punto(f"Se lo pasé a {cita.get('technicianName') or 'tu técnico'}"))
    return {}


def asesor(st: Estado) -> Estado:
    ctx, ses = st["ctx"], st["ses"]
    if st.get("intencion") == "seguir":
        ctx.tr("codigo", "Bandeja del asesor", f"Mensaje nuevo de {ses.telefono}")
        return {}
    a_asesor(ctx, ses, "Queja o pidió una persona")
    enviar(ctx, ses, "Lamento la molestia. Te paso con un asesor de Pluz, que te escribirá por este mismo chat.")
    return {}


def aclarar(st: Estado) -> Estado:
    """Sin LLM: se vuelve a preguntar lo pendiente, con botones."""
    ctx, ses = st["ctx"], st["ses"]
    if ses.esperando:
        texto = f"Perdona, no te entendí bien. Te pregunto de nuevo: {PREGUNTAS.get(ses.esperando, '')}."
        if ses.esperando in ("direccion", "direccion_ref"):
            texto = ("Perdona, no te entendí bien. ¿Tu casa está en el punto del mapa? Si no, envíame tu "
                     "ubicación o escríbeme una referencia.")
        enviar(ctx, ses, texto, botones_contexto(ses))
    else:
        enviar(ctx, ses, "No estoy seguro de haberte entendido. ¿Qué necesitas?", botones_contexto(ses))
    return {}


ACCIONES = {
    "confirmar_direccion": "El cliente confirma que su casa está en el punto del mapa",
    "pedir_ubicacion": "La dirección no es correcta y aún no dio una referencia: pedir ubicación o referencia",
    "guardar_referencia": "El cliente dio una referencia escrita para llegar a su casa",
    "ofrecer_horarios": "Quiere elegir o cambiar horario (el sistema mostrará los horarios reales)",
    "confirmar_cita": "Confirma o acepta su horario actual",
    "responder_duda": "Hace una pregunta sobre su visita o cómo prepararse",
    "cancelar": "Quiere cancelar la visita",
    "pasar_a_asesor": "Se queja, está molesto, pide una persona, o no puedes ayudarle",
    "solo_responder": "Solo hace falta responder o repreguntar, sin cambiar nada",
}


class _Respaldo(BaseModel):
    accion: Literal[tuple(ACCIONES)]
    mensaje: str = Field(description="Mensaje breve y amable en español sencillo para el cliente. "
                                     "Sin fechas, horas, precios ni números.")


def respaldo(st: Estado) -> Estado:
    """Cuando el decisor duda, un LLM lee la conversación y elige una acción permitida.

    El LLM puede conversar, pero no decide la agenda: los horarios siguen saliendo del código,
    y si su mensaje trae números (horas, fechas, precios) se reemplaza por una plantilla.
    """
    ctx, ses = st["ctx"], st["ses"]
    texto = st["entrada"].get("texto", "")
    historial = "\n".join(f"{'Cliente' if m['de'] == 'cliente' else 'Asistente'}: {m['texto'][:200]}"
                          for m in ses.historial[-6:])
    acciones = "\n".join(f"- {k}: {v}" for k, v in ACCIONES.items())
    prompt = ("Eres el asistente virtual de WhatsApp de Pluz que coordina visitas técnicas de nueva conexión "
              "eléctrica en Lima. Hablas en español peruano sencillo y cordial. Nunca inventes fechas, horas, "
              "precios ni datos: los horarios los muestra el sistema. Si no puedes resolver algo, pasa a un asesor.\n"
              f"Estado de la cita: {estado_texto(st.get('cita'))}\n"
              f"Pregunta pendiente: {PREGUNTAS.get(ses.esperando, 'ninguna')}\n"
              f"Conversación reciente:\n{historial}\n\n"
              f"Acciones permitidas:\n{acciones}\n\n"
              "Elige UNA acción y escribe el mensaje para el cliente.")
    try:
        r: _Respaldo = ctx.llm.with_structured_output(_Respaldo).invoke(prompt)
    except Exception as ex:
        ctx.tr("llm", "Respaldo conversacional", f"Falló ({type(ex).__name__}); se pregunta con botones")
        return aclarar(st)
    ctx.tr("llm", "Respaldo conversacional (LLM)", f"Acción elegida: {r.accion}")
    msg = (r.mensaje or "").strip()
    if re.search(r"\d", msg):
        ctx.tr("codigo", "Guardarraíl", "El mensaje del LLM traía números: se usa la plantilla")
        msg = ""

    if r.accion == "confirmar_direccion":
        _direccion_ok(ctx, ses)
    elif r.accion == "pedir_ubicacion":
        ses.esperando = "direccion_ref"
        enviar(ctx, ses, msg or "Entiendo. Compártenos tu ubicación desde WhatsApp (clip → Ubicación) o "
                                "escríbeme una referencia para llegar.", [B("Enviar mi ubicación", "dir:pin")])
    elif r.accion == "guardar_referencia":
        _guardar_referencia(ctx, ses, texto)
    elif r.accion == "ofrecer_horarios":
        if msg:
            enviar(ctx, ses, msg)
        ofrecer_franjas(ctx, ses, texto_cliente=texto)
    elif r.accion == "confirmar_cita":
        cita = st.get("cita")
        if cita is not None and cita.get("visitDate"):
            enviar(ctx, ses, f"¡Perfecto! {estado_texto(cita)}")
        else:
            ofrecer_franjas(ctx, ses)
    elif r.accion == "responder_duda":
        return consulta(st)
    elif r.accion == "cancelar":
        _pedir_cancelacion(ctx, ses)
    elif r.accion == "pasar_a_asesor":
        a_asesor(ctx, ses, "El respaldo conversacional lo derivó")
        enviar(ctx, ses, msg or "Te paso con un asesor de Pluz, que te escribirá por este mismo chat.")
    else:
        enviar(ctx, ses, msg or "¿Me cuentas un poco más?", botones_contexto(ses))
    return {}


# ------------------------------------------------------------------ grafo
def construir():
    g = StateGraph(Estado)
    nodos = [("router", router), ("accion", accion), ("agendamiento", agendamiento),
             ("consulta", consulta), ("revisor_fotos", revisor_fotos), ("relevo", relevo),
             ("asesor", asesor), ("aclarar", aclarar), ("respaldo", respaldo), ("agendada", agendada)]
    for nombre, fn in nodos:
        g.add_node(nombre, fn)
    g.add_edge(START, "router")
    g.add_conditional_edges("router", lambda st: st["ruta"],
                            ["accion", "agendamiento", "consulta", "revisor_fotos", "relevo", "asesor",
                             "aclarar", "respaldo", "agendada"])
    for nombre, _ in nodos[1:]:
        g.add_edge(nombre, END)
    return g.compile()


GRAFO = construir()


# ------------------------------------------------------------------ entrada de mensajes
def _procesar(ctx: Contexto, ses: Sesion, entrada: dict) -> None:
    if entrada["tipo"] == "texto":
        ctx.sesiones.agregar(ses, "cliente", entrada["texto"], hora=ctx.ahora().isoformat(timespec="minutes"))
    elif entrada["tipo"] == "boton":
        ctx.sesiones.agregar(ses, "cliente", entrada.get("label") or entrada["id"],
                    hora=ctx.ahora().isoformat(timespec="minutes"))
    elif entrada["tipo"] == "foto":
        ctx.sesiones.agregar(ses, "cliente", "[foto]", hora=ctx.ahora().isoformat(timespec="minutes"))
    elif entrada["tipo"] == "ubicacion":
        ctx.sesiones.agregar(ses, "cliente", "[ubicación compartida]", hora=ctx.ahora().isoformat(timespec="minutes"))
    cita = cita_actual(ctx, ses)
    GRAFO.invoke({"ctx": ctx, "ses": ses, "cita": cita, "entrada": entrada})


def _turno(ctx: Contexto, ses: Sesion, entrada: dict) -> Contexto:
    try:
        _procesar(ctx, ses, entrada)
    except (ErrorBackend, ReglaNegocio) as e:
        ctx.tr("codigo", "Servicio de citas", f"No se pudo leer o cambiar la cita: {e}")
        enviar(ctx, ses, "Tenemos un problema con el sistema de citas. Intenta de nuevo en unos minutos.")
    finally:
        ctx.sesiones.guardar(ses)
    return ctx


def turno(ctx: Contexto, ses: Sesion, entrada: dict) -> Contexto:
    """Un mensaje de un cliente que ya tiene sesión. Devuelve el contexto con respuestas y traza."""
    return _turno(dataclasses.replace(ctx, traza=[], respuestas=[]), ses, entrada)


def recuperar_por_telefono(ctx: Contexto, telefono: str) -> Sesion | None:
    """Cliente que escribe sin sesión: si tiene una cita abierta en el backend, se reconstruye la sesión."""
    try:
        citas = ctx.api.by_phone(telefono)
    except (ReglaNegocio, ErrorBackend) as e:
        ctx.tr("codigo", "Servicio de citas", f"No se pudo buscar por teléfono: {e}")
        return None
    if not citas:
        return None
    c = citas[0]
    cliente, direccion = c.get("customer") or {}, c.get("address") or {}
    ses = Sesion(telefono=telefono, nombre=cliente.get("fullName") or "", distrito=direccion.get("district") or "",
                 zona=direccion.get("zone") or "", calle=direccion.get("street") or "",
                 referencia=direccion.get("reference"), latitud=direccion.get("latitude"),
                 longitud=direccion.get("longitude"), direccion_confirmada=True, cita_id=c["id"],
                 idioma=cliente.get("language"))
    ctx.tr("codigo", "Servicio de citas", f"Cliente sin sesión: cita {c['id']} recuperada por teléfono")
    ctx.sesiones.guardar(ses)
    return ses


def atender(ctx: Contexto, telefono: str, entrada: dict) -> Contexto | None:
    """Entrada de WhatsApp por teléfono. None si no hay sesión ni cita para ese número."""
    ctx = dataclasses.replace(ctx, traza=[], respuestas=[])
    ses = ctx.sesiones.obtener(telefono) or recuperar_por_telefono(ctx, telefono)
    if ses is None:
        return None
    return _turno(ctx, ses, entrada)


def iniciar_solicitud(ctx: Contexto, datos: dict) -> tuple[Sesion, Contexto]:
    """Ronda 1: la solicitud llega del sitio web. Valida teléfono y zona, abre la sesión y saluda."""
    ctx = dataclasses.replace(ctx, traza=[], respuestas=[])
    telefono = fr.telefono_valido(datos.get("customerPhone"))
    if telefono is None:
        ctx.tr("codigo", "Solicitud", "Teléfono inválido: no se envía nada")
        raise TelefonoInvalido()
    zona = datos.get("zone") or fr.zona_de(datos.get("district", ""))
    if not zona:
        raise DatosInvalidos("No atendemos ese distrito todavía. Indícanos la zona.")
    ses = Sesion(telefono=telefono, nombre=datos["customerName"], distrito=datos.get("district") or "",
                 zona=zona, calle=datos["street"], referencia=datos.get("reference"),
                 latitud=datos["latitude"], longitud=datos["longitude"], esperando="idioma")
    ctx.tr("codigo", "Solicitud", f"Sesión abierta para {telefono} en {zona}")
    enviar(ctx, ses, f"Hola {primer_nombre(ses)}, soy el asistente de Pluz. Te ayudo a agendar tu visita técnica "
                     "para la conexión de luz.\n¿En qué idioma prefieres que te atendamos?", botones_idioma())
    ctx.sesiones.guardar(ses)
    return ses, ctx


def ronda_recordatorio(ctx: Contexto) -> list[str]:
    """Reenvía la pregunta pendiente a quien no respondió."""
    ctx = dataclasses.replace(ctx, traza=[], respuestas=[])
    afectados = []
    for ses in ctx.sesiones.todas():
        if not ses.esperando or not ses.sin_respuesta():
            continue
        ses.rondas += 1
        if ses.esperando == "foto_fachada":
            enviar(ctx, ses, f"Hola {primer_nombre(ses)}, recuerda enviarnos una foto de la fachada de tu casa, "
                             "de día y de frente.")
        else:
            enviar(ctx, ses, f"Hola {primer_nombre(ses)}, ¿me ayudas con esto? Te pregunto: "
                             f"{PREGUNTAS.get(ses.esperando, 'si quieres seguir')}.", botones_contexto(ses))
        ctx.sesiones.guardar(ses)
        afectados.append(ses.telefono)
    return afectados


def ronda_sin_contacto(ctx: Contexto) -> list[str]:
    """Crea la cita sin fecha (PENDIENTE) para quien nunca eligió horario y la marca como no contactada."""
    ctx = dataclasses.replace(ctx, traza=[], respuestas=[])
    afectados = []
    for ses in ctx.sesiones.todas():
        if ses.cita_id is not None or not ses.ofrecidas or not ses.sin_respuesta():
            continue
        ofrecidas = "; ".join(fr.franja_larga(*fr.de_slot(s)) for s in ses.ofrecidas)
        c = ctx.api.schedule(_payload_cita(ses))
        ctx.api.mark_not_contacted(c["id"], ofrecidas)
        ses.cita_id = c["id"]
        ses.ofrecidas = []
        ses.esperando = None
        enviar(ctx, ses, f"Hola {primer_nombre(ses)}, seguimos esperando tu respuesta para coordinar tu visita. "
                         "Escríbenos cuando quieras.", [B("Ver horarios", "menu:horario")])
        ctx.sesiones.guardar(ses)
        afectados.append(ses.telefono)
    return afectados


def _citas_agendadas(ctx: Contexto, telefono: str | None):
    """(sesión, cita) de cada sesión con cita CONFIRMADO o REPROGRAMADO, leída del backend."""
    for ses in ctx.sesiones.todas():
        if (telefono and ses.telefono != telefono) or ses.cita_id is None:
            continue
        try:
            cita = ctx.api.get(ses.cita_id)
        except (ReglaNegocio, ErrorBackend) as e:
            ctx.tr("codigo", "Servicio de citas", f"No se pudo leer la cita de {ses.telefono}: {e}")
            continue
        if esta_agendada(cita):
            yield ses, cita


def ronda_dia_antes(ctx: Contexto, telefono: str | None = None) -> list[str]:
    """Recordatorio el día hábil anterior. Con teléfono se envía a esa cita sin mirar la fecha (demo)."""
    ctx = dataclasses.replace(ctx, traza=[], respuestas=[])
    manana = fr.siguiente_habil(ctx.ahora().date())
    afectados = []
    for ses, cita in _citas_agendadas(ctx, telefono):
        if telefono is None and date.fromisoformat(cita["visitDate"]) != manana:
            continue
        fecha, franja = fecha_y_franja(cita)
        enviar(ctx, ses, _con_punto(f"Hola {primer_nombre(ses)}, tu visita sigue confirmada: {fecha}, de {franja}")
               + " Si necesitas un cambio, escríbeme.",
               [B("Quiero reprogramar", "rec:reprogramar"), B("Llegaré más tarde", "rec:tarde")])
        ctx.sesiones.guardar(ses)
        afectados.append(ses.telefono)
    return afectados


def ronda_dia_visita(ctx: Contexto, telefono: str | None = None) -> list[str]:
    """Aviso el día de la visita. Si falta la foto de la fachada (según GET appointment), se recuerda."""
    ctx = dataclasses.replace(ctx, traza=[], respuestas=[])
    hoy = ctx.ahora().date()
    afectados = []
    for ses, cita in _citas_agendadas(ctx, telefono):
        if telefono is None and date.fromisoformat(cita["visitDate"]) != hoy:
            continue
        _, franja = fecha_y_franja(cita)
        falta = "" if fachada_aceptada(cita) else "Falta la foto de la fachada. "
        enviar(ctx, ses, _con_punto(f"Hoy es tu visita, de {franja}") + f" {falta}Te escribiremos cuando el técnico "
                                                                         "esté en camino.")
        ctx.sesiones.guardar(ses)
        afectados.append(ses.telefono)
    return afectados


DEMO_DURACION_H = 2
DEMO_ULTIMO_INICIO = 21                     # la ventana nunca pasa de las 23:00


def ventana_demo_hoy(ahora: datetime) -> tuple[int, int]:
    """Desde la hora en punto siguiente, dos horas. Tarde en la noche: 21:00–23:00."""
    inicio = min(ahora.hour + 1, DEMO_ULTIMO_INICIO)
    return inicio, inicio + DEMO_DURACION_H


def demo_visita_hoy(ctx: Contexto, telefono: str) -> dict | None:
    """Solo para la demo: mueve la cita abierta de ese teléfono a hoy (PATCH /reschedule) y manda la ronda
    visit-day. None si el teléfono no tiene cita abierta. Los rechazos del backend salen como ReglaNegocio."""
    citas = ctx.api.by_phone(telefono)
    if not citas:
        return None
    cita_id = citas[0]["id"]
    ses = ctx.sesiones.obtener(telefono) or recuperar_por_telefono(ctx, telefono)
    if ses is not None and ses.cita_id != cita_id:
        ses.cita_id = cita_id
        ctx.sesiones.guardar(ses)
    hoy = ctx.ahora().date()
    inicio, fin = ventana_demo_hoy(ctx.ahora())
    ctx.api.reschedule(cita_id, hoy, inicio, fin)
    ronda_dia_visita(ctx, telefono)
    return {"ok": True, "appointmentId": cita_id, "visitDate": hoy.isoformat(),
            "window": f"{inicio:02d}:00-{fin:02d}:00"}


RE_EN_CAMINO = re.compile(r"viene en camino", re.IGNORECASE)
RE_TECNICO = re.compile(r"^\s*(.+?)\s+viene en camino", re.IGNORECASE)
RE_CODIGO = re.compile(r"(?<!\d)(\d{4})(?!\d)")


def registrar_saliente(ctx: Contexto, telefono: str, texto: str, origen: str = "pluz", tipo: str | None = None,
                       datos: dict | None = None, cita_id: int | None = None) -> bool:
    """Mensaje que el backend envía al cliente (técnico asignado, en camino, chat del técnico...).
    Entra al historial de la sesión con su tipo (kind) y sus datos.

    Si no viene el tipo, se detecta «viene en camino» y el código de cuatro dígitos en el texto, que sale de la
    plantilla del backend (nunca del LLM). El aviso «en camino» lleva el botón «Estoy en casa»."""
    # No llama al backend (nos está esperando). Sin sesión, el mensaje no se guarda.
    ses = ctx.sesiones.obtener(telefono)
    if ses is None:
        ctx.tr("codigo", "Saliente", f"Sin sesión para {telefono}: el mensaje no se guarda")
        return False
    datos = dict(datos or {})
    if tipo is None and RE_EN_CAMINO.search(texto):
        tipo = "ON_THE_WAY"
    botones: list[dict] = []
    if tipo == "ON_THE_WAY":
        if (m := RE_CODIGO.search(texto)) and "visitCode" not in datos:
            datos["visitCode"] = m.group(1)
        if (m := RE_TECNICO.search(texto)) and "technicianName" not in datos:
            datos["technicianName"] = m.group(1)
        botones = [B("Estoy en casa", "casa:si")]
    if cita_id is not None:
        datos.setdefault("appointmentId", cita_id)
    de = "tecnico" if origen == "tecnico" else "pluz"
    ctx.sesiones.agregar(ses, de, texto, botones, hora=ctx.ahora().isoformat(timespec="minutes"),
                         tipo=tipo, datos=datos or None)
    ctx.tr("mensaje", "Saliente del backend", f"{de}: {texto}")
    ctx.sesiones.guardar(ses)
    return True
