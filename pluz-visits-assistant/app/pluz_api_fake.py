"""Backend en memoria con LA MISMA interfaz que PluzApiClient. Se usa en tests y con OFFLINE=1.

Reglas mínimas, en espejo del backend: estados y transiciones, ventanas fijas de lunes a viernes,
cupo por zona y franja, chat con el técnico solo abierto. Datos 100 % sintéticos.
Los métodos asignar_tecnico y abrir_chat simulan lo que hace el contratista y la app del técnico.
"""
from __future__ import annotations

from datetime import date, datetime, timedelta
from typing import Callable

from . import config
from .pluz_api import ErrorBackend, ReglaNegocio

BLOQUES = [(9, 11), (11, 13), (14, 16), (16, 18)]
CAPACIDAD_POR_ZONA = {"PANAMERICANA": 2, "COLONIAL": 2, "NORTE_CHICO": 1}   # técnicos sintéticos
VISITAS_POR_TECNICO_Y_FRANJA = 1
ETIQUETAS = {
    "PENDIENTE": "Pendiente", "CONFIRMADO": "Confirmado", "REPROGRAMADO": "Reprogramado",
    "NO_CONTACTADO": "No contactado", "CANCELADO": "Cancelado", "ATENDIENDO": "Atendiendo",
    "ATENDIDO": "Atendido", "AUSENTE": "Cliente ausente",
}
REPROGRAMABLES = {"PENDIENTE", "CONFIRMADO", "REPROGRAMADO"}
CERRADOS = {"ATENDIDO", "AUSENTE", "CANCELADO"}


def _solo_digitos(t: str) -> str:
    return "".join(ch for ch in t if ch.isdigit())


def _hora(h) -> str:
    """Acepta 9 o '09:00:00' y devuelve la hora como int."""
    if isinstance(h, int):
        return h
    return int(str(h)[:2])


