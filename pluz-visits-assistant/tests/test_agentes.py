"""Grafo de agentes sin red: backend en memoria (PluzApiFake), SQLite temporal, reglas o LLM falso.

Portados de pluz-agentes/tests/test_demo.py (14 de 15: la oferta de cupo no se porta porque el
rellenador de cupos no está en §3) y casos nuevos de la especificación.
"""
from datetime import datetime

import httpx
import pytest

from app import franjas as fr
from app.agentes import (Contexto, TelefonoInvalido, atender, estado_texto, iniciar_solicitud,
                         registrar_saliente, ronda_recordatorio, ronda_sin_contacto, turno)
from app.decisor import DecisorJev, DecisorLLM, DecisorReglas
from app.pluz_api import ReglaNegocio
from app.pluz_api_fake import PluzApiFake
from app.sesiones import Sesiones

TEL = "987000001"
AHORA = datetime(2026, 12, 1, 10, 0)            # martes 1 de diciembre de 2026, 10:00
DATOS = {"customerName": "Ana Prueba", "customerPhone": "987 000 001", "street": "Av. Ficticia 100, Comas",
         "district": "Comas", "latitude": -11.941, "longitude": -77.053}


class LLMFalso:
    """Imita un modelo: devuelve el esquema pedido con los valores fijos que se le den."""

    def __init__(self, **por_esquema):
        self.por_esquema = por_esquema

    def with_structured_output(self, esquema):
        outer = self

        class R:
            def invoke(self, prompt):
                if esquema.__name__ == "_Respaldo":
                    assert "Acciones permitidas" in prompt and "Conversación reciente" in prompt
                return esquema(**outer.por_esquema[esquema.__name__])
        return R()


@pytest.fixture
def api():
    return PluzApiFake(ahora=lambda: AHORA)


@pytest.fixture
def ctx(tmp_path, api):
    return Contexto(api=api, sesiones=Sesiones(str(tmp_path / "sesiones.db")), decisor=DecisorReglas(),
                    llm=None, vision=None, ahora=lambda: AHORA)


def solicitar(c, datos=DATOS, idioma="ESPANOL"):
    """Solicitud nueva y elección de idioma: queda la pregunta de la dirección."""
    _, c = iniciar_solicitud(c, datos)
    return atender(c, datos.get("customerPhone", TEL).replace(" ", ""), {"tipo": "boton", "id": f"idi:{idioma}"})


def boton(c, id_, label=""):
    return atender(c, TEL, {"tipo": "boton", "id": id_, "label": label or id_})


def texto(c, t, tel=TEL):
    return atender(c, tel, {"tipo": "texto", "texto": t})


def ultimo(c):
    return c.respuestas[-1]


def ids(c):
    return [b["id"] for b in ultimo(c)["buttons"]]


def primera_franja(c):
    return next(i for i in ids(c) if i.startswith("fr:"))


def con_cita(ctx):
    """Solicitud completa hasta crear la cita (dirección, medidor adentro, primer horario)."""
    c = solicitar(ctx)
    c = boton(c, "dir:ok")
    c = boton(c, "med:adentro")
    c = boton(c, primera_franja(c))
    return c, ctx.sesiones.obtener(TEL).cita_id


# ------------------------------------------------------------------ camino feliz y horarios
def test_camino_feliz(ctx, api):
    c = solicitar(ctx)
    assert ids(c) == ["dir:ok", "dir:no"]
    c = boton(c, "dir:ok")
    assert ids(c)[0] == "med:afuera"
    c = boton(c, "med:adentro")
    opciones = ids(c)
    assert len(opciones) >= 2 and opciones[0].startswith("fr:") and opciones[-1] == "menu:otro_dia"
    c = boton(c, opciones[0])
    cita_id = ctx.sesiones.obtener(TEL).cita_id
    assert api.get(cita_id)["status"] == "CONFIRMADO"
    assert ultimo(c)["text"] == ("Para que el técnico ubique tu casa, envíanos una foto de la fachada, "
                                 "de día y de frente.")
    assert ctx.sesiones.obtener(TEL).esperando == "foto_fachada"
    c = atender(c, TEL, {"tipo": "foto", "calidad": "oscura"})
    assert ultimo(c)["text"].startswith("La foto no se ve bien: se ve oscura")
    c = atender(c, TEL, {"tipo": "foto", "calidad": "buena"})
    assert ultimo(c)["text"] == "¡Listo! Tu agendamiento está completo. Te recordaremos tu visita un día antes."
    fotos = api.get(cita_id)["photos"]
    assert [(f["type"], f["reviewStatus"]) for f in fotos] == [("FACHADA", "RECHAZADA_IA"),
                                                               ("FACHADA", "REVISADA_IA")]


