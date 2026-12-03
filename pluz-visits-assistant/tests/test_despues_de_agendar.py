"""Fase «después de agendar» y ajustes de inicio. Sin red: PluzApiFake, SQLite temporal y decisor por reglas.

1 idioma al inicio · 2 foto de la fachada · 3 modo «agendamiento completo» · 4 recordatorios ·
5 saliente enriquecido · 6 CORS · 7 horario liberado.
"""
import sqlite3
from datetime import datetime

import pytest
from fastapi.testclient import TestClient

from app import config, main
from app.agentes import (Contexto, atender, iniciar_solicitud, motivo_limpio, registrar_saliente,
                         ronda_dia_antes, ronda_dia_visita)
from app.decisor import DecisorReglas
from app.pluz_api_fake import PluzApiFake
from app.sesiones import Sesiones

AHORA = datetime(2026, 12, 1, 10, 0)            # martes 1 de diciembre de 2026, 10:00
TEL, TEL2 = "987000001", "987000002"
DATOS = {"customerName": "Ana Prueba", "customerPhone": "987000001", "street": "Av. Ficticia 100, Comas",
         "district": "Comas", "latitude": -11.941, "longitude": -77.053}
DATOS2 = {**DATOS, "customerName": "Rosa Prueba", "customerPhone": TEL2, "street": "Calle Ficticia 200"}
COMPLETO = "¡Listo! Tu agendamiento está completo. Te recordaremos tu visita un día antes."


class Espia:
    """LLM que registra si alguien lo llamó (en el modo completo nadie debe hacerlo)."""

    def __init__(self, **por_esquema):
        self.por_esquema = por_esquema
        self.llamadas = []

    def with_structured_output(self, esquema):
        outer = self

        class R:
            def invoke(self, prompt):
                outer.llamadas.append(esquema.__name__)
                return esquema(**outer.por_esquema[esquema.__name__])
        return R()


@pytest.fixture
def api():
    return PluzApiFake(ahora=lambda: AHORA)


@pytest.fixture
def ctx(tmp_path, api):
    return Contexto(api=api, sesiones=Sesiones(str(tmp_path / "s.db")), decisor=DecisorReglas(),
                    llm=None, vision=None, ahora=lambda: AHORA)


def boton(c, id_, tel=TEL):
    return atender(c, tel, {"tipo": "boton", "id": id_, "label": id_})


def texto(c, t, tel=TEL):
    return atender(c, tel, {"tipo": "texto", "texto": t})


def foto(c, calidad="buena", tel=TEL, **extra):
    return atender(c, tel, {"tipo": "foto", "calidad": calidad, **extra})


def ultimo(c):
    return c.respuestas[-1]


def ids(c):
    return [b["id"] for b in ultimo(c)["buttons"]]


def con_cita(ctx, datos=DATOS, idioma="ESPANOL", franja=0):
    """Solicitud completa hasta la cita: idioma, dirección, medidor y la franja número `franja`."""
    tel = datos["customerPhone"]
    iniciar_solicitud(ctx, datos)
    boton(ctx, f"idi:{idioma}", tel)
    boton(ctx, "dir:ok", tel)
    c = boton(ctx, "med:afuera", tel)
    franjas = [i for i in ids(c) if i.startswith("fr:")]
    c = boton(c, franjas[franja], tel)
    return c, ctx.sesiones.obtener(tel).cita_id


def con_fachada(ctx, api):
    c, cita_id = con_cita(ctx)
    c = foto(c, "buena")
    return c, cita_id


# ------------------------------------------------------------------ 1. idioma al inicio
def test_primer_mensaje_pregunta_el_idioma(ctx):
    _, c = iniciar_solicitud(ctx, DATOS)
    assert len(c.respuestas) == 1
    assert c.respuestas[0]["text"].startswith("Hola Ana")
    assert c.respuestas[0]["text"].endswith("¿En qué idioma prefieres que te atendamos?")
    assert [(b["id"], b["label"]) for b in c.respuestas[0]["buttons"]] == [
        ("idi:ESPANOL", "Español"), ("idi:QUECHUA", "Quechua"), ("idi:INGLES", "English")]
    assert ctx.sesiones.obtener(TEL).esperando == "idioma"


