"""El cliente HTTP contra un backend simulado con httpx.MockTransport (sin red)."""
import inspect
import json
from datetime import date, datetime

import httpx
import pytest

from app.pluz_api import ErrorBackend, PluzApiClient, ReglaNegocio
from app.pluz_api_fake import PluzApiFake

BASE = "http://backend.test/api/v1"


def cliente(handler):
    return PluzApiClient(BASE, "asistente", "clave-sintetica", transport=httpx.MockTransport(handler))


def login_ok(req):
    return httpx.Response(200, json={"token": "T1", "role": "ASSISTANT"})


def test_login_se_cachea_y_se_manda_el_bearer():
    vistos = []

    def handler(req):
        vistos.append((req.method, req.url.path, req.headers.get("authorization")))
        if req.url.path.endswith("/sign-in"):
            return login_ok(req)
        return httpx.Response(200, json=[])

    api = cliente(handler)
    api.availability("PANAMERICANA", date(2026, 12, 3), 3)
    api.availability("PANAMERICANA", date(2026, 12, 3), 3)
    logins = [v for v in vistos if v[1].endswith("/sign-in")]
    assert len(logins) == 1                                  # el token se reutiliza
    assert all(v[2] == "Bearer T1" for v in vistos if not v[1].endswith("/sign-in"))


def test_401_reentra_una_vez_y_reintenta():
    tokens = iter(["viejo", "nuevo"])
    estado = {"n": 0}

    def handler(req):
        if req.url.path.endswith("/sign-in"):
            return httpx.Response(200, json={"token": next(tokens)})
        estado["n"] += 1
        if req.headers["authorization"] == "Bearer viejo":
            return httpx.Response(401, json={"message": "expirado"})
        return httpx.Response(200, json={"id": 7, "status": "CONFIRMADO"})

    api = cliente(handler)
    assert api.get(7)["id"] == 7
    assert estado["n"] == 2


def test_rechazo_de_negocio_lleva_el_mensaje_del_backend():
    def handler(req):
        if req.url.path.endswith("/sign-in"):
            return login_ok(req)
        return httpx.Response(409, json={"status": 409, "message": "Sin cupo en esa franja"})

    with pytest.raises(ReglaNegocio) as e:
        cliente(handler).confirm_schedule(3, date(2026, 12, 3), 9, 11)
    assert e.value.mensaje == "Sin cupo en esa franja"
    assert e.value.status == 409


def test_5xx_y_caida_del_backend_son_error_backend():
    def handler_500(req):
        if req.url.path.endswith("/sign-in"):
            return login_ok(req)
        return httpx.Response(500, json={"message": "boom"})

    with pytest.raises(ErrorBackend):
        cliente(handler_500).get(1)

    def caido(req):
        raise httpx.ConnectError("sin conexión", request=req)

    with pytest.raises(ErrorBackend):
        cliente(caido).get(1)


def test_ping_devuelve_false_si_no_hay_backend():
    def caido(req):
        raise httpx.ConnectError("sin conexión", request=req)

    assert cliente(caido).ping() is False


def test_payloads_de_las_acciones_coinciden_con_la_api():
    enviados = {}

    def handler(req):
        if req.url.path.endswith("/sign-in"):
            return login_ok(req)
        if req.content:
            enviados[(req.method, req.url.path)] = json.loads(req.content)
        if req.url.path.endswith("/customer-messages"):
            return httpx.Response(201, json={"id": 1})
        if req.method == "GET" and req.url.path.endswith("/availability"):
            enviados["params"] = dict(req.url.params)
            return httpx.Response(200, json=[])
        return httpx.Response(200, json={"id": 3})

    api = cliente(handler)
    api.availability("COLONIAL", date(2026, 12, 3), 5)
    api.confirm_schedule(3, date(2026, 12, 3), 9, 11)
    api.update_address(3, reference="Portón negro", latitude=None, longitude=None)
    api.register_photo(3, "FACHADA", "REVISADA_IA", nota="ok")
    api.customer_message(3, "Hola")
    api.cancel(3)

    assert enviados["params"] == {"zone": "COLONIAL", "from": "2026-12-03", "days": "5"}
    assert enviados[("PATCH", "/api/v1/appointments/3/schedule-confirmation")] == {
        "visitDate": "2026-12-03", "windowStart": "09:00:00", "windowEnd": "11:00:00"}
    assert enviados[("PATCH", "/api/v1/appointments/3/address")] == {"reference": "Portón negro"}
    assert enviados[("POST", "/api/v1/appointments/3/photos")]["type"] == "FACHADA"
    assert enviados[("POST", "/api/v1/assistant/visits/3/customer-messages")] == {"text": "Hola"}


def test_fake_y_cliente_tienen_la_misma_interfaz():
    metodos = [n for n, f in inspect.getmembers(PluzApiClient, inspect.isfunction)
               if not n.startswith("_") and n not in ("cerrar", "ping")]
    for nombre in metodos:
        assert hasattr(PluzApiFake, nombre), f"falta {nombre} en el fake"
        firma_real = list(inspect.signature(getattr(PluzApiClient, nombre)).parameters)[1:]
        firma_fake = list(inspect.signature(getattr(PluzApiFake, nombre)).parameters)[1:]
        assert firma_real == firma_fake, f"firmas distintas en {nombre}: {firma_real} vs {firma_fake}"


def test_fake_disponibilidad_cupo_y_chat():
    ahora = datetime(2026, 12, 1, 10, 0)            # martes 1 de diciembre, 10:00
    f = PluzApiFake(ahora=lambda: ahora)
    slots = f.availability("PANAMERICANA", date(2026, 12, 2), 3)
    fechas = {s["visitDate"] for s in slots}
    assert fechas and fechas <= {"2026-12-02", "2026-12-03", "2026-12-04"}      # miércoles, jueves y viernes
    cita = f.schedule({"customerName": "Ana Prueba", "customerPhone": "987000001", "street": "Av. Ficticia 100",
                       "zone": "PANAMERICANA", "latitude": -11.9, "longitude": -77.0,
                       "visitDate": "2026-12-02", "windowStart": "09:00:00", "windowEnd": "11:00:00"})
    assert cita["status"] == "CONFIRMADO"
    with pytest.raises(ReglaNegocio):
        f.customer_message(cita["id"], "hola")       # chat cerrado
    f.abrir_chat(cita["id"])
    assert f.customer_message(cita["id"], "hola")["body"] == "hola"


def test_fake_no_deja_pasar_fechas_ni_ventanas_fuera_de_regla():
    ahora = datetime(2026, 12, 1, 10, 0)
    f = PluzApiFake(ahora=lambda: ahora)
    base = {"customerName": "X", "customerPhone": "987000002", "street": "s", "zone": "COLONIAL",
            "latitude": -11.9, "longitude": -77.0}
    with pytest.raises(ReglaNegocio):
        f.schedule({**base, "visitDate": "2026-12-05", "windowStart": "09:00:00", "windowEnd": "11:00:00"})  # sábado
    with pytest.raises(ReglaNegocio):
        f.schedule({**base, "visitDate": "2026-12-02", "windowStart": "08:00:00", "windowEnd": "10:00:00"})  # ventana inexistente
