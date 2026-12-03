"""Revisor de fotos: cadena de candidatos (dos modelos × dos claves), tiempo por intento y reglas para saltar.

Sin red y sin esperas reales: modelos falsos con un guion, y el reloj, las esperas y la ejecución con tiempo
máximo de app.vision reemplazados. Un modelo «colgado» avanza el reloj falso en lugar de bloquear.
"""
import logging
import time
from datetime import datetime

import pytest
from fastapi.testclient import TestClient
from pydantic import BaseModel

from app import config, llm, main, vision
from app.agentes import Contexto, atender, iniciar_solicitud
from app.decisor import DecisorReglas
from app.pluz_api_fake import PluzApiFake
from app.sesiones import Sesiones
from app.vision import Candidato

AHORA = datetime(2026, 12, 1, 10, 0)
TEL = "987000001"
DATOS = {"customerName": "Ana Prueba", "customerPhone": TEL, "street": "Av. Ficticia 100",
         "district": "Comas", "latitude": -11.941, "longitude": -77.053}
CLAVE_2 = "clave-sintetica-no-real-2"
SIRVE = {"sirve": True, "motivo": ""}
COLGADO = 100.0                                  # «tarda» más que cualquier tiempo máximo


class Esquema(BaseModel):
    sirve: bool
    motivo: str


class ErrorApi(Exception):
    """Como google.genai.errors.APIError: el código HTTP va en `code`."""

    def __init__(self, code: int, mensaje: str = ""):
        super().__init__(f"{code} {mensaje}")
        self.code = code


class Reloj:
    def __init__(self):
        self.t = 0.0
        self.esperas = []

    def dormir(self, s):
        self.esperas.append(s)
        self.t += s


@pytest.fixture
def reloj(monkeypatch):
    r = Reloj()

    def ejecutar(fn, segundos):
        inicio = r.t
        try:
            return fn()
        finally:
            if r.t - inicio > segundos:                     # se pasó de su tiempo: se corta ahí
                r.t = inicio + segundos
                raise vision.TiempoAgotado()

    monkeypatch.setattr(vision, "reloj", lambda: r.t)
    monkeypatch.setattr(vision, "dormir", r.dormir)
    monkeypatch.setattr(vision, "ejecutar", ejecutar)
    return r


class Modelo:
    """Cada paso del guion: (segundos que tarda, excepción o dict de respuesta). El último se repite."""

    def __init__(self, reloj: Reloj, *guion, nombre="m"):
        self.reloj = reloj
        self.guion = list(guion)
        self.model = nombre
        self.llamadas = 0

    def with_structured_output(self, esquema):
        outer = self

        class R:
            def invoke(self, mensaje):
                outer.llamadas += 1
                dura, accion = outer.guion.pop(0) if len(outer.guion) > 1 else outer.guion[0]
                outer.reloj.t += dura
                if isinstance(accion, BaseException):
                    raise accion
                return esquema(**accion)
        return R()


def cadena(reloj, principal1=None, respaldo1=None, principal2=None, respaldo2=None):
    """Arma los candidatos a–d con los guiones dados (None = no configurado)."""
    modelos, candidatos = {}, []
    for clave, nombre, guion in ((1, "principal", principal1), (1, "respaldo", respaldo1),
                                 (2, "principal", principal2), (2, "respaldo", respaldo2)):
        if guion is not None:
            m = Modelo(reloj, *guion, nombre=nombre)
            modelos[f"{nombre}{clave}"] = m
            candidatos.append(Candidato(m, nombre, clave))
    return candidatos, modelos


def ok(dura=0.5):
    return [(dura, SIRVE)]


def falla(error, dura=0.5):
    return [(dura, error)]