def test_espanol_sigue_con_la_direccion_sin_aviso(ctx):
    iniciar_solicitud(ctx, DATOS)
    c = boton(ctx, "idi:ESPANOL")
    assert len(c.respuestas) == 1
    assert ultimo(c)["text"] == "¿Tu casa está en este punto?\n[mapa] Av. Ficticia 100, Comas"
    assert ids(c) == ["dir:ok", "dir:no"]


@pytest.mark.parametrize("codigo,nombre", [("QUECHUA", "quechua"), ("INGLES", "inglés")])
def test_otro_idioma_avisa_y_se_manda_como_language(ctx, api, codigo, nombre):
    iniciar_solicitud(ctx, DATOS)
    c = boton(ctx, f"idi:{codigo}")
    assert [r["text"] for r in c.respuestas][0] == ("Por ahora te escribiremos en español. Pediremos que te "
                                                    f"visite un técnico que hable {nombre}.")
    assert ids(c) == ["dir:ok", "dir:no"]                   # la conversación sigue, en español
    assert ctx.sesiones.obtener(TEL).idioma == codigo
    boton(ctx, "dir:ok")
    c = boton(ctx, "med:afuera")
    c = boton(c, next(i for i in ids(c) if i.startswith("fr:")))
    cita_id = ctx.sesiones.obtener(TEL).cita_id
    assert api.get(cita_id)["customer"]["language"] == codigo


def test_idioma_por_texto_y_espanol_por_defecto(ctx, api):
    iniciar_solicitud(ctx, DATOS)
    c = texto(ctx, "In English please")
    assert ctx.sesiones.obtener(TEL).idioma == "INGLES"
    assert "inglés" in c.respuestas[0]["text"]
    iniciar_solicitud(ctx, DATOS2)
    c = texto(ctx, "hola, sí", tel=TEL2)                     # no eligió: se toma español y se sigue
    assert ctx.sesiones.obtener(TEL2).idioma == "ESPANOL"
    assert ids(c) == ["dir:ok", "dir:no"]


def test_sin_idioma_elegido_se_manda_espanol(ctx, api):
    _, cita_id = con_cita(ctx)
    assert api.get(cita_id)["customer"]["language"] == "ESPANOL"


# ------------------------------------------------------------------ 2. foto de la fachada
def test_tras_confirmar_se_pide_la_fachada(ctx):
    c, _ = con_cita(ctx)
    assert ultimo(c)["text"] == ("Para que el técnico ubique tu casa, envíanos una foto de la fachada, "
                                 "de día y de frente.")
    assert "medidor" not in ultimo(c)["text"]
    assert ctx.sesiones.obtener(TEL).esperando == "foto_fachada"


def test_foto_aceptada_completa_el_agendamiento_y_toda_foto_es_fachada(ctx, api):
    c, cita_id = con_cita(ctx)
    c = foto(c, "buena", imageType="MEDIDOR")                # el tipo que mande el cliente no importa
    assert ultimo(c)["text"] == COMPLETO
    assert api.get(cita_id)["photos"] == [{"type": "FACHADA", "reviewStatus": "REVISADA_IA", "note": None}]
    assert ctx.sesiones.obtener(TEL).esperando is None


def test_foto_rechazada_usa_la_plantilla_con_el_motivo(ctx, api):
    ctx.vision = Espia(_Foto={"sirve": False, "motivo": "Está muy oscura."})
    c, cita_id = con_cita(ctx)
    c = atender(c, TEL, {"tipo": "foto", "imagen_b64": "AAAA"})
    assert ultimo(c)["text"] == ("La foto no se ve bien: está muy oscura. ¿Puedes tomarla de día, "
                                 "a un metro de la pared?")
    assert api.get(cita_id)["photos"][0]["type"] == "FACHADA"
    assert api.get(cita_id)["photos"][0]["reviewStatus"] == "RECHAZADA_IA"
    assert ctx.sesiones.obtener(TEL).esperando == "foto_fachada"


