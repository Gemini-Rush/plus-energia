"""Sesiones de conversación en SQLite (data/sesiones.db), en modo WAL.

- sesiones: estado de la conversación por teléfono (datos, esperando, franjas ofrecidas).
- mensajes: historial en filas propias, solo INSERT. Así un mensaje que llega del backend (outbound)
  mientras un turno del cliente sigue abierto nunca se pierde al guardar el estado del turno.
Transacciones cortas, una conexión por operación. El estado de la cita NUNCA se guarda aquí.
"""
from __future__ import annotations

import json
import sqlite3
from contextlib import closing
from dataclasses import asdict, dataclass, field, fields
from datetime import datetime
from pathlib import Path

MAX_HISTORIAL = 300


@dataclass
class Sesion:
    telefono: str
    nombre: str = ""
    distrito: str = ""
    zona: str = ""
    calle: str = ""
    referencia: str | None = None          # referencia escrita por el cliente ("No es ahí")
    latitud: float | None = None           # ubicación compartida por WhatsApp
    longitud: float | None = None
    direccion_confirmada: bool = False
    medidor: str | None = None             # afuera | adentro | nose
    cita_id: int | None = None             # se llena al crear la cita en el backend
    esperando: str | None = None           # idioma | direccion | direccion_ref | medidor | franja | cancelar
                                           # | foto_fachada | tarde
    idioma: str | None = None              # ESPANOL | QUECHUA | INGLES (se manda como language al backend)
    oferta: dict | None = None             # horario liberado ofrecido para adelantar {visitDate, windowStart, windowEnd}
    ofrecidas: list[dict] = field(default_factory=list)   # franjas ofrecidas: {visitDate, windowStart, windowEnd}
    con_asesor: bool = False
    motivo_asesor: str | None = None
    cancelada: bool = False
    rondas: int = 0                        # recordatorios enviados
    historial: list[dict] = field(default_factory=list)   # {de, texto, botones, hora, tipo, datos}; tabla mensajes

    def sin_respuesta(self) -> bool:
        """True si el último mensaje fue del asistente o de Pluz y el cliente no ha contestado."""
        return bool(self.historial) and self.historial[-1]["de"] in ("asistente", "pluz", "tecnico")

    def a_dict(self) -> dict:
        datos = asdict(self)
        datos.pop("historial")                 # el historial no va en la fila de estado
        return datos

    @classmethod
    def desde_dict(cls, datos: dict) -> "Sesion":
        campos = {f.name for f in fields(cls)}
        return cls(**{k: v for k, v in datos.items() if k in campos})


class Sesiones:
    def __init__(self, ruta: str):
        self.ruta = ruta
        Path(ruta).parent.mkdir(parents=True, exist_ok=True)
        with closing(self._conectar()) as con:
            con.execute("PRAGMA journal_mode=WAL")          # lectores y escritores no se bloquean
        with closing(self._conectar()) as con, con:
            con.execute("CREATE TABLE IF NOT EXISTS sesiones ("
                        "telefono TEXT PRIMARY KEY, datos TEXT NOT NULL, actualizada TEXT NOT NULL)")
            con.execute("CREATE TABLE IF NOT EXISTS mensajes ("
                        "id INTEGER PRIMARY KEY AUTOINCREMENT, telefono TEXT NOT NULL, de TEXT NOT NULL, "
                        "texto TEXT NOT NULL, botones TEXT NOT NULL, hora TEXT NOT NULL)")
            con.execute("CREATE INDEX IF NOT EXISTS mensajes_por_telefono ON mensajes (telefono, id)")
            columnas = {f[1] for f in con.execute("PRAGMA table_info(mensajes)").fetchall()}
            for col in ("tipo", "datos"):                   # bases creadas antes de los mensajes enriquecidos
                if col not in columnas:
                    con.execute(f"ALTER TABLE mensajes ADD COLUMN {col} TEXT")

    def _conectar(self) -> sqlite3.Connection:
        con = sqlite3.connect(self.ruta, timeout=5)      # espera hasta 5 s si otra transacción escribe
        con.execute("PRAGMA busy_timeout=5000")
        return con

    def _historial(self, con: sqlite3.Connection, telefono: str) -> list[dict]:
        filas = con.execute("SELECT de, texto, botones, hora, tipo, datos FROM mensajes WHERE telefono = ? "
                            "ORDER BY id DESC LIMIT ?", (telefono, MAX_HISTORIAL)).fetchall()
        return [{"de": de, "texto": t, "botones": json.loads(b), "hora": h, "tipo": tipo,
                 "datos": json.loads(datos) if datos else None}
                for de, t, b, h, tipo, datos in reversed(filas)]

    def obtener(self, telefono: str) -> Sesion | None:
        with closing(self._conectar()) as con:
            fila = con.execute("SELECT datos FROM sesiones WHERE telefono = ?", (telefono,)).fetchone()
            if fila is None:
                return None
            ses = Sesion.desde_dict(json.loads(fila[0]))
            ses.historial = self._historial(con, telefono)
        return ses

    def agregar(self, sesion: Sesion, de: str, texto: str, botones: list[dict] | None = None,
                hora: str | None = None, tipo: str | None = None, datos: dict | None = None) -> dict:
        """Añade un mensaje al historial (INSERT, sin tocar el estado de la sesión).

        tipo: clase del mensaje saliente del backend (p. ej. ON_THE_WAY); datos: lo que se extrajo de él."""
        m = {"de": de, "texto": texto, "botones": botones or [],
             "hora": hora or datetime.now().isoformat(timespec="minutes"), "tipo": tipo, "datos": datos}
        with closing(self._conectar()) as con, con:
            con.execute("INSERT INTO mensajes (telefono, de, texto, botones, hora, tipo, datos) "
                        "VALUES (?, ?, ?, ?, ?, ?, ?)",
                        (sesion.telefono, m["de"], m["texto"], json.dumps(m["botones"], ensure_ascii=False),
                         m["hora"], tipo, json.dumps(datos, ensure_ascii=False) if datos else None))
        sesion.historial.append(m)
        del sesion.historial[:-MAX_HISTORIAL]
        return m

    def guardar(self, sesion: Sesion) -> None:
        """Guarda el estado (sin historial). Transacción corta."""
        with closing(self._conectar()) as con, con:
            con.execute("INSERT INTO sesiones (telefono, datos, actualizada) VALUES (?, ?, ?) "
                        "ON CONFLICT(telefono) DO UPDATE SET datos = excluded.datos, "
                        "actualizada = excluded.actualizada",
                        (sesion.telefono, json.dumps(sesion.a_dict(), ensure_ascii=False),
                         datetime.now().isoformat(timespec="seconds")))

    def todas(self) -> list[Sesion]:
        with closing(self._conectar()) as con:
            telefonos = [f[0] for f in con.execute(
                "SELECT telefono FROM sesiones ORDER BY actualizada DESC").fetchall()]
        return [s for s in (self.obtener(t) for t in telefonos) if s is not None]

    def borrar_todas(self) -> None:
        with closing(self._conectar()) as con, con:
            con.execute("DELETE FROM sesiones")
            con.execute("DELETE FROM mensajes")
