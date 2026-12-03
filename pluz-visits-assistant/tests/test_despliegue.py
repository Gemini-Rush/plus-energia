"""Preparación para Railway: reloj en la zona del negocio (APP_TZ) y clave de las rutas de demo (DEMO_KEY)."""
from datetime import date, datetime, timezone

import pytest
from fastapi.testclient import TestClient

from app import config, franjas as fr, main
from app.agentes import Contexto
from app.decisor import DecisorReglas
from app.pluz_api_fake import PluzApiFake
from app.sesiones import Sesion, Sesiones


# ------------------------------------------------------------------ zona horaria
def test_ahora_usa_la_hora_de_lima_aunque_el_servidor_este_en_utc(monkeypatch):
    # Martes 1 de diciembre, 21:30 en UTC (la hora de un contenedor en Railway) = 16:30 en Lima.
    monkeypatch.setattr(config, "_utc_ahora", lambda: datetime(2026, 12, 1, 21, 30, tzinfo=timezone.utc))
    ahora = config.ahora()
    assert ahora == datetime(2026, 12, 1, 16, 30)
    assert ahora.tzinfo is None                                   # naive: las comparaciones no cambian
    # Antes del corte de las 17:00 en Lima, mañana sí se ofrece (con la hora UTC se habría saltado).
    assert fr.ventana_de_plazo(ahora)[0] == date(2026, 12, 2)
    assert fr.ventana_de_plazo(datetime(2026, 12, 1, 21, 30))[0] == date(2026, 12, 3)


def test_ahora_cruza_la_medianoche_hacia_atras(monkeypatch):
    # 03:00 UTC del miércoles todavía es martes 22:00 en Lima: «hoy» para la demo es el martes.
    monkeypatch.setattr(config, "_utc_ahora", lambda: datetime(2026, 12, 2, 3, 0, tzinfo=timezone.utc))
    assert config.ahora() == datetime(2026, 12, 1, 22, 0)


def test_el_contexto_y_el_backend_simulado_usan_el_reloj_de_config(monkeypatch, tmp_path):
    monkeypatch.setattr(config, "_utc_ahora", lambda: datetime(2026, 12, 1, 21, 30, tzinfo=timezone.utc))
    ctx = Contexto(api=PluzApiFake(), sesiones=Sesiones(str(tmp_path / "s.db")), decisor=DecisorReglas())
    assert ctx.ahora() == datetime(2026, 12, 1, 16, 30)
    assert ctx.api._ahora() == datetime(2026, 12, 1, 16, 30)
    assert ctx.sesiones.agregar(Sesion(telefono="987000001"), "pluz", "hola")["hora"] == "2026-12-01T16:30"


def test_main_usa_config_ahora(monkeypatch, tmp_path):
    monkeypatch.setattr(config, "OFFLINE", True)
    monkeypatch.setattr(config, "SESIONES_DB", str(tmp_path / "s.db"))
    ctx = main.construir_contexto()
    assert ctx.ahora is config.ahora and ctx.api._ahora is config.ahora


def test_app_tz_por_defecto():
    assert config.APP_TZ == "America/Lima"


# ------------------------------------------------------------------ DEMO_KEY
RUTAS_DEMO = [("/api/v1/assistant/reset", {}),
              ("/api/v1/assistant/rounds/reminder", {}),
              ("/api/v1/assistant/rounds/no-contact", {}),
              ("/api/v1/assistant/rounds/day-before", {}),
              ("/api/v1/assistant/rounds/visit-day", {"phone": "987000001"}),
              ("/api/v1/assistant/demo/visit-today", {"phone": "987000001"})]


@pytest.fixture
def cliente(tmp_path, monkeypatch):
    ahora = lambda: datetime(2026, 12, 1, 10, 0)
    ctx = Contexto(api=PluzApiFake(ahora=ahora), sesiones=Sesiones(str(tmp_path / "s.db")),
                   decisor=DecisorReglas(), ahora=ahora)
    monkeypatch.setattr(main, "CTX", ctx)
    return TestClient(main.app)


@pytest.mark.parametrize("ruta,params", RUTAS_DEMO)
def test_sin_demo_key_las_rutas_de_demo_siguen_abiertas(cliente, monkeypatch, ruta, params):
    monkeypatch.delenv("DEMO_KEY", raising=False)
    r = cliente.post(ruta, params=params)
    assert r.status_code != 401
    assert r.status_code in (200, 404)             # visit-today sin cita: 404, no 401


@pytest.mark.parametrize("ruta,params", RUTAS_DEMO)
def test_con_demo_key_exigen_el_header(cliente, monkeypatch, ruta, params):
    monkeypatch.setenv("DEMO_KEY", "clave-sintetica")
    assert cliente.post(ruta, params=params).status_code == 401
    r = cliente.post(ruta, params=params, headers={"X-Demo-Key": "otra"})
    assert r.status_code == 401 and r.json()["detail"]["error"] == "demo_key_invalida"
    r = cliente.post(ruta, params=params, headers={"X-Demo-Key": "clave-sintetica"})
    assert r.status_code in (200, 404)


def test_demo_key_no_toca_las_rutas_del_cliente_ni_del_backend(cliente, monkeypatch):
    monkeypatch.setenv("DEMO_KEY", "clave-sintetica")
    assert cliente.get("/health").status_code == 200
    assert cliente.post("/api/v1/whatsapp/outbound", json={"phone": "987000001", "text": "hola"}).status_code == 204
    assert cliente.post("/api/v1/whatsapp/inbound", json={"phone": "987000001", "text": "hola"}).status_code == 200
    assert cliente.get("/api/v1/whatsapp/conversations").status_code == 200
