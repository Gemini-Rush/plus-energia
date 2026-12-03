"""Revisor de fotos robusto: reintentos ante errores temporales, modelo de respaldo, tiempo máximo y logs.

Sin red: modelos falsos que fallan con los mismos errores que el SDK (código HTTP en el error) y sin esperas
reales (se reemplazan dormir y reloj del módulo).
"""
import logging
import time
from datetime import datetime

import httpx
import pytest
from fastapi.testclient import TestClient

from app import config, main, vision
from app.agentes import Contexto, atender, iniciar_solicitud
from app.decisor import DecisorReglas
from app.pluz_api_fake import PluzApiFake
from app.sesiones import Sesiones

AHORA = datetime(2026, 12, 1, 10, 0)
TEL = "987000001"
DATOS = {"customerName": "Ana Prueba", "customerPhone": TEL, "street": "Av. Ficticia 100",
         "district": "Comas", "latitude": -11.941, "longitude": -77.053}


class ErrorApi(Exception):
    """Como google.genai.errors.APIError: lleva el código HTTP en `code`."""

    def __init__(self, code: int, mensaje: str = ""):
        super().__init__(f"{code} {mensaje}")
        self.code = code


class ModeloFalso:
    """Responde según un guion: cada elemento es una excepción que se lanza o un dict con la respuesta."""

    def __init__(self, nombre: str, guion: list):
        self.model = nombre
        self.guion = list(guion)
        self.llamadas = 0

    def with_structured_output(self, esquema):
        outer = self

        class R:
            def invoke(self, mensaje):
                outer.llamadas += 1
                paso = outer.guion.pop(0) if len(outer.guion) > 1 else outer.guion[0]
                if isinstance(paso, BaseException):
                    raise paso
                return esquema(**paso)
        return R()


SIRVE = {"sirve": True, "motivo": ""}


@pytest.fixture(autouse=True)
def sin_esperas(monkeypatch):
    esperas = []
    monkeypatch.setattr(vision, "dormir", esperas.append)
    return esperas


@pytest.fixture
def ctx(tmp_path):
    api = PluzApiFake(ahora=lambda: AHORA)
    return Contexto(api=api, sesiones=Sesiones(str(tmp_path / "s.db")), decisor=DecisorReglas(), ahora=lambda: AHORA)


def con_cita(ctx):
    iniciar_solicitud(ctx, DATOS)
    for b in ("idi:ESPANOL", "dir:ok", "med:afuera"):
        c = atender(ctx, TEL, {"tipo": "boton", "id": b})
    franja = next(b["id"] for b in c.respuestas[-1]["buttons"] if b["id"].startswith("fr:"))
    atender(ctx, TEL, {"tipo": "boton", "id": franja})
    return ctx.sesiones.obtener(TEL).cita_id


def mandar_foto(ctx):
    return atender(ctx, TEL, {"tipo": "foto", "imagen_b64": "AAAA"})


# ------------------------------------------------------------------ los tres casos pedidos
def test_503_que_se_recupera_al_segundo_intento(ctx, sin_esperas, caplog):
    cita_id = con_cita(ctx)
    ctx.vision = ModeloFalso("gemini-principal", [ErrorApi(503, "UNAVAILABLE"), SIRVE])
    with caplog.at_level(logging.WARNING, logger="pluz.vision"):
        c = mandar_foto(ctx)
    assert c.respuestas[-1]["text"].startswith("¡Listo! Tu agendamiento está completo.")
    assert ctx.vision.llamadas == 2 and sin_esperas == [1.0]
    assert ctx.api.get(cita_id)["photos"][0]["reviewStatus"] == "REVISADA_IA"
    avisos = [r.getMessage() for r in caplog.records]
    assert avisos == ["Revisor de fotos: ErrorApi (HTTP 503) con el modelo gemini-principal (intento 1 de 3)"]


def test_503_permanente_pasa_al_modelo_de_respaldo(ctx, sin_esperas, caplog):
    con_cita(ctx)
    ctx.vision = ModeloFalso("gemini-principal", [ErrorApi(503, "UNAVAILABLE")])
    ctx.vision_respaldo = ModeloFalso("gemini-respaldo", [SIRVE])
    with caplog.at_level(logging.WARNING, logger="pluz.vision"):
        c = mandar_foto(ctx)
    assert c.respuestas[-1]["text"].startswith("¡Listo!")
    assert ctx.vision.llamadas == 3 and ctx.vision_respaldo.llamadas == 1
    assert sin_esperas == [1.0, 2.0]                              # 1 s y 2 s entre los tres intentos
    assert len(caplog.records) == 3
    assert any("gemini-respaldo" in t["detalle"] for t in c.traza if t["nodo"] == "Revisor de fotos (visión)")


def test_401_no_se_reintenta_ni_va_al_respaldo(ctx, sin_esperas, caplog):
    cita_id = con_cita(ctx)
    ctx.vision = ModeloFalso("gemini-principal", [ErrorApi(401, "API key not valid")])
    ctx.vision_respaldo = ModeloFalso("gemini-respaldo", [SIRVE])
    with caplog.at_level(logging.WARNING, logger="pluz.vision"):
        c = mandar_foto(ctx)
    assert ctx.vision.llamadas == 1 and ctx.vision_respaldo.llamadas == 0 and sin_esperas == []
    assert c.respuestas[-1]["text"] == "Recibimos tu foto. El técnico la revisará antes de la visita."
    assert ctx.api.get(cita_id)["photos"] == []                   # sin revisión no se registra
    mensajes = [r.getMessage() for r in caplog.records]
    assert "ErrorApi (HTTP 401) con el modelo gemini-principal (intento 1 de 3)" in mensajes[0]
    assert "revisión manual" in mensajes[-1]                      # el fallo final también va al log


