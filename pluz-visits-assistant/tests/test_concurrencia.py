"""El backend nos llama (POST /whatsapp/outbound) MIENTRAS nuestro turno sigue abierto.

Casos: el saliente llega en medio del turno (reentrada) y no se pierde; llega desde otro hilo mientras el turno
espera al backend; el saliente nunca llama al backend; y reprogramar o cancelar no repiten lo que el backend ya dijo.
"""
import sqlite3
import threading
from datetime import datetime

import pytest

from app.agentes import Contexto, atender, iniciar_solicitud, registrar_saliente
from app.decisor import DecisorReglas
from app.pluz_api_fake import PluzApiFake
from app.sesiones import Sesiones

TEL = "987000001"
AHORA = datetime(2026, 12, 1, 10, 0)
DATOS = {"customerName": "Ana Prueba", "customerPhone": TEL, "street": "Av. Ficticia 100, Comas",
         "district": "Comas", "latitude": -11.941, "longitude": -77.053}


class ApiQueLlamaAlBackendPorDentro(PluzApiFake):
    """Imita el backend: al cancelar, manda su propio WhatsApp al asistente antes de contestar."""

    def __init__(self):
        super().__init__(ahora=lambda: AHORA)
        self.ctx = None
        self.alCancelar = None

    def cancel(self, cita_id):
        resultado = super().cancel(cita_id)
        if self.alCancelar:
            self.alCancelar(cita_id)
        return resultado


class ApiQueBloquea(PluzApiFake):
    """Se detiene dentro de cancel() hasta que otro hilo haya entregado un saliente."""

    def __init__(self):
        super().__init__(ahora=lambda: AHORA)
        self.entro = threading.Event()
        self.soltar = threading.Event()

    def cancel(self, cita_id):
        resultado = super().cancel(cita_id)
        self.entro.set()
        assert self.soltar.wait(timeout=5), "el saliente no llegó mientras el turno esperaba"
        return resultado


def ctx_con(tmp_path, api):
    return Contexto(api=api, sesiones=Sesiones(str(tmp_path / "s.db")), decisor=DecisorReglas(),
                    llm=None, vision=None, ahora=lambda: AHORA)


def con_cita(ctx):
    _, c = iniciar_solicitud(ctx, DATOS)
    c = atender(c, TEL, {"tipo": "boton", "id": "idi:ESPANOL"})
    c = atender(c, TEL, {"tipo": "boton", "id": "dir:ok"})
    c = atender(c, TEL, {"tipo": "boton", "id": "med:adentro"})
    primera = next(b["id"] for b in c.respuestas[-1]["buttons"] if b["id"].startswith("fr:"))
    c = atender(c, TEL, {"tipo": "boton", "id": primera})
    return c, ctx.sesiones.obtener(TEL).cita_id


def test_saliente_en_medio_del_turno_no_se_pierde(tmp_path):
    api = ApiQueLlamaAlBackendPorDentro()
    ctx = ctx_con(tmp_path, api)
    c, cita_id = con_cita(ctx)
    api.ctx = c
    api.alCancelar = lambda _id: registrar_saliente(c, TEL, "Listo, Ana, tu visita fue cancelada.")
    c = atender(c, TEL, {"tipo": "texto", "texto": "Quiero cancelar mi visita"})
    c = atender(c, TEL, {"tipo": "boton", "id": "cancel:si"})
    historial = ctx.sesiones.obtener(TEL).historial
    assert any(m["de"] == "pluz" and "fue cancelada" in m["texto"] for m in historial)
    assert api.get(cita_id)["status"] == "CANCELADO"


def test_saliente_desde_otro_hilo_mientras_el_turno_espera_al_backend(tmp_path):
    api = ApiQueBloquea()
    ctx = ctx_con(tmp_path, api)
    c, cita_id = con_cita(ctx)
    c = atender(c, TEL, {"tipo": "texto", "texto": "Quiero cancelar mi visita"})

    turno = threading.Thread(target=atender, args=(c, TEL, {"tipo": "boton", "id": "cancel:si"}))
    turno.start()
    assert api.entro.wait(timeout=5)                 # el turno está parado dentro del backend
    # Desde otro hilo llega el saliente del backend: debe entrar sin esperar al turno.
    ctx_hilo = ctx_con(tmp_path, api)
    assert registrar_saliente(ctx_hilo, TEL, "Listo, Ana, tu visita fue cancelada.", origen="pluz")
    api.soltar.set()
    turno.join(timeout=5)
    assert not turno.is_alive()

    historial = ctx.sesiones.obtener(TEL).historial
    assert any(m["de"] == "pluz" and "fue cancelada" in m["texto"] for m in historial)
    assert api.get(cita_id)["status"] == "CANCELADO"


def test_saliente_nunca_llama_al_backend(tmp_path):
    class SinLlamadas(PluzApiFake):
        def by_phone(self, telefono):
            raise AssertionError("el saliente no debe consultar al backend")
    ctx = ctx_con(tmp_path, SinLlamadas(ahora=lambda: AHORA))
    assert registrar_saliente(ctx, "987999999", "hola") is False


def test_reprogramar_no_repite_lo_que_dice_el_backend(tmp_path):
    api = PluzApiFake(ahora=lambda: AHORA)
    ctx = ctx_con(tmp_path, api)
    c, cita_id = con_cita(ctx)
    c = atender(c, TEL, {"tipo": "texto", "texto": "Uy, mañana no voy a poder. ¿Se puede el jueves en la tarde?"})
    primera = next(b["id"] for b in c.respuestas[-1]["buttons"] if b["id"].startswith("fr:"))
    c = atender(c, TEL, {"tipo": "boton", "id": primera})
    texto = c.respuestas[-1]["text"]
    assert "quedó para el" not in texto and "reprogram" not in texto.lower()
    assert "código" in texto                          # lo que el backend no dice
    assert api.get(cita_id)["status"] == "REPROGRAMADO"


def test_cancelar_no_repite_lo_que_dice_el_backend(tmp_path):
    api = PluzApiFake(ahora=lambda: AHORA)
    ctx = ctx_con(tmp_path, api)
    c, cita_id = con_cita(ctx)
    c = atender(c, TEL, {"tipo": "texto", "texto": "Quiero cancelar mi visita"})
    c = atender(c, TEL, {"tipo": "boton", "id": "cancel:si"})
    assert "cancelamos" not in c.respuestas[-1]["text"]
    assert api.get(cita_id)["status"] == "CANCELADO"


def test_sqlite_en_modo_wal(tmp_path):
    ruta = tmp_path / "w.db"
    Sesiones(str(ruta))
    with sqlite3.connect(ruta) as con:
        assert con.execute("PRAGMA journal_mode").fetchone()[0].lower() == "wal"