# ------------------------------------------------------------------ casos pedidos
def test_principal_colgado_responde_el_respaldo_de_la_clave_1(reloj, caplog):
    cands, m = cadena(reloj, principal1=[(COLGADO, SIRVE)], respaldo1=ok(), principal2=ok(), respaldo2=ok())
    with caplog.at_level(logging.INFO, logger="pluz.vision"):
        r, quien = vision.invocar(cands, "foto", Esquema)
    assert quien == "respaldo (clave 1)" and r.sirve
    assert m["principal1"].llamadas == 1                           # colgado: no se repite
    assert reloj.t == pytest.approx(6.5) and reloj.t <= 24        # 6 s del intento + lo que tardó el respaldo
    avisos = [x.getMessage() for x in caplog.records]
    assert avisos[0] == "Revisor de fotos: falló principal con clave 1: TiempoAgotado (tiempo) tras 6.0 s"
    assert avisos[-1] == "Revisor de fotos: respondió respaldo con clave 1 en 0.5 s"
    assert [x.levelno for x in caplog.records] == [logging.WARNING, logging.INFO]


def test_clave_1_con_429_salta_a_la_clave_2_sin_probar_su_respaldo(reloj):
    cands, m = cadena(reloj, principal1=falla(ErrorApi(429, "RESOURCE_EXHAUSTED")), respaldo1=ok(),
                      principal2=ok(), respaldo2=ok())
    _, quien = vision.invocar(cands, "foto", Esquema)
    assert quien == "principal (clave 2)"
    assert m["respaldo1"].llamadas == 0 and m["principal1"].llamadas == 1 and reloj.esperas == []


def test_cuota_agotada_reconocida_por_el_nombre_o_el_texto(reloj):
    class ResourceExhausted(Exception):
        pass
    for error in (ResourceExhausted("cuota"), Exception("You exceeded your current quota")):
        cands, m = cadena(reloj, principal1=falla(error), respaldo1=ok(), principal2=ok())
        assert vision.invocar(cands, "foto", Esquema)[1] == "principal (clave 2)"
        assert m["respaldo1"].llamadas == 0


@pytest.mark.parametrize("codigo", [401, 403])
def test_clave_1_rechazada_pasa_a_la_clave_2(reloj, codigo):
    cands, m = cadena(reloj, principal1=falla(ErrorApi(codigo, "API key not valid")), respaldo1=ok(),
                      principal2=ok())
    assert vision.invocar(cands, "foto", Esquema)[1] == "principal (clave 2)"
    assert m["respaldo1"].llamadas == 0


def test_404_en_el_principal_prueba_solo_el_respaldo(reloj):
    cands, m = cadena(reloj, principal1=falla(ErrorApi(404, "NOT_FOUND")), respaldo1=ok(),
                      principal2=ok(), respaldo2=ok())
    assert vision.invocar(cands, "foto", Esquema)[1] == "respaldo (clave 1)"
    assert m["principal2"].llamadas == 0


def test_404_en_el_principal_y_respaldo_1_caido_va_al_respaldo_de_la_clave_2(reloj):
    cands, m = cadena(reloj, principal1=falla(ErrorApi(404)), respaldo1=falla(ErrorApi(500)),
                      principal2=ok(), respaldo2=ok())
    assert vision.invocar(cands, "foto", Esquema)[1] == "respaldo (clave 2)"
    assert m["principal2"].llamadas == 0                           # el modelo no existe: tampoco en la clave 2