def test_motivo_con_digitos_o_largo_no_llega_tal_cual(ctx):
    ctx.vision = Espia(_Foto={"sirve": False, "motivo": "Toma la foto a 2 metros"})
    c, _ = con_cita(ctx)
    c = atender(c, TEL, {"tipo": "foto", "imagen_b64": "AAAA"})
    assert ultimo(c)["text"] == ("La foto no se ve bien: está oscura o no se ve la fachada completa. "
                                 "¿Puedes tomarla de día, a un metro de la pared?")
    largo = "La imagen " + "muy borrosa " * 20
    assert len(motivo_limpio(largo)) <= 100 and not motivo_limpio(largo).endswith(" ")
    assert motivo_limpio("") == motivo_limpio(None) == "está oscura o no se ve la fachada completa"
    assert motivo_limpio("Hay   reflejo\nen la puerta.") == "hay reflejo en la puerta"


def test_foto_de_mas_con_la_fachada_aceptada(ctx, api):
    c, cita_id = con_fachada(ctx, api)
    c = foto(c, "buena")
    assert ultimo(c)["text"] == "Ya recibimos tu foto. Tu agendamiento está completo."
    assert len(api.get(cita_id)["photos"]) == 1               # no se registra otra


def test_foto_por_inbound_sin_image_type(tmp_path, monkeypatch, api):
    cli = _cliente(tmp_path, monkeypatch, api)
    cli.post("/api/v1/assistant/requests", json=DATOS)
    r = cli.post("/api/v1/whatsapp/inbound", json={"phone": TEL, "imageBase64": "AAAA"})
    assert r.status_code == 200
    assert r.json()["replies"][0]["text"].startswith("Primero agendemos")


# ------------------------------------------------------------------ 3. modo «agendamiento completo»
def test_con_cita_lo_demas_recibe_respuesta_fija_sin_llm(ctx, api):
    espia = Espia()
    c, cita_id = con_fachada(ctx, api)
    ctx.llm = espia
    c = texto(c, "jajaja qué buen clima hace hoy")
    assert ultimo(c)["text"] == ("Tu visita ya está agendada para el miércoles 2 de diciembre, de 9–11 a. m. "
                                 "Si necesitas algo, elige una opción:")
    assert [(b["id"], b["label"]) for b in ultimo(c)["buttons"]] == [
        ("menu:horario", "Reprogramar"), ("cancel:pedir", "Cancelar visita"), ("asesor", "Hablar con un asesor")]
    assert espia.llamadas == []                               # ni respaldo ni charla libre
    assert not any(t["nodo"].startswith("Respaldo") for t in c.traza)


def test_con_cita_las_preguntas_de_la_guia_tambien_reciben_la_respuesta_fija(ctx, api):
    c, _ = con_fachada(ctx, api)
    c = texto(c, "¿Qué cable tengo que comprar?")
    assert ultimo(c)["text"].startswith("Tu visita ya está agendada para el")
    assert not ctx.sesiones.obtener(TEL).con_asesor


def test_con_foto_pendiente_el_texto_tambien_recibe_la_respuesta_fija(ctx):
    c, _ = con_cita(ctx)
    c = texto(c, "ok gracias")
    assert ultimo(c)["text"].startswith("Tu visita ya está agendada para el")
    assert ctx.sesiones.obtener(TEL).esperando == "foto_fachada"   # la foto sigue pendiente
    c = foto(c, "buena")
    assert ultimo(c)["text"] == COMPLETO


def test_con_cita_se_atiende_lo_permitido(ctx, api):
    c, cita_id = con_fachada(ctx, api)
    c = texto(c, "¿A qué hora viene el técnico?")
    assert ultimo(c)["text"].startswith("Tu visita está confirmada para el")
    c = texto(c, "No voy a poder, ¿se puede cambiar al jueves?")
    assert any(i.startswith("fr:") for i in ids(c))
    c = boton(c, "cancel:pedir")
    assert ids(c) == ["cancel:si", "cancel:no"]
    c = boton(c, "cancel:no")
    c = texto(c, "Quiero hablar con un asesor")
    assert ctx.sesiones.obtener(TEL).con_asesor