def test_reprograma_con_texto_libre(ctx, api):
    c, cita_id = con_cita(ctx)
    c = texto(c, "Uy, mañana no voy a poder estar. ¿Se puede el jueves en la tarde?")
    ofrecidas = [i for i in ids(c) if i.startswith("fr:")]
    assert ofrecidas and all("2026-12-03" in i for i in ofrecidas)      # jueves 3 de diciembre
    assert all(int(i[-5:-3]) >= 14 for i in ofrecidas)                    # en la tarde
    c = boton(c, ofrecidas[0])
    assert api.get(cita_id)["status"] == "REPROGRAMADO"


def test_consulta_y_traspaso(ctx):
    c = solicitar(ctx)
    c = texto(c, "Una consulta, ¿qué tablero tengo que comprar y qué cable?")
    assert "Tablero y cableado" in ultimo(c)["text"]
    c = texto(c, "¿Y por qué el presupuesto me sale tan caro?")
    ses = ctx.sesiones.obtener(TEL)
    assert ses.con_asesor and ses.motivo_asesor


def test_telefono_invalido_no_envia_nada(ctx):
    with pytest.raises(TelefonoInvalido):
        iniciar_solicitud(ctx, {**DATOS, "customerPhone": "123456789"})
    assert ctx.sesiones.obtener("123456789") is None
    assert ctx.respuestas == []


def test_mensaje_ambiguo_repregunta_lo_pendiente(ctx):
    c = solicitar(ctx)
    c = boton(c, "dir:ok")
    c = boton(c, "med:afuera")
    c = texto(c, "mmm")
    assert "no te entendí" in ultimo(c)["text"].lower()


def test_no_es_ahi_pide_ubicacion_y_acepta_referencia(ctx):
    c = solicitar(ctx)
    c = boton(c, "dir:no")
    assert ctx.sesiones.obtener(TEL).esperando == "direccion_ref"
    assert ids(c)[0] == "dir:pin"
    c = texto(c, "a la vuelta del mercado, casa verde de dos pisos")
    ses = ctx.sesiones.obtener(TEL)
    assert ses.referencia and "mercado" in ses.referencia
    assert ids(c)[0] == "med:afuera"                  # sigue la conversación: ahora pregunta el medidor
    c = boton(c, "med:adentro")
    assert any(i.startswith("fr:") for i in ids(c))   # y después los horarios


def test_si_es_ahi_confirma_y_pregunta_medidor(ctx):
    c = solicitar(ctx)
    c = texto(c, "si, es ahi")
    assert ctx.sesiones.obtener(TEL).direccion_confirmada
    assert ids(c)[0] == "med:afuera"


def test_horario_que_ya_no_existe_se_rechaza(ctx, api):
    c = solicitar(ctx)
    c = boton(c, "dir:ok")
    c = boton(c, "med:adentro")
    slot = primera_franja(c)
    f, ini, fin = fr.parsear(slot[3:])
    # otros dos clientes llenan la franja (capacidad sintética de PANAMERICANA = 2)
    for i in range(2):
        api.schedule({"customerName": f"Otro {i}", "customerPhone": f"98700010{i}", "street": "x", "zone": "PANAMERICANA",
                      "latitude": -11.9, "longitude": -77.0, "visitDate": f.isoformat(),
                      "windowStart": f"{ini:02d}:00:00", "windowEnd": f"{fin:02d}:00:00"})
    c = boton(c, slot)
    assert "ya no está disponible" in c.respuestas[0]["text"]
    assert ctx.sesiones.obtener(TEL).cita_id is None


def test_horario_fuera_de_la_lista_ofrecida_no_se_acepta(ctx):
    c = solicitar(ctx)
    c = boton(c, "dir:ok")
    c = boton(c, "med:adentro")
    c = boton(c, "fr:2026-12-09_09-11")        # un miércoles que nunca se ofreció
    assert "ya no está en la lista" in c.respuestas[0]["text"]
    assert ctx.sesiones.obtener(TEL).cita_id is None


# ------------------------------------------------------------------ decisor (portados)
def test_adaptador_jev_con_respuesta_simulada():
    def responder(req):
        import json
        body = json.loads(req.content)
        assert body["model"] == "typesafe/jev" and body["questions"]["q"]["type"] == "choice"
        assert "reprogramar" in body["questions"]["q"]["criteria"]
        return httpx.Response(200, json={"answers": {"q": {"type": "choice", "choice": "reprogramar",
                                                             "confidence": 0.94}}})
    j = DecisorJev(DecisorReglas(), api_key="sintetica", url="http://jev.test/v1", model="typesafe/jev",
                   transport=httpx.MockTransport(responder))
    d = j.decidir("mañana no puedo", "¿Qué quiere el cliente?", {"reprogramar": "x", "otro": "y"}, AHORA)
    assert (d.opcion, d.p, d.fuente) == ("reprogramar", 0.94, "jev")