def test_todo_falla_queda_para_revision_manual_en_24_s_o_menos(reloj, tmp_path, caplog):
    ctx = Contexto(api=PluzApiFake(ahora=lambda: AHORA), sesiones=Sesiones(str(tmp_path / "s.db")),
                   decisor=DecisorReglas(), ahora=lambda: AHORA)
    cita_id = con_cita(ctx)
    ctx.vision_candidatos, m = cadena(reloj, principal1=[(COLGADO, SIRVE)], respaldo1=[(COLGADO, SIRVE)],
                                      principal2=[(COLGADO, SIRVE)], respaldo2=[(COLGADO, SIRVE)])
    with caplog.at_level(logging.WARNING, logger="pluz.vision"):
        c = atender(ctx, TEL, {"tipo": "foto", "imagen_b64": "AAAA"})
    assert c.respuestas[-1]["text"] == "Recibimos tu foto. El técnico la revisará antes de la visita."
    assert ctx.api.get(cita_id)["photos"] == []
    assert reloj.t <= 24.0
    assert all(x.llamadas == 1 for x in m.values())               # cuatro intentos de 6 s = 24 s
    fallos = [x.getMessage() for x in caplog.records if x.getMessage().startswith("Revisor de fotos: falló")]
    assert len(fallos) == 4 and all("TiempoAgotado (tiempo) tras 6.0 s" in f for f in fallos)
    assert "revisión manual" in caplog.records[-1].getMessage()


def test_el_limite_total_corta_aunque_queden_candidatos(reloj):
    cands, m = cadena(reloj, principal1=[(COLGADO, SIRVE)], respaldo1=[(COLGADO, SIRVE)],
                      principal2=[(COLGADO, SIRVE)], respaldo2=ok())
    with pytest.raises(vision.VisionAgotada):
        vision.invocar(cands, "foto", Esquema, timeout_intento=6, limite=15)
    assert reloj.t == pytest.approx(15) and m["respaldo2"].llamadas == 0   # 6 + 6 + 3 (lo que quedaba)


def test_sin_clave_2_todo_funciona_como_antes(reloj):
    cands, m = cadena(reloj, principal1=[(0.5, ErrorApi(503, "UNAVAILABLE")), (0.5, SIRVE)], respaldo1=ok())
    assert vision.invocar(cands, "foto", Esquema)[1] == "principal (clave 1)"
    assert m["principal1"].llamadas == 2 and reloj.esperas == [1.0]       # 503 rápido: un reintento tras 1 s
    cands, m = cadena(reloj, principal1=falla(ErrorApi(503)), respaldo1=ok())
    assert vision.invocar(cands, "foto", Esquema)[1] == "respaldo (clave 1)"
    assert m["principal1"].llamadas == 2                           # reintenta una sola vez


# ------------------------------------------------------------------ más reglas
def test_503_lento_no_se_reintenta(reloj):
    cands, m = cadena(reloj, principal1=falla(ErrorApi(503), dura=3.0), respaldo1=ok())
    assert vision.invocar(cands, "foto", Esquema)[1] == "respaldo (clave 1)"
    assert m["principal1"].llamadas == 1 and reloj.esperas == []


def test_503_rapido_sin_tiempo_para_reintentar(reloj):
    cands, m = cadena(reloj, principal1=falla(ErrorApi(503), dura=0.5))
    with pytest.raises(vision.VisionAgotada):
        vision.invocar(cands, "foto", Esquema, limite=2.0)        # tras 0,5 s quedan 1,5: no caben 1 s + 1 s
    assert m["principal1"].llamadas == 1


def test_400_por_la_imagen_no_sigue(reloj):
    cands, m = cadena(reloj, principal1=falla(ErrorApi(400, "INVALID_ARGUMENT")), respaldo1=ok(),
                      principal2=ok())
    with pytest.raises(vision.VisionAgotada, match="imagen"):
        vision.invocar(cands, "foto", Esquema)
    assert m["respaldo1"].llamadas == 0 and m["principal2"].llamadas == 0


def test_otros_errores_pasan_al_siguiente_candidato(reloj):
    cands, m = cadena(reloj, principal1=falla(ConnectionError("sin red")), respaldo1=ok())
    assert vision.invocar(cands, "foto", Esquema)[1] == "respaldo (clave 1)"