def test_boton_reprogramar_de_la_respuesta_fija(ctx, api):
    c, cita_id = con_fachada(ctx, api)
    c = texto(c, "hola")
    c = boton(c, "menu:horario")
    c = boton(c, [i for i in ids(c) if i.startswith("fr:")][1])          # otra franja distinta a la actual
    assert api.get(cita_id)["status"] == "REPROGRAMADO"
    assert ctx.sesiones.obtener(TEL).esperando is None        # no se vuelve a pedir la foto


# ------------------------------------------------------------------ 4. recordatorios
def test_dia_antes_a_las_citas_de_manana(ctx, api):
    con_cita(ctx)
    afectados = ronda_dia_antes(ctx)
    assert afectados == [TEL]
    m = ctx.sesiones.obtener(TEL).historial[-1]
    assert m["texto"] == ("Hola Ana, tu visita sigue confirmada: miércoles 2 de diciembre, de 9–11 a. m. "
                          "Si necesitas un cambio, escríbeme.")
    assert [(b["id"], b["label"]) for b in m["botones"]] == [("rec:reprogramar", "Quiero reprogramar"),
                                                             ("rec:tarde", "Llegaré más tarde")]
    assert ctx.respuestas == []                               # la ronda no ensucia el contexto global


def test_dia_antes_salta_citas_de_otro_dia_salvo_con_telefono(ctx, api):
    con_cita(ctx)
    hoy_jueves = datetime(2026, 12, 3, 8, 0)                  # mañana es viernes: la cita (miércoles) no toca
    otro = Contexto(api=api, sesiones=ctx.sesiones, decisor=DecisorReglas(), ahora=lambda: hoy_jueves)
    assert ronda_dia_antes(otro) == []
    assert ronda_dia_antes(otro, TEL) == [TEL]
    assert ronda_dia_antes(otro, TEL2) == []


def test_dia_de_la_visita_menciona_la_fachada_solo_si_falta(ctx, api):
    con_cita(ctx)
    dia = Contexto(api=api, sesiones=ctx.sesiones, decisor=DecisorReglas(), ahora=lambda: datetime(2026, 12, 2, 7))
    assert ronda_dia_visita(dia) == [TEL]
    assert ctx.sesiones.obtener(TEL).historial[-1]["texto"] == (
        "Hoy es tu visita, de 9–11 a. m. Falta la foto de la fachada. Te escribiremos cuando el técnico esté "
        "en camino.")
    foto(ctx, "buena")
    assert ronda_dia_visita(dia) == [TEL]
    assert ctx.sesiones.obtener(TEL).historial[-1]["texto"] == (
        "Hoy es tu visita, de 9–11 a. m. Te escribiremos cuando el técnico esté en camino.")
    assert ronda_dia_visita(ctx) == []                        # hoy (martes) no hay visitas


def test_dia_de_la_visita_usa_photos_summary_si_no_vienen_las_fotos(ctx, api):
    con_cita(ctx)
    get_real = api.get
    api.get = lambda i: {**get_real(i), "photos": None, "photosSummary": "Fotos listas"}
    ronda_dia_visita(ctx, TEL)
    assert "Falta" not in ctx.sesiones.obtener(TEL).historial[-1]["texto"]


def test_boton_quiero_reprogramar(ctx):
    c, _ = con_fachada(ctx, None)
    c = boton(c, "rec:reprogramar")
    assert any(i.startswith("fr:") for i in ids(c))


