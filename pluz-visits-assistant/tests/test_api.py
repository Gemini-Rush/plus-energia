"""Endpoints de §4 con TestClient. El contexto es el de pruebas: backend en memoria y SQLite temporal."""
from datetime import datetime

import pytest
from fastapi.testclient import TestClient

from app import main
from app.agentes import Contexto
from app.decisor import DecisorReglas
from app.pluz_api_fake import PluzApiFake
from app.sesiones import Sesiones

AHORA = datetime(2026, 12, 1, 10, 0)
TEL = "987000001"
SOLICITUD = {"customerName": "Ana Prueba", "customerPhone": "987 000 001", "street": "Av. Ficticia 100",
             "district": "Comas", "latitude": -11.941, "longitude": -77.053}


@pytest.fixture
def cliente(tmp_path, monkeypatch):
    ctx = Contexto(api=PluzApiFake(ahora=lambda: AHORA), sesiones=Sesiones(str(tmp_path / "s.db")),
                   decisor=DecisorReglas(), llm=None, vision=None, ahora=lambda: AHORA)
    monkeypatch.setattr(main, "CTX", ctx)
    return TestClient(main.app)


def solicitar(cliente, idioma="ESPANOL", **cambios):
    """Solicitud y elección de idioma. Devuelve la respuesta de la solicitud."""
    r = cliente.post("/api/v1/assistant/requests", json={**SOLICITUD, **cambios})
    if r.status_code == 201 and idioma:
        cliente.post("/api/v1/whatsapp/inbound", json={"phone": TEL, "buttonId": f"idi:{idioma}"})
    return r


def botones(resp):
    return [b["id"] for b in resp.json()["replies"][-1]["buttons"]]


def test_salud(cliente):
    r = cliente.get("/health")
    assert r.status_code == 200
    body = r.json()
    assert body["ok"] is True and body["backend"] == "up" and body["decider"] == "reglas"


def test_solicitud_valida_saluda_y_pregunta_idioma(cliente):
    r = solicitar(cliente, idioma=None)
    assert r.status_code == 201
    body = r.json()
    assert body["phone"] == TEL
    assert "¿En qué idioma prefieres que te atendamos?" in body["replies"][0]["text"]
    assert [b["label"] for b in body["replies"][0]["buttons"]] == ["Español", "Quechua", "English"]
    assert body["trace"]
    r = cliente.post("/api/v1/whatsapp/inbound", json={"phone": TEL, "buttonId": "idi:ESPANOL"})
    assert "[mapa] Av. Ficticia 100" in r.json()["replies"][-1]["text"]
    assert botones(r) == ["dir:ok", "dir:no"]


def test_telefono_invalido_no_se_envia_nada(cliente):
    r = solicitar(cliente, customerPhone="123456789")
    assert r.status_code == 422
    assert r.json()["detail"]["error"] == "telefono_invalido"
    assert main.CTX.sesiones.obtener("123456789") is None


def test_distrito_no_atendido(cliente):
    r = solicitar(cliente, district="Miraflores")
    assert r.status_code == 422 and r.json()["detail"]["error"] == "zona_no_atendida"


def test_flujo_por_botones_y_texto(cliente):
    solicitar(cliente)
    r = cliente.post("/api/v1/whatsapp/inbound", json={"phone": TEL, "buttonId": "dir:ok"})
    assert r.status_code == 200
    assert r.json()["replies"][-1]["buttons"][0]["id"] == "med:afuera"
    r = cliente.post("/api/v1/whatsapp/inbound", json={"phone": TEL, "buttonId": "med:adentro"})
    fr = [i for i in botones(r) if i.startswith("fr:")]
    assert fr
    r = cliente.post("/api/v1/whatsapp/inbound", json={"phone": TEL, "buttonId": fr[0]})
    textos = [x["text"] for x in r.json()["replies"]]
    assert "quedó para el" in textos[0] and "foto de la fachada" in textos[-1]
    conv = cliente.get(f"/api/v1/whatsapp/conversations/{TEL}").json()
    assert conv["appointment"]["status"] == "CONFIRMADO"
    etiquetas = [m["texto"] for m in conv["messages"] if m["de"] == "cliente"]
    assert "Sí, es ahí" in etiquetas                     # el botón se guarda con su etiqueta


def test_inbound_con_telefono_invalido_y_sin_mensaje(cliente):
    assert cliente.post("/api/v1/whatsapp/inbound", json={"phone": "12", "text": "hola"}).status_code == 422
    solicitar(cliente)
    assert cliente.post("/api/v1/whatsapp/inbound", json={"phone": TEL}).status_code == 422


def test_inbound_sin_sesion_responde_con_aviso(cliente):
    r = cliente.post("/api/v1/whatsapp/inbound", json={"phone": "987999999", "text": "hola"})
    assert r.status_code == 200
    assert "No encontramos una visita" in r.json()["replies"][0]["text"]


def test_ubicacion_y_foto_por_inbound(cliente):
    solicitar(cliente)
    r = cliente.post("/api/v1/whatsapp/inbound", json={"phone": TEL, "location": {"latitude": -11.94, "longitude": -77.05}})
    textos = [x["text"] for x in r.json()["replies"]]
    assert r.status_code == 200 and any("guardé tu ubicación" in t for t in textos)
    assert textos[-1].startswith("¿Dónde irá el medidor")          # luego sigue la conversación
    r = cliente.post("/api/v1/whatsapp/inbound", json={"phone": TEL, "imageBase64": "AAAA", "imageType": "FACHADA"})
    assert r.status_code == 200 and r.json()["replies"]


def test_outbound_entra_al_historial_con_su_origen(cliente):
    solicitar(cliente)
    r = cliente.post("/api/v1/whatsapp/outbound", json={"phone": TEL, "text": "Tu visita fue asignada.",
                                                       "sentAt": "2026-12-01T10:00:00"})
    assert r.status_code == 204
    r = cliente.post("/api/v1/whatsapp/outbound", json={"phone": TEL, "text": "Ya voy.", "origen": "tecnico"})
    assert r.status_code == 204
    mensajes = cliente.get(f"/api/v1/whatsapp/conversations/{TEL}").json()["messages"]
    assert [(m["de"], m["texto"]) for m in mensajes[-2:]] == [("pluz", "Tu visita fue asignada."),
                                                             ("tecnico", "Ya voy.")]


def test_outbound_sin_sesion_responde_204_sin_guardar(cliente):
    r = cliente.post("/api/v1/whatsapp/outbound", json={"phone": "987999999", "text": "hola"})
    assert r.status_code == 204


def test_conversaciones_listado_y_detalle(cliente):
    solicitar(cliente)
    lista = cliente.get("/api/v1/whatsapp/conversations").json()
    assert lista[0]["phone"] == TEL and lista[0]["status"] == "SIN_CITA"
    assert cliente.get("/api/v1/whatsapp/conversations/987999999").status_code == 404


def test_rondas_devuelven_afectados(cliente):
    solicitar(cliente)
    assert cliente.post("/api/v1/assistant/rounds/reminder").json() == {"affected": [TEL]}
    assert cliente.post("/api/v1/assistant/rounds/no-contact").json() == {"affected": []}   # sin horarios ofrecidos


def test_reset_borra_las_conversaciones(cliente):
    solicitar(cliente)
    assert cliente.post("/api/v1/assistant/reset").json()["ok"] is True
    assert cliente.get("/api/v1/whatsapp/conversations").json() == []