# ------------------------------------------------------------------ más casos
@pytest.mark.parametrize("error", [ErrorApi(400), ErrorApi(403), ErrorApi(404)])
def test_errores_del_cliente_no_se_reintentan(error):
    m = ModeloFalso("m", [error])
    with pytest.raises(vision.VisionAgotada):
        vision.invocar(m, "x", type("E", (), {}))
    assert m.llamadas == 1


@pytest.mark.parametrize("error", [
    ErrorApi(429, "RESOURCE_EXHAUSTED"),
    httpx.ConnectError("sin red"),
    httpx.ReadTimeout("lento"),
    TimeoutError("lento"),
    Exception("503 The model is overloaded. Please try again later."),   # solo el texto (envuelto por LangChain)
])
def test_errores_temporales_se_reintentan(error, sin_esperas):
    m = ModeloFalso("m", [error, SIRVE])
    r, modelo = vision.invocar(m, "x", _Esquema)
    assert r.sirve and modelo == "m" and m.llamadas == 2


def test_404_del_principal_si_prueba_el_respaldo():
    principal = ModeloFalso("modelo-que-no-existe", [ErrorApi(404, "NOT_FOUND")])
    respaldo = ModeloFalso("respaldo", [SIRVE])
    r, modelo = vision.invocar(principal, "x", _Esquema, respaldo=respaldo)
    assert modelo == "respaldo" and principal.llamadas == 1


def test_sin_respaldo_tras_tres_503_falla(sin_esperas):
    m = ModeloFalso("m", [ErrorApi(503)])
    with pytest.raises(vision.VisionAgotada) as e:
        vision.invocar(m, "x", _Esquema)
    assert m.llamadas == 3 and isinstance(e.value.__cause__, ErrorApi)


def test_tiempo_total_maximo_corta_la_llamada_colgada(monkeypatch):
    class Colgado:
        model = "colgado"

        def with_structured_output(self, esquema):
            class R:
                def invoke(self, mensaje):
                    time.sleep(2)
                    return esquema(**SIRVE)
            return R()
    inicio = time.monotonic()
    with pytest.raises(vision.VisionAgotada):
        vision.invocar(Colgado(), "x", _Esquema, respaldo=ModeloFalso("r", [SIRVE]), limite=0.3)
    assert time.monotonic() - inicio < 1.5                        # no espera los 2 s ni reintenta


def test_las_esperas_no_pasan_del_tiempo_total(monkeypatch, sin_esperas):
    t = [0.0]
    monkeypatch.setattr(vision, "reloj", lambda: t[0])

    class Lento:
        model = "lento"
        llamadas = 0

        def with_structured_output(self, esquema):
            outer = self

            class R:
                def invoke(self, mensaje):
                    outer.llamadas += 1
                    t[0] += 9.5                                   # cada intento «tarda» 9,5 s
                    raise ErrorApi(503)
            return R()
    m = Lento()
    with pytest.raises(vision.VisionAgotada):
        vision.invocar(m, "x", _Esquema)                          # límite 20 s
    # 9,5 s + espera de 1 s + 9,5 s = 20 s: la espera de 2 s ya no cabe y no hay tercer intento.
    assert m.llamadas == 2 and sin_esperas == [1.0]


def test_limites_por_defecto():
    assert (vision.INTENTOS, vision.ESPERAS, vision.LIMITE_TOTAL) == (3, (1.0, 2.0), 20.0)


# ------------------------------------------------------------------ /health
def test_health_muestra_el_modelo_de_vision(tmp_path, monkeypatch):
    ctx = Contexto(api=PluzApiFake(ahora=lambda: AHORA), sesiones=Sesiones(str(tmp_path / "s.db")),
                   decisor=DecisorReglas(), ahora=lambda: AHORA)
    monkeypatch.setattr(main, "CTX", ctx)
    monkeypatch.setattr(config, "VISION_PROVIDER", "")
    monkeypatch.setattr(config, "VISION_MODEL_RESPALDO", "")
    cli = TestClient(main.app)
    body = cli.get("/health").json()
    assert body["vision"] == "offline" and body["vision_respaldo"] is None
    monkeypatch.setattr(config, "LLM_PROVIDER", "groq")
    monkeypatch.setattr(config, "VISION_PROVIDER", "google_genai")
    monkeypatch.setattr(config, "VISION_MODEL", "gemini-3-flash")
    monkeypatch.setattr(config, "VISION_MODEL_RESPALDO", "gemini-3-flash-lite")
    body = cli.get("/health").json()
    assert body["vision"] == "google_genai:gemini-3-flash"
    assert body["vision_respaldo"] == "google_genai:gemini-3-flash-lite"


def test_sin_variable_no_hay_modelo_de_respaldo(monkeypatch):
    from app import llm
    monkeypatch.setattr(config, "VISION_PROVIDER", "google_genai")
    monkeypatch.setattr(config, "VISION_MODEL_RESPALDO", "")
    assert llm.obtener_vision_respaldo() is None


from pydantic import BaseModel  # noqa: E402


class _Esquema(BaseModel):
    sirve: bool
    motivo: str