def test_llegare_tarde_sin_chat_pregunta_si_reprograma(ctx, api):
    c, cita_id = con_fachada(ctx, api)
    c = boton(c, "rec:tarde")
    assert ultimo(c)["text"] == "¿Prefieres cambiar tu visita a otro horario?"
    assert [(b["id"], b["label"]) for b in ultimo(c)["buttons"]] == [("tarde:si", "Sí, reprogramar"),
                                                                     ("tarde:no", "No, estaré a tiempo")]
    c = boton(c, "tarde:no")
    assert api.get(cita_id)["status"] == "CONFIRMADO"
    c = boton(c, "rec:tarde")
    c = boton(c, "tarde:si")
    assert any(i.startswith("fr:") for i in ids(c))


def test_llegare_tarde_con_chat_avisa_al_tecnico(ctx, api):
    c, cita_id = con_fachada(ctx, api)
    api.asignar_tecnico(cita_id, "Luis R.")
    api.abrir_chat(cita_id)
    c = boton(c, "rec:tarde")
    assert ultimo(c)["text"] == "Le avisé al técnico."
    assert api._citas[cita_id]["mensajes_tecnico"] == ["Llegaré más tarde"]


def test_llegare_tarde_por_texto(ctx, api):
    c, _ = con_fachada(ctx, api)
    c = texto(c, "Creo que llegaré tarde")
    assert ultimo(c)["text"] == "¿Prefieres cambiar tu visita a otro horario?"


# ------------------------------------------------------------------ 5. saliente enriquecido
EN_CAMINO = ("Luis R. viene en camino. Llegamos en unos 15 minutos. Tu código de visita es 4001. "
             "Dale este código al técnico cuando llegue.")


def test_en_camino_detectado_por_regex_lleva_boton(ctx, api):
    _, cita_id = con_cita(ctx)
    assert registrar_saliente(ctx, TEL, EN_CAMINO)
    m = ctx.sesiones.obtener(TEL).historial[-1]
    assert m["tipo"] == "ON_THE_WAY"
    assert m["datos"] == {"visitCode": "4001", "technicianName": "Luis R."}
    assert m["botones"] == [{"id": "casa:si", "label": "Estoy en casa"}]


def test_saliente_comun_no_es_en_camino(ctx):
    con_cita(ctx)
    registrar_saliente(ctx, TEL, "Tu visita fue asignada. Te visitará Luis R.")
    m = ctx.sesiones.obtener(TEL).historial[-1]
    assert m["tipo"] is None and m["datos"] is None and m["botones"] == []


def test_estoy_en_casa_avisa_al_tecnico(ctx, api):
    c, cita_id = con_fachada(ctx, api)
    api.asignar_tecnico(cita_id, "Luis R.")
    api.abrir_chat(cita_id)
    registrar_saliente(ctx, TEL, EN_CAMINO)
    c = boton(c, "casa:si")
    assert ultimo(c)["text"] == "Le avisé a Luis R."
    assert api._citas[cita_id]["mensajes_tecnico"] == ["Estoy en casa"]


def test_outbound_con_kind_data_y_origin(tmp_path, monkeypatch, api):
    cli = _cliente(tmp_path, monkeypatch, api)
    cli.post("/api/v1/assistant/requests", json=DATOS)
    r = cli.post("/api/v1/whatsapp/outbound", json={
        "phone": TEL, "text": "Tu técnico está cerca.", "sentAt": "2026-12-02T09:10:00", "appointmentId": 1,
        "kind": "ON_THE_WAY", "origin": "pluz", "data": {"visitCode": "4001", "etaMinutes": 15}})
    assert r.status_code == 204
    r = cli.post("/api/v1/whatsapp/outbound", json={"phone": TEL, "text": "Ya llegué.", "origin": "tecnico",
                                                     "kind": "TECHNICIAN_MESSAGE"})
    r = cli.post("/api/v1/whatsapp/outbound", json={"phone": TEL, "text": "Formato antiguo", "origen": "tecnico"})
    mensajes = cli.get(f"/api/v1/whatsapp/conversations/{TEL}").json()["messages"]
    en_camino, tecnico, antiguo = mensajes[-3:]
    assert en_camino["tipo"] == "ON_THE_WAY" and en_camino["de"] == "pluz"
    assert en_camino["datos"] == {"visitCode": "4001", "etaMinutes": 15, "appointmentId": 1}
    assert en_camino["botones"] == [{"id": "casa:si", "label": "Estoy en casa"}]
    assert (tecnico["de"], tecnico["tipo"], tecnico["botones"]) == ("tecnico", "TECHNICIAN_MESSAGE", [])
    assert (antiguo["de"], antiguo["tipo"], antiguo["datos"]) == ("tecnico", None, None)
    assert all("tipo" in m and "datos" in m for m in mensajes)