class PluzApiFake:
    def __init__(self, ahora: Callable[[], datetime] | None = None):
        self._ahora = ahora or config.ahora
        self._citas: dict[int, dict] = {}
        self._sig = 0
        self.notificaciones: list[dict] = []

    # ------------------------------------------------------------------ utilidades internas
    def _resource(self, c: dict) -> dict:
        estado = c["status"]
        programada = estado in ("CONFIRMADO", "REPROGRAMADO")
        return {
            "id": c["id"], "requestNumber": f"SOL-{c['id']:05d}", "status": estado,
            "statusLabel": ETIQUETAS[estado],
            "customer": {"fullName": c["nombre"], "maskedPhone": "***" + c["telefono"][-3:],
                         "language": c.get("idioma", "ESPANOL")},
            "address": {"street": c["calle"], "reference": c.get("referencia"), "district": c.get("distrito"),
                        "zone": c["zona"], "latitude": c.get("latitud"), "longitude": c.get("longitud")},
            "visitDate": c["fecha"].isoformat() if c.get("fecha") else None,
            "windowStart": f"{c['inicio']:02d}:00:00" if c.get("fecha") else None,
            "windowEnd": f"{c['fin']:02d}:00:00" if c.get("fecha") else None,
            "technicianId": c.get("tecnico_id"), "technicianName": c.get("tecnico"),
            "rescheduleCount": c.get("reprogramaciones", 0),
            "canReschedule": estado in REPROGRAMABLES,
            "chatOpen": bool(c.get("chat_abierto")) and estado not in CERRADOS,
            "visitCode": c.get("codigo"), "photos": c.get("fotos", []),
            # Igual que Appointment.photosSummary(): solo la fachada es obligatoria.
            "photosSummary": "Fotos listas" if any(f["type"] == "FACHADA" and f["reviewStatus"] == "REVISADA_IA"
                                                   for f in c.get("fotos", [])) else "Falta la foto de la fachada",
        }

    def _cita(self, cita_id: int) -> dict:
        if cita_id not in self._citas:
            raise ReglaNegocio("Cita no encontrada", 404)
        return self._citas[cita_id]

    def _ocupados(self, zona: str, fecha: date, inicio: int, excluir: int | None = None) -> int:
        return sum(1 for c in self._citas.values()
                   if c["zona"] == zona and c.get("fecha") == fecha and c["inicio"] == inicio
                   and c["id"] != excluir and c["status"] not in ("CANCELADO", "AUSENTE", "ATENDIDO"))

    def _validar_franja(self, zona: str, fecha: date, inicio: int, fin: int, excluir: int | None = None):
        if fecha.weekday() >= 5:
            raise ReglaNegocio("Solo atendemos de lunes a viernes")
        if (inicio, fin) not in BLOQUES:
            raise ReglaNegocio("Ventana no válida")
        if self._ocupados(zona, fecha, inicio, excluir) >= CAPACIDAD_POR_ZONA[zona] * VISITAS_POR_TECNICO_Y_FRANJA:
            raise ReglaNegocio("Sin cupo en esa franja")

    # ------------------------------------------------------------------ salud
    def ping(self) -> bool:
        return True

    # ------------------------------------------------------------------ B1 disponibilidad
    def availability(self, zona: str, desde: date, dias: int = 3) -> list[dict]:
        if zona not in CAPACIDAD_POR_ZONA:
            raise ReglaNegocio("Zona no atendida")
        if not 1 <= dias <= 14:
            raise ReglaNegocio("days debe estar entre 1 y 14")
        # Igual que AvailabilityCalculator: `dias` son días calendario, se saltan sábado y domingo,
        # los días pasados y los bloques que ya empezaron hoy.
        ahora = self._ahora()
        libres = []
        for i in range(dias):
            d = desde + timedelta(days=i)
            if d.weekday() >= 5 or d < ahora.date():
                continue
            for ini, fin in BLOQUES:
                if d == ahora.date() and datetime.combine(d, datetime.min.time()).replace(hour=ini) <= ahora:
                    continue
                cap = CAPACIDAD_POR_ZONA[zona] * VISITAS_POR_TECNICO_Y_FRANJA
                ocup = self._ocupados(zona, d, ini)
                if cap - ocup > 0:
                    libres.append({"visitDate": d.isoformat(), "windowStart": f"{ini:02d}:00:00",
                                   "windowEnd": f"{fin:02d}:00:00", "capacity": cap,
                                   "booked": ocup, "available": cap - ocup})
        return libres

    # ------------------------------------------------------------------ citas
    def schedule(self, datos: dict) -> dict:
        zona = datos["zone"]
        if zona not in CAPACIDAD_POR_ZONA:
            raise ReglaNegocio("Zona no atendida")
        if not (datos.get("latitude") is not None and datos.get("longitude") is not None):
            raise ReglaNegocio("Faltan coordenadas")
        fecha = inicio = fin = None
        if datos.get("visitDate"):
            fecha = date.fromisoformat(datos["visitDate"])
            inicio, fin = _hora(datos["windowStart"]), _hora(datos["windowEnd"])
            self._validar_franja(zona, fecha, inicio, fin)
        self._sig += 1
        digitos = _solo_digitos(datos.get("customerPhone", ""))
        self._citas[self._sig] = {
            "id": self._sig, "nombre": datos["customerName"], "telefono": digitos[-9:],
            "calle": datos["street"], "referencia": datos.get("reference"), "distrito": datos.get("district"),
            "zona": zona, "latitud": datos["latitude"], "longitud": datos["longitude"],
            "status": "CONFIRMADO" if fecha else "PENDIENTE", "fecha": fecha, "inicio": inicio, "fin": fin,
            "tecnico": None, "tecnico_id": None, "chat_abierto": False, "codigo": f"{4000 + self._sig:04d}",
            "idioma": datos.get("language") or "ESPANOL",
        }
        return self._resource(self._citas[self._sig])

    def get(self, cita_id: int) -> dict:
        return self._resource(self._cita(cita_id))

    def by_phone(self, telefono: str) -> list[dict]:
        digitos = _solo_digitos(telefono)[-9:]
        abiertas = [c for c in self._citas.values() if c["telefono"] == digitos and c["status"] not in CERRADOS]
        return [self._resource(c) for c in sorted(abiertas, key=lambda c: -c["id"])]

    def confirm_schedule(self, cita_id: int, fecha: date, inicio: int, fin: int) -> dict:
        c = self._cita(cita_id)
        if c["status"] not in ("PENDIENTE", "NO_CONTACTADO"):
            raise ReglaNegocio(f"No se puede confirmar una cita en estado {ETIQUETAS[c['status']]}")
        self._validar_franja(c["zona"], fecha, inicio, fin, excluir=cita_id)
        c.update(fecha=fecha, inicio=inicio, fin=fin, status="CONFIRMADO")
        return self._resource(c)

    def reschedule(self, cita_id: int, fecha: date, inicio: int, fin: int) -> dict:
        # Igual que AppointmentCommandServiceImpl + Appointment.reschedule: estado, fecha no pasada y fin > inicio.
        # El backend no exige los bloques fijos ni días hábiles al reprogramar (lo usa la demo «visita hoy»).
        c = self._cita(cita_id)
        if fecha < self._ahora().date():
            raise ReglaNegocio("La nueva fecha no puede estar en el pasado")
        if c["status"] not in REPROGRAMABLES:
            raise ReglaNegocio(f"La cita en estado {ETIQUETAS[c['status']]} no se puede reprogramar")
        if fin <= inicio:
            raise ReglaNegocio("Ventana no válida")
        c.update(fecha=fecha, inicio=inicio, fin=fin, status="REPROGRAMADO")
        c["reprogramaciones"] = c.get("reprogramaciones", 0) + 1
        return self._resource(c)

    def mark_not_contacted(self, cita_id: int, offered_dates: str) -> dict:
        c = self._cita(cita_id)
        if c["status"] != "PENDIENTE":
            raise ReglaNegocio("Solo una cita pendiente puede marcarse como no contactada")
        c["status"] = "NO_CONTACTADO"
        c["ofrecidas"] = offered_dates
        return self._resource(c)

    def cancel(self, cita_id: int) -> dict:
        c = self._cita(cita_id)
        if c["status"] in CERRADOS:
            raise ReglaNegocio(f"La cita ya está {ETIQUETAS[c['status']].lower()}")
        c["status"] = "CANCELADO"
        c["chat_abierto"] = False
        return self._resource(c)

    def update_address(self, cita_id: int, reference: str | None = None,
                       latitude: float | None = None, longitude: float | None = None) -> dict:
        c = self._cita(cita_id)
        if c["status"] in CERRADOS:
            raise ReglaNegocio("La cita ya está cerrada: no se puede cambiar la dirección")
        if (latitude is None) != (longitude is None):
            raise ReglaNegocio("La latitud y la longitud deben enviarse juntas")
        if reference is not None:
            c["referencia"] = reference
        if latitude is not None:
            c["latitud"], c["longitud"] = latitude, longitude
        return self._resource(c)

    def register_photo(self, cita_id: int, tipo: str, revision: str,
                       url: str | None = None, nota: str | None = None) -> dict:
        c = self._cita(cita_id)
        if c["status"] in CERRADOS:
            raise ReglaNegocio("La cita ya está cerrada")
        if tipo not in ("FACHADA", "MEDIDOR") or revision not in ("REVISADA_IA", "RECHAZADA_IA"):
            raise ReglaNegocio("Tipo o revisión de foto no válidos")
        c.setdefault("fotos", []).append({"type": tipo, "reviewStatus": revision, "note": nota})
        return self._resource(c)

    def customer_message(self, cita_id: int, texto: str) -> dict:
        c = self._cita(cita_id)
        if not self._resource(c)["chatOpen"]:
            raise ReglaNegocio("El chat con el técnico no está abierto")
        c.setdefault("mensajes_tecnico", []).append(texto)
        return {"id": len(c["mensajes_tecnico"]), "appointmentId": cita_id, "sender": "CUSTOMER",
                "body": texto, "sentAt": self._ahora().isoformat()}

    def notifications(self, cita_id: int) -> list[dict]:
        self._cita(cita_id)
        return [n for n in self.notificaciones if n["appointmentId"] == cita_id]

    # ------------------------------------------------------------------ simulación de otros actores
    def asignar_tecnico(self, cita_id: int, nombre: str, tecnico_id: int = 1) -> dict:
        """Lo que hace el contratista en su web. Deja la notificación al cliente."""
        c = self._cita(cita_id)
        if c["status"] not in ("CONFIRMADO", "REPROGRAMADO"):
            raise ErrorBackend("Primero hay que tener fecha confirmada")
        c.update(tecnico=nombre, tecnico_id=tecnico_id)
        self.notificaciones.append({"id": len(self.notificaciones) + 1, "appointmentId": cita_id,
                                    "kind": "TECHNICIAN_ASSIGNED",
                                    "text": f"Tu visita fue asignada. Te visitará {nombre}."})
        return self._resource(c)

    def abrir_chat(self, cita_id: int, abierto: bool = True) -> dict:
        """Lo que hace la app del técnico al iniciar la ruta del cliente."""
        c = self._cita(cita_id)
        c["chat_abierto"] = abierto
        return self._resource(c)