@pytest.mark.parametrize("error,tipo", [
    (ErrorApi(429), "cuota"), (ErrorApi(401), "clave"), (ErrorApi(403), "clave"), (ErrorApi(404), "no_existe"),
    (ErrorApi(503), "saturado"), (ErrorApi(400), "imagen"), (ErrorApi(500), "otro"),
    (Exception("503 The model is overloaded."), "saturado"), (Exception("429 RESOURCE_EXHAUSTED"), "cuota"),
    (Exception("models/x is not found"), "no_existe"), (vision.TiempoAgotado(), "tiempo"),
    (TimeoutError("del SDK"), "otro"),
])
def test_clasificacion_de_errores(error, tipo):
    assert vision.clasificar(error) == tipo


def test_error_envuelto_por_langchain_conserva_el_codigo():
    try:
        try:
            raise ErrorApi(429)
        except ErrorApi as e:
            raise RuntimeError("Error calling model") from e
    except RuntimeError as envuelto:
        assert vision.clasificar(envuelto) == "cuota"


def test_tiempo_maximo_real_con_hilos():
    inicio = time.monotonic()
    with pytest.raises(vision.TiempoAgotado):
        vision._con_tiempo(lambda: time.sleep(2), 0.2)
    assert time.monotonic() - inicio < 1.0
    with pytest.raises(TimeoutError) as e:                        # el timeout del propio SDK no se confunde
        vision._con_tiempo(lambda: (_ for _ in ()).throw(TimeoutError("SDK")), 1.0)
    assert not isinstance(e.value, vision.TiempoAgotado)


# ------------------------------------------------------------------ construcción de la cadena y claves
@pytest.fixture
def gemini(monkeypatch):
    """Config de Gemini con modelos falsos: obtener_llm (clave 1) y _modelo_google (clave 2) no tocan la red."""
    creados = []
    monkeypatch.setattr(config, "LLM_PROVIDER", "offline")
    monkeypatch.setattr(config, "VISION_PROVIDER", "google_genai")
    monkeypatch.setattr(config, "VISION_MODEL", "gemini-3.1-flash-lite")
    monkeypatch.setattr(config, "VISION_MODEL_RESPALDO", "gemini-3-flash")
    monkeypatch.setattr(llm, "obtener_llm", lambda prov, nombre: ("clave1", nombre))

    def google(nombre, clave):
        creados.append(clave)
        return ("clave2", nombre)
    monkeypatch.setattr(llm, "_modelo_google", google)
    return creados


def test_cadena_sin_clave_2(gemini, monkeypatch):
    monkeypatch.setattr(config, "GOOGLE_API_KEY_RESPALDO", "")
    cands = llm.candidatos_vision()
    assert [(c.nombre, c.clave) for c in cands] == [("gemini-3.1-flash-lite", 1), ("gemini-3-flash", 1)]
    assert gemini == [] and llm.claves_vision() == 1


def test_cadena_con_clave_2_en_orden_a_b_c_d(gemini, monkeypatch):
    monkeypatch.setattr(config, "GOOGLE_API_KEY_RESPALDO", CLAVE_2)
    cands = llm.candidatos_vision()
    assert [(c.nombre, c.clave) for c in cands] == [
        ("gemini-3.1-flash-lite", 1), ("gemini-3-flash", 1), ("gemini-3.1-flash-lite", 2), ("gemini-3-flash", 2)]
    assert gemini == [CLAVE_2, CLAVE_2]                           # la clave 2 se pasa explícita
    assert all(CLAVE_2 not in repr(c) for c in cands) and llm.claves_vision() == 2


def test_clave_2_solo_con_gemini(gemini, monkeypatch):
    monkeypatch.setattr(config, "VISION_PROVIDER", "anthropic")
    monkeypatch.setattr(config, "GOOGLE_API_KEY_RESPALDO", CLAVE_2)
    assert {c.clave for c in llm.candidatos_vision()} == {1} and llm.claves_vision() == 1