def test_base_antigua_sin_columnas_tipo_y_datos(tmp_path):
    ruta = str(tmp_path / "vieja.db")
    con = sqlite3.connect(ruta)
    con.execute("CREATE TABLE mensajes (id INTEGER PRIMARY KEY AUTOINCREMENT, telefono TEXT NOT NULL, "
                "de TEXT NOT NULL, texto TEXT NOT NULL, botones TEXT NOT NULL, hora TEXT NOT NULL)")
    con.execute("INSERT INTO mensajes (telefono, de, texto, botones, hora) VALUES (?, 'pluz', 'hola', '[]', 'x')",
                (TEL,))
    con.execute("CREATE TABLE sesiones (telefono TEXT PRIMARY KEY, datos TEXT NOT NULL, actualizada TEXT NOT NULL)")
    con.execute("INSERT INTO sesiones VALUES (?, ?, 'x')", (TEL, '{"telefono": "%s", "medidor": "afuera"}' % TEL))
    con.commit()
    con.close()
    ses = Sesiones(ruta).obtener(TEL)
    assert ses.medidor == "afuera" and ses.idioma is None
    assert ses.historial == [{"de": "pluz", "texto": "hola", "botones": [], "hora": "x", "tipo": None,
                              "datos": None}]


# ------------------------------------------------------------------ rondas por la API
def _cliente(tmp_path, monkeypatch, api, ahora=AHORA):
    ctx = Contexto(api=api, sesiones=Sesiones(str(tmp_path / "api.db")), decisor=DecisorReglas(),
                   llm=None, vision=None, ahora=lambda: ahora)
    monkeypatch.setattr(main, "CTX", ctx)
    return TestClient(main.app)


def test_rondas_por_la_api_con_y_sin_phone(tmp_path, monkeypatch, api):
    cli = _cliente(tmp_path, monkeypatch, api)
    cli.post("/api/v1/assistant/requests", json=DATOS)
    for b in ("idi:ESPANOL", "dir:ok"):
        cli.post("/api/v1/whatsapp/inbound", json={"phone": TEL, "buttonId": b})
    r = cli.post("/api/v1/whatsapp/inbound", json={"phone": TEL, "buttonId": "med:afuera"})
    franja = next(b["id"] for b in r.json()["replies"][-1]["buttons"] if b["id"].startswith("fr:"))
    cli.post("/api/v1/whatsapp/inbound", json={"phone": TEL, "buttonId": franja})
    assert cli.post("/api/v1/assistant/rounds/day-before").json() == {"affected": [TEL]}
    assert cli.post("/api/v1/assistant/rounds/visit-day").json() == {"affected": []}
    assert cli.post("/api/v1/assistant/rounds/visit-day", params={"phone": "987 000 001"}).json() == {
        "affected": [TEL]}
    assert cli.post("/api/v1/assistant/rounds/day-before", params={"phone": "123"}).status_code == 422
    assert cli.post("/api/v1/assistant/rounds/otra").status_code == 422
    ultimo_msg = cli.get(f"/api/v1/whatsapp/conversations/{TEL}").json()["messages"][-1]
    assert ultimo_msg["texto"].startswith("Hoy es tu visita, de 9–11 a. m. Falta la foto de la fachada.")


