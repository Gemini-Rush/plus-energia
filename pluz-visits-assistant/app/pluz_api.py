"""Cliente HTTP del backend Spring (pluz-visits-web-services). Es la única puerta para tocar una cita.

Login con JWT del usuario de servicio "asistente" (cacheado; si llega un 401 se vuelve a entrar una vez).
Los rechazos de negocio (estado, cupo, plazo, teléfono) llegan como ReglaNegocio con el mensaje del backend.
Si el backend no responde o da 5xx, ErrorBackend.

Misma interfaz que pluz_api_fake.PluzApiFake: si cambias un método aquí, cámbialo allá.
"""
from __future__ import annotations

from datetime import date
from typing import Any

import httpx


class ReglaNegocio(Exception):
    """El backend rechazó la acción. `mensaje` es el texto del backend (ya en español)."""

    def __init__(self, mensaje: str, status: int | None = None):
        super().__init__(mensaje)
        self.mensaje = mensaje
        self.status = status


class ErrorBackend(Exception):
    """El backend no está disponible o respondió algo que no esperábamos."""


def _hora(h: int) -> str:
    return f"{h:02d}:00:00"


def _mensaje_error(r: httpx.Response) -> str:
    try:
        cuerpo = r.json()
    except ValueError:
        return f"Error {r.status_code}"
    if isinstance(cuerpo, dict):
        return str(cuerpo.get("message") or cuerpo.get("error") or f"Error {r.status_code}")
    return f"Error {r.status_code}"


class PluzApiClient:
    def __init__(self, base_url: str, usuario: str, clave: str,
                 transport: httpx.BaseTransport | None = None, timeout: float = 5.0):
        self.base_url = base_url.rstrip("/")
        self._usuario = usuario
        self._clave = clave
        self._token: str | None = None
        self._http = httpx.Client(base_url=self.base_url, timeout=timeout, transport=transport)

    # ------------------------------------------------------------------ transporte
    def _entrar(self) -> None:
        try:
            r = self._http.post("/authentication/sign-in",
                                json={"username": self._usuario, "password": self._clave})
        except httpx.HTTPError as e:
            raise ErrorBackend(f"no hay conexión con el backend ({type(e).__name__})") from e
        if r.status_code != 200:
            raise ErrorBackend(f"login del asistente rechazado ({r.status_code})")
        self._token = r.json()["token"]

    def _pedir(self, metodo: str, ruta: str, *, json: Any = None, params: dict | None = None,
               reintento: bool = True) -> Any:
        if self._token is None:
            self._entrar()
        try:
            r = self._http.request(metodo, ruta, json=json, params=params,
                                   headers={"Authorization": f"Bearer {self._token}"})
        except httpx.HTTPError as e:
            raise ErrorBackend(f"no hay conexión con el backend ({type(e).__name__})") from e
        if r.status_code == 401:
            self._token = None
            if reintento:
                return self._pedir(metodo, ruta, json=json, params=params, reintento=False)
            raise ErrorBackend("autenticación del asistente rechazada")
        if 400 <= r.status_code < 500:
            raise ReglaNegocio(_mensaje_error(r), r.status_code)
        if r.status_code >= 500:
            raise ErrorBackend(f"backend con error {r.status_code}")
        if r.status_code == 204 or not r.content:
            return None
        return r.json()

    # ------------------------------------------------------------------ salud
    def ping(self) -> bool:
        """True si el backend responde y el login del asistente funciona."""
        try:
            self._token = None
            self._entrar()
            return True
        except (ErrorBackend, ReglaNegocio):
            return False

    # ------------------------------------------------------------------ disponibilidad y citas
    def availability(self, zona: str, desde: date, dias: int = 3) -> list[dict]:
        """B1. Franjas con cupo: [{visitDate, windowStart, windowEnd, capacity, booked, available}]."""
        return self._pedir("GET", "/assistant/availability",
                           params={"zone": zona, "from": desde.isoformat(), "days": dias}) or []

    def schedule(self, datos: dict) -> dict:
        """Crea la cita. Sin visitDate queda PENDIENTE; con fecha y ventana, CONFIRMADO."""
        return self._pedir("POST", "/appointments", json=datos)

    def get(self, cita_id: int) -> dict:
        return self._pedir("GET", f"/appointments/{cita_id}")

    def by_phone(self, telefono: str) -> list[dict]:
        """B3. Citas abiertas de ese teléfono, la más reciente primero."""
        return self._pedir("GET", "/assistant/appointments", params={"phone": telefono}) or []

    def _ventana(self, fecha: date, inicio: int, fin: int) -> dict:
        return {"visitDate": fecha.isoformat(), "windowStart": _hora(inicio), "windowEnd": _hora(fin)}

    def confirm_schedule(self, cita_id: int, fecha: date, inicio: int, fin: int) -> dict:
        return self._pedir("PATCH", f"/appointments/{cita_id}/schedule-confirmation",
                           json=self._ventana(fecha, inicio, fin))

    def reschedule(self, cita_id: int, fecha: date, inicio: int, fin: int) -> dict:
        return self._pedir("PATCH", f"/appointments/{cita_id}/reschedule",
                           json=self._ventana(fecha, inicio, fin))

    def mark_not_contacted(self, cita_id: int, offered_dates: str) -> dict:
        return self._pedir("PATCH", f"/appointments/{cita_id}/no-contact",
                           json={"offeredDates": offered_dates})

    def cancel(self, cita_id: int) -> dict:
        return self._pedir("PATCH", f"/appointments/{cita_id}/cancellation")

    def update_address(self, cita_id: int, reference: str | None = None,
                       latitude: float | None = None, longitude: float | None = None) -> dict:
        """B2. Solo se envían los campos que cambian; latitud y longitud van juntas."""
        cuerpo = {k: v for k, v in {"reference": reference, "latitude": latitude,
                                    "longitude": longitude}.items() if v is not None}
        return self._pedir("PATCH", f"/appointments/{cita_id}/address", json=cuerpo)

    def register_photo(self, cita_id: int, tipo: str, revision: str,
                       url: str | None = None, nota: str | None = None) -> dict:
        """tipo: FACHADA | MEDIDOR. revision: REVISADA_IA | RECHAZADA_IA."""
        return self._pedir("POST", f"/appointments/{cita_id}/photos",
                           json={"type": tipo, "reviewStatus": revision, "url": url, "note": nota})

    def customer_message(self, cita_id: int, texto: str) -> dict:
        """Texto del cliente que se reenvía al técnico (solo con el chat abierto)."""
        return self._pedir("POST", f"/assistant/visits/{cita_id}/customer-messages", json={"text": texto})

    def notifications(self, cita_id: int) -> list[dict]:
        return self._pedir("GET", f"/appointments/{cita_id}/notifications") or []

    def cerrar(self) -> None:
        self._http.close()