def test_modelo_google_recibe_la_clave_explicita(monkeypatch):
    import langchain_google_genai
    recibido = {}

    class Falso:
        def __init__(self, **kw):
            recibido.update(kw)
    monkeypatch.setattr(langchain_google_genai, "ChatGoogleGenerativeAI", Falso)
    llm._modelo_google("gemini-3-flash", CLAVE_2)
    assert recibido == {"model": "gemini-3-flash", "google_api_key": CLAVE_2, "temperature": 0}


def test_las_claves_nunca_van_a_los_logs(reloj, caplog, monkeypatch):
    cands, _ = cadena(reloj, principal1=falla(ErrorApi(401, f"API key not valid {CLAVE_2}")), principal2=ok())
    with caplog.at_level(logging.INFO, logger="pluz.vision"):
        vision.invocar(cands, "foto", Esquema)
    assert caplog.records and all(CLAVE_2 not in x.getMessage() for x in caplog.records)
    assert "clave 1" in caplog.records[0].getMessage() and "clave 2" in caplog.records[-1].getMessage()


# ------------------------------------------------------------------ /health
def test_health_muestra_modelos_y_numero_de_claves(tmp_path, monkeypatch):
    ctx = Contexto(api=PluzApiFake(ahora=lambda: AHORA), sesiones=Sesiones(str(tmp_path / "s.db")),
                   decisor=DecisorReglas(), ahora=lambda: AHORA)
    monkeypatch.setattr(main, "CTX", ctx)
    cli = TestClient(main.app)
    body = cli.get("/health").json()
    assert (body["vision"], body["vision_respaldo"], body["vision_claves"]) == ("offline", None, 1)
    monkeypatch.setattr(config, "VISION_PROVIDER", "google_genai")
    monkeypatch.setattr(config, "VISION_MODEL", "gemini-3.1-flash-lite")
    monkeypatch.setattr(config, "VISION_MODEL_RESPALDO", "gemini-3-flash")
    monkeypatch.setattr(config, "GOOGLE_API_KEY_RESPALDO", CLAVE_2)
    r = cli.get("/health")
    body = r.json()
    assert body["vision"] == "google_genai:gemini-3.1-flash-lite"
    assert body["vision_respaldo"] == "google_genai:gemini-3-flash"
    assert body["vision_claves"] == 2 and CLAVE_2 not in r.text


def test_valores_por_defecto():
    assert (config.VISION_TIMEOUT_INTENTO, config.VISION_LIMITE_TOTAL) == (6.0, 24.0)
    assert (vision.TIMEOUT_INTENTO, vision.LIMITE_TOTAL) == (6.0, 24.0)


# ------------------------------------------------------------------ flujo completo con la cadena
def con_cita(ctx):
    iniciar_solicitud(ctx, DATOS)
    for b in ("idi:ESPANOL", "dir:ok", "med:afuera"):
        c = atender(ctx, TEL, {"tipo": "boton", "id": b})
    franja = next(b["id"] for b in c.respuestas[-1]["buttons"] if b["id"].startswith("fr:"))
    atender(ctx, TEL, {"tipo": "boton", "id": franja})
    return ctx.sesiones.obtener(TEL).cita_id


def test_foto_aceptada_por_la_clave_2_completa_el_agendamiento(reloj, tmp_path):
    ctx = Contexto(api=PluzApiFake(ahora=lambda: AHORA), sesiones=Sesiones(str(tmp_path / "s.db")),
                   decisor=DecisorReglas(), ahora=lambda: AHORA)
    cita_id = con_cita(ctx)
    ctx.vision_candidatos, _ = cadena(reloj, principal1=falla(ErrorApi(429)), principal2=ok())
    c = atender(ctx, TEL, {"tipo": "foto", "imagen_b64": "AAAA"})
    assert c.respuestas[-1]["text"].startswith("¡Listo! Tu agendamiento está completo.")
    assert ctx.api.get(cita_id)["photos"][0]["reviewStatus"] == "REVISADA_IA"
    assert any("principal (clave 2)" in t["detalle"] for t in c.traza)