# ------------------------------------------------------------------ 6. CORS
def test_cors_por_defecto_y_comodin():
    assert config.origenes_cors("") == ["http://localhost:5173", "http://localhost:4200"]
    assert config.origenes_cors("*") == ["*"]
    assert config.origenes_cors("http://192.168.1.20:5173/, http://localhost:5173") == [
        "http://192.168.1.20:5173", "http://localhost:5173"]


def test_cors_lee_la_variable_de_entorno(monkeypatch):
    monkeypatch.setenv("CORS_ORIGINS", "*")
    assert config.origenes_cors() == ["*"]
    monkeypatch.delenv("CORS_ORIGINS")
    assert config.origenes_cors() == ["http://localhost:5173", "http://localhost:4200"]


def test_cors_preflight_del_simulador(tmp_path, monkeypatch, api):
    cli = _cliente(tmp_path, monkeypatch, api)
    r = cli.options("/api/v1/whatsapp/inbound", headers={"Origin": "http://localhost:5173",
                                                         "Access-Control-Request-Method": "POST"})
    assert r.status_code == 200
    assert r.headers["access-control-allow-origin"] in ("http://localhost:5173", "*")


# ------------------------------------------------------------------ 7. horario liberado
def test_cancelacion_ofrece_el_horario_al_siguiente_de_la_zona(ctx, api):
    _, cita_a = con_cita(ctx, DATOS, franja=0)                       # miércoles 9–11
    _, cita_b = con_cita(ctx, DATOS2, franja=2)                      # más tarde, misma zona
    antes_b = api.get(cita_b)
    c = texto(ctx, "Quiero cancelar mi visita")
    c = boton(c, "cancel:si")
    assert api.get(cita_a)["status"] == "CANCELADO"
    assert all("Se liberó" not in r["text"] for r in c.respuestas)   # a quien cancela no se le ofrece
    oferta = ctx.sesiones.obtener(TEL2).historial[-1]
    assert oferta["texto"] == ("Se liberó un horario el miércoles 2 de diciembre, de 9–11 a. m. "
                               "¿Puedes adelantar tu visita?")
    assert [(b["id"], b["label"]) for b in oferta["botones"]] == [("adel:si", "Sí"), ("adel:no", "No")]
    c = boton(ctx, "adel:si", tel=TEL2)
    despues = api.get(cita_b)
    assert (despues["visitDate"], despues["windowStart"], despues["status"]) == (
        "2026-12-02", "09:00:00", "REPROGRAMADO")
    assert (antes_b["visitDate"], antes_b["windowStart"]) != (despues["visitDate"], despues["windowStart"])
    assert ultimo(c)["text"] == "Listo, adelantamos tu visita."


def test_oferta_rechazada_o_ya_tomada(ctx, api):
    con_cita(ctx, DATOS, franja=0)
    _, cita_b = con_cita(ctx, DATOS2, franja=2)
    boton(ctx, "cancel:pedir")
    boton(ctx, "cancel:si")
    c = boton(ctx, "adel:no", tel=TEL2)
    assert ultimo(c)["text"] == "Bien, mantenemos tu visita."
    c = boton(ctx, "adel:si", tel=TEL2)                              # la oferta ya no existe
    assert "ya no está disponible" in ultimo(c)["text"]
    assert api.get(cita_b)["status"] == "CONFIRMADO"


def test_sin_otro_cliente_no_se_ofrece_nada(ctx, api):
    con_cita(ctx)
    texto(ctx, "Quiero cancelar")
    c = boton(ctx, "cancel:si")
    assert not any(t["nodo"] == "Horario liberado" and "Ofrecido" in t["detalle"] for t in c.traza)


# ------------------------------------------------------------------ demo: visita hoy
@pytest.mark.parametrize("ahora,ventana", [
    (datetime(2026, 12, 2, 10, 0), (11, 13)),      # justo en punto: la siguiente
    (datetime(2026, 12, 2, 10, 40), (11, 13)),
    (datetime(2026, 12, 2, 20, 59), (21, 23)),
    (datetime(2026, 12, 2, 21, 30), (21, 23)),     # 22–24 no cabe: se usa 21–23
    (datetime(2026, 12, 2, 22, 15), (21, 23)),
])
def test_ventana_de_la_demo(ahora, ventana):
    from app.agentes import ventana_demo_hoy
    assert ventana_demo_hoy(ahora) == ventana