def test_jev_caido_usa_respaldo():
    j = DecisorJev(DecisorReglas(), api_key="sintetica", url="http://jev.test/v1", model="typesafe/jev",
                   transport=httpx.MockTransport(lambda r: httpx.Response(503)))
    d = j.decidir("quiero cancelar", "¿Qué quiere?", {"cancelar": "x", "otro": "y"}, AHORA)
    assert d.opcion == "cancelar" and d.fuente == "reglas"


def test_decisor_llm_con_modelo_simulado():
    class Falso:
        def with_structured_output(self, esquema):
            class R:
                def invoke(self, prompt):
                    assert "Elige exactamente UNA clave" in prompt
                    return esquema(opcion="duda", probabilidad=0.9)
            return R()
    d = DecisorLLM(Falso()).decidir("¿qué cable compro?", "¿Qué quiere?", {"duda": "pregunta", "otro": "otra"},
                                    AHORA)
    assert (d.opcion, d.fuente) == ("duda", "llm")


# ------------------------------------------------------------------ respaldo LLM y guardarraíles
def test_respaldo_llm_conversa_cuando_el_decisor_duda(ctx):
    ctx.llm = LLMFalso(_Respaldo={"accion": "pedir_ubicacion",
                                  "mensaje": "Entiendo, entonces la dirección no es esa. ¿Me compartes tu ubicación?"})
    c = solicitar(ctx)
    c = boton(c, "dir:ok")
    c = boton(c, "med:adentro")
    c = texto(c, "uhm creo que no, bueno no sé")
    assert "no es esa" in ultimo(c)["text"]
    assert ctx.sesiones.obtener(TEL).esperando == "direccion_ref"
    assert any(t["nodo"].startswith("Respaldo conversacional") for t in c.traza)


def test_respaldo_no_puede_inventar_horas(ctx):
    ctx.llm = LLMFalso(_Respaldo={"accion": "solo_responder", "mensaje": "Te visitamos el martes a las 10"})
    c = solicitar(ctx)
    c = boton(c, "dir:ok")
    c = boton(c, "med:adentro")
    c = texto(c, "uhm")
    assert "10" not in ultimo(c)["text"]          # el guardarraíl reemplazó el mensaje


def test_llm_nunca_deja_pasar_digitos_en_la_consulta(ctx):
    ctx.llm = LLMFalso(_Redaccion={"respuesta": "Te visitamos el martes a las 10 con el tablero."},
                       _SiNo={"probabilidad_si": 0.95})
    c = solicitar(ctx)
    c = texto(c, "¿Qué cable compro para mi tablero?")
    assert "10" not in ultimo(c)["text"] and "Tablero y cableado" in ultimo(c)["text"]
    assert any(t["nodo"] == "Guardarraíl" for t in c.traza)


def test_consulta_con_llm_redacta_sin_digitos(ctx):
    ctx.llm = LLMFalso(_Redaccion={"respuesta": "El tablero depende de la potencia que solicitaste."},
                       _SiNo={"probabilidad_si": 0.95})
    c = solicitar(ctx)
    c = texto(c, "¿Qué tablero tengo que comprar?")
    assert ultimo(c)["text"].startswith("El tablero depende de la potencia")


# ------------------------------------------------------------------ chat con el técnico
def test_texto_comun_en_camino_no_va_al_tecnico_pero_cancelar_si(ctx, api):
    c, cita_id = con_cita(ctx)
    api.asignar_tecnico(cita_id, "Luis R.")
    api.abrir_chat(cita_id)
    c = texto(c, "Quiero cancelar")
    assert ids(c)[0] == "cancel:si"
    assert "mensajes_tecnico" not in api._citas[cita_id]


def test_relevo_al_tecnico_con_chat_abierto(ctx, api):
    c, cita_id = con_cita(ctx)
    api.asignar_tecnico(cita_id, "Luis R.")
    api.abrir_chat(cita_id)
    c = texto(c, "No encuentro la casa, estoy frente a la bodega verde")
    assert ultimo(c)["text"] == "Se lo pasé a Luis R."
    assert api._citas[cita_id]["mensajes_tecnico"] == ["No encuentro la casa, estoy frente a la bodega verde"]


def test_mensaje_saliente_del_backend_entra_al_historial(ctx, api):
    c, cita_id = con_cita(ctx)
    api.asignar_tecnico(cita_id, "Luis R.")
    assert registrar_saliente(c, TEL, "Tu visita fue asignada. Te visitará Luis R.")
    assert registrar_saliente(c, TEL, "Luis R. va en camino. Código de visita: cuatro dígitos.", origen="tecnico")
    historial = ctx.sesiones.obtener(TEL).historial
    assert historial[-2]["de"] == "pluz" and "asignada" in historial[-2]["texto"]
    assert historial[-1]["de"] == "tecnico"


