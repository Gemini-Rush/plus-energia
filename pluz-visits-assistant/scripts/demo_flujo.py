"""Criterio de aceptación de §6 contra el backend REAL. Datos sintéticos.

Requisitos (dos terminales):
  1) backend:    cd pluz-visits-web-services
                 WHATSAPP_GATEWAY=http WHATSAPP_URL=http://localhost:8000/api/v1/whatsapp/outbound mvn spring-boot:run
  2) asistente:  cd pluz-visits-assistant
                 .venv\\Scripts\\python -m uvicorn app.main:app --port 8000
Luego:
  python scripts/demo_flujo.py

Variables opcionales: ASISTENTE_URL (http://localhost:8000), PLUZ_API_URL (http://localhost:8080/api/v1),
DEMO_CONTRATISTA_USER (marco.lara), DEMO_CONTRATISTA_CLAVE (la clave de demo del README del backend).
Sale con código 1 si algún paso falla. No imprime claves.
"""
from __future__ import annotations

import os
import sys
import time

import httpx

ASISTENTE = os.getenv("ASISTENTE_URL", "http://localhost:8000").rstrip("/")
PLUZ = os.getenv("PLUZ_API_URL", "http://localhost:8080/api/v1").rstrip("/")
CONTRATISTA_USER = os.getenv("DEMO_CONTRATISTA_USER", "marco.lara")
CONTRATISTA_CLAVE = os.getenv("DEMO_CONTRATISTA_CLAVE", "Pluz2026!")

TEL = "987000555"                                     # sintético
SOLICITUD = {"customerName": "Cliente Demo", "customerPhone": TEL, "street": "Av. Demo 123, Comas",
             "district": "Comas", "latitude": -11.941, "longitude": -77.053}

fallos = []

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")


def paso(nombre: str, ok: bool, detalle: str = "") -> None:
    print(f"[{'OK ' if ok else 'FALLA'}] {nombre}" + (f"  · {detalle}" if detalle and not ok else ""))
    if not ok:
        fallos.append(nombre)


def ids(resp: dict) -> list[str]:
    return [b["id"] for b in resp["replies"][-1]["buttons"]]


def entrar_contratista() -> dict:
    r = httpx.post(f"{PLUZ}/authentication/sign-in",
                   json={"username": CONTRATISTA_USER, "password": CONTRATISTA_CLAVE}, timeout=5)
    r.raise_for_status()
    return {"Authorization": f"Bearer {r.json()['token']}"}


def mensaje(payload: dict) -> dict:
    r = httpx.post(f"{ASISTENTE}/api/v1/whatsapp/inbound", json={"phone": TEL, **payload}, timeout=15)
    r.raise_for_status()
    return r.json()


def conversacion() -> dict:
    return httpx.get(f"{ASISTENTE}/api/v1/whatsapp/conversations/{TEL}", timeout=5).json()


def main() -> int:
    salud = httpx.get(f"{ASISTENTE}/health", timeout=5).json()
    paso("asistente arriba y con backend", salud.get("backend") == "up", str(salud))
    if salud.get("backend") != "up":
        print("Levanta el backend con WHATSAPP_GATEWAY=http y vuelve a correr el script.")
        return 1

    # 1. Solicitud desde el sitio
    r = httpx.post(f"{ASISTENTE}/api/v1/assistant/requests", json=SOLICITUD, timeout=10)
    paso("solicitud (ronda 1) pregunta el idioma", r.status_code == 201
         and "idi:ESPANOL" in [b["id"] for b in r.json()["replies"][0]["buttons"]], r.text[:200])
    r = mensaje({"buttonId": "idi:ESPANOL"})
    paso("con el idioma elegido pregunta la dirección", "dir:no" in ids(r), str(r["replies"][-1])[:200])

    # 2. "No es ahí" → referencia escrita
    r = mensaje({"buttonId": "dir:no"})
    paso("«No es ahí» pide ubicación o referencia", "dir:pin" in ids(r), str(r["replies"][-1])[:200])
    r = mensaje({"text": "a la vuelta del mercado, casa verde de dos pisos"})
    paso("referencia guardada y sigue con el medidor", "med:adentro" in ids(r), str(r["replies"][-1])[:200])

    # 3. Adentro → horarios
    r = mensaje({"buttonId": "med:adentro"})
    horarios = [i for i in ids(r) if i.startswith("fr:")]
    paso("«Adentro» ofrece horarios reales", len(horarios) >= 1, str(ids(r)))
    if not horarios:
        return 1

    # 4. Horario → cita CONFIRMADO
    r = mensaje({"buttonId": horarios[0]})
    cita_id = (conversacion().get("appointment") or {}).get("id")
    paso("cita creada en el backend en estado CONFIRMADO",
         cita_id is not None and conversacion()["appointment"]["status"] == "CONFIRMADO",
         str(r["replies"][-1])[:200])
    print(f"        → revisa la cita {cita_id} en http://localhost:4200 (coordinador)")

    # 5. Contratista asigna técnico (desde la API, igual que su web)
    cabecera = entrar_contratista()
    sugerencias = httpx.get(f"{PLUZ}/appointments/{cita_id}/technician-suggestions",
                            headers=cabecera, timeout=5).json()
    paso("hay técnicos sugeridos", len(sugerencias) > 0)
    tecnico = sugerencias[0]
    asignada = httpx.patch(f"{PLUZ}/appointments/{cita_id}/technician",
                           json={"technicianId": tecnico["technicianId"]}, headers=cabecera, timeout=5)
    paso("el contratista asigna técnico", asignada.status_code == 200, asignada.text[:200])

    # 6. El WhatsApp del backend llega al historial del asistente
    llego = None
    limite = time.time() + 15
    while time.time() < limite and llego is None:
        llego = next((m for m in conversacion()["messages"]
                      if m["de"] == "pluz" and "Tu visita fue asignada" in m["texto"]), None)
        if llego is None:
            time.sleep(0.5)
    paso("«Tu visita fue asignada» entra al historial", llego is not None, "no llegó en 15 s")

    # 7. El cliente pregunta; la respuesta sale de la API
    r = mensaje({"text": "¿A qué hora viene?"})
    texto = r["replies"][-1]["text"]
    paso("«¿a qué hora viene?» responde con fecha, horario y técnico desde la API",
         "confirmada" in texto and tecnico["fullName"] in texto, texto[:200])
    print(f"\nRespuesta al cliente: {texto}")

    print("\n" + ("TODO OK" if not fallos else f"FALLARON {len(fallos)}: " + ", ".join(fallos)))
    return 0 if not fallos else 1


if __name__ == "__main__":
    sys.exit(main())