def test_demo_visita_hoy_reprograma_y_avisa(tmp_path, monkeypatch, api):
    cli = _cliente(tmp_path, monkeypatch, api)
    ctx = main.CTX
    _, cita_id = con_cita(ctx)                                  # miércoles 2 de diciembre, 9–11
    tarde = datetime(2026, 12, 5, 15, 20)                       # sábado: el backend lo permite al reprogramar
    ctx.ahora = lambda: tarde
    api._ahora = lambda: tarde
    r = cli.post("/api/v1/assistant/demo/visit-today", params={"phone": "987 000 001"})
    assert r.status_code == 200
    assert r.json() == {"ok": True, "appointmentId": cita_id, "visitDate": "2026-12-05", "window": "16:00-18:00"}
    cita = api.get(cita_id)
    assert (cita["visitDate"], cita["windowStart"], cita["windowEnd"], cita["status"]) == (
        "2026-12-05", "16:00:00", "18:00:00", "REPROGRAMADO")
    m = ctx.sesiones.obtener(TEL).historial[-1]
    assert m["texto"] == ("Hoy es tu visita, de 4–6 p. m. Falta la foto de la fachada. Te escribiremos cuando "
                          "el técnico esté en camino.")


def test_demo_visita_hoy_de_noche_y_cliente_sin_sesion(tmp_path, monkeypatch, api):
    noche = datetime(2026, 12, 2, 22, 30)
    cli = _cliente(tmp_path, monkeypatch, api, ahora=noche)
    api._ahora = lambda: noche
    c = api.schedule({"customerName": "Rosa Prueba", "customerPhone": TEL2, "street": "Calle Real 455",
                      "zone": "PANAMERICANA", "latitude": -11.8, "longitude": -77.0,
                      "visitDate": "2026-12-04", "windowStart": "09:00:00", "windowEnd": "11:00:00"})
    r = cli.post("/api/v1/assistant/demo/visit-today", params={"phone": TEL2})
    assert r.json()["window"] == "21:00-23:00" and r.json()["appointmentId"] == c["id"]
    ses = main.CTX.sesiones.obtener(TEL2)                       # la sesión se recuperó por teléfono
    assert ses.historial[-1]["texto"].startswith("Hoy es tu visita, de 9–11 p. m.")


def test_demo_visita_hoy_sin_cita_abierta_y_telefono_invalido(tmp_path, monkeypatch, api):
    cli = _cliente(tmp_path, monkeypatch, api)
    r = cli.post("/api/v1/assistant/demo/visit-today", params={"phone": "987999999"})
    assert r.status_code == 404
    assert r.json()["detail"] == {"error": "sin_cita_abierta",
                                  "message": "El teléfono 987999999 no tiene una cita abierta para mover a hoy."}
    assert cli.post("/api/v1/assistant/demo/visit-today", params={"phone": "123"}).status_code == 422
    assert cli.post("/api/v1/assistant/demo/visit-today").status_code == 422      # phone es obligatorio
    _, cita_id = con_cita(main.CTX)
    api.cancel(cita_id)                                         # cancelada = cerrada
    assert cli.post("/api/v1/assistant/demo/visit-today", params={"phone": TEL}).status_code == 404


def test_reprogramar_al_pasado_lo_rechaza_el_fake_como_el_backend(api):
    from datetime import date
    from app.pluz_api import ReglaNegocio
    c = api.schedule({"customerName": "Ana", "customerPhone": TEL, "street": "x", "zone": "PANAMERICANA",
                      "latitude": -11.9, "longitude": -77.0})
    with pytest.raises(ReglaNegocio, match="pasado"):
        api.reschedule(c["id"], date(2026, 11, 30), 9, 11)
    with pytest.raises(ReglaNegocio):
        api.reschedule(c["id"], date(2026, 12, 2), 11, 9)