def test_saliente_sin_sesion_no_se_guarda(ctx):
    assert registrar_saliente(ctx, "987999999", "hola") is False


# ------------------------------------------------------------------ cancelar, consultas y citas
def test_cancelar_con_confirmacion(ctx, api):
    c, cita_id = con_cita(ctx)
    c = texto(c, "Quiero cancelar mi visita")
    assert ids(c) == ["cancel:si", "cancel:no"]
    assert api.get(cita_id)["status"] == "CONFIRMADO"            # todavía no cancela
    c = boton(c, "cancel:no")
    assert api.get(cita_id)["status"] == "CONFIRMADO"
    c = texto(c, "Quiero cancelar mi visita")
    c = boton(c, "cancel:si")
    assert api.get(cita_id)["status"] == "CANCELADO"


def test_consulta_de_estado_sale_de_la_api(ctx, api):
    c, cita_id = con_cita(ctx)
    api.asignar_tecnico(cita_id, "Luis R.")
    c = texto(c, "¿A qué hora viene mi técnico?")
    assert "confirmada" in ultimo(c)["text"] and "Luis R." in ultimo(c)["text"]
    assert estado_texto(api.get(cita_id)) == ultimo(c)["text"]


def test_cliente_sin_sesion_se_recupera_por_telefono(ctx, api):
    otro = "987000009"
    f = fr.primer_dia_ofrecible(AHORA)
    cita = api.schedule({"customerName": "Rosa Prueba", "customerPhone": otro, "street": "Calle Real 455",
                         "zone": "PANAMERICANA", "latitude": -11.866, "longitude": -77.074,
                         "visitDate": f.isoformat(), "windowStart": "14:00:00", "windowEnd": "16:00:00"})
    assert ctx.sesiones.obtener(otro) is None
    c = atender(ctx, otro, {"tipo": "texto", "texto": "Hola, ¿cuándo viene mi técnico?"})
    ses = ctx.sesiones.obtener(otro)
    assert ses is not None and ses.cita_id == cita["id"] and ses.nombre == "Rosa Prueba"
    assert "confirmada" in ultimo(c)["text"]


def test_telefono_sin_cita_ni_sesion_no_responde(ctx):
    assert atender(ctx, "987999888", {"tipo": "texto", "texto": "hola"}) is None


def test_ubicacion_con_cita_actualiza_la_direccion(ctx, api):
    c, cita_id = con_cita(ctx)
    c = atender(c, TEL, {"tipo": "ubicacion", "lat": -11.9400, "lon": -77.0510})
    assert api._citas[cita_id]["latitud"] == -11.9400
    assert "actualicé tu ubicación" in ultimo(c)["text"]


def test_no_es_ahi_con_cita_envia_referencia_al_backend(ctx, api):
    c, cita_id = con_cita(ctx)
    c = boton(c, "dir:no")
    c = texto(c, "Frente al parque, portón negro")
    assert api._citas[cita_id]["referencia"] == "Frente al parque, portón negro"


def test_reloj_fuera_de_plazo_no_se_ofrece_hoy(ctx):
    tarde = datetime(2026, 12, 1, 18, 0)     # martes 18:00: el plazo empieza el jueves
    ctx2 = Contexto(api=ctx.api, sesiones=ctx.sesiones, decisor=DecisorReglas(), ahora=lambda: tarde)
    c = solicitar(ctx2)
    c = boton(c, "dir:ok")
    c = boton(c, "med:afuera")
    fechas = {i[3:13] for i in ids(c) if i.startswith("fr:")}
    assert fechas and min(fechas) >= "2026-12-03"


# ------------------------------------------------------------------ rondas de la demo
def test_ronda_de_recordatorio_reenvia_la_pregunta(ctx):
    solicitar(ctx)
    afectados = ronda_recordatorio(ctx)
    assert afectados == [TEL]
    assert ctx.sesiones.obtener(TEL).rondas == 1


def test_ronda_sin_contacto_crea_cita_pendiente_no_contactada(ctx, api):
    c = solicitar(ctx)
    c = boton(c, "dir:ok")
    c = boton(c, "med:adentro")                  # ya se ofrecieron horarios y no contestó
    afectados = ronda_sin_contacto(ctx)
    assert afectados == [TEL]
    cita = api.get(ctx.sesiones.obtener(TEL).cita_id)
    assert cita["status"] == "NO_CONTACTADO"
    assert api._citas[cita["id"]]["ofrecidas"]
