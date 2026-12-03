"""Chat por terminal para probar el asistente sin simulador ni WhatsApp.

    python -m app.chat_cli                       # con el backend que diga el .env
    OFFLINE=1 python -m app.chat_cli             # sin backend ni IA (PluzApiFake, reglas)

Dentro del chat: escribe el número de un botón (1, 2, 3...) o texto libre.
  /traza   muestra u oculta la traza (qué decidió cada pieza)
  /salir   termina
"""
from __future__ import annotations

import argparse
import sys

from .agentes import atender, iniciar_solicitud
from .franjas import telefono_valido, zona_de
from .main import CTX


def _mostrar(ctx, traza_visible: bool) -> None:
    for r in ctx.respuestas:
        print(f"\n🤖 {r['text']}")
        for i, b in enumerate(r["buttons"], 1):
            print(f"   [{i}] {b['label']}")
    if traza_visible:
        for t in ctx.traza:
            print(f"   · {t['tipo']:<8} {t['nodo']}: {t['detalle']}")


def main() -> None:
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    p = argparse.ArgumentParser(description="Chat de prueba del asistente de WhatsApp de Pluz")
    p.add_argument("--telefono", default="987000001", help="9 dígitos que empiezan en 9 (datos de prueba)")
    p.add_argument("--nombre", default="Ana Prueba")
    p.add_argument("--distrito", default="Comas")
    p.add_argument("--calle", default="Av. Ficticia 100, Comas")
    a = p.parse_args()

    tel = telefono_valido(a.telefono)
    if tel is None:
        raise SystemExit("El teléfono debe tener 9 dígitos y empezar en 9.")
    traza_visible = False
    if CTX.sesiones.obtener(tel) is None:
        datos = {"customerName": a.nombre, "customerPhone": tel, "street": a.calle, "district": a.distrito,
                 "latitude": -11.941, "longitude": -77.053}
        datos["zone"] = zona_de(a.distrito)
        _, ctx = iniciar_solicitud(CTX, datos)
        _mostrar(ctx, traza_visible)
    print("\n(escribe el número de un botón o texto libre · /traza · /salir)")

    while True:
        try:
            linea = input("\n👤 ").strip()
        except (EOFError, KeyboardInterrupt):
            break
        if not linea:
            continue
        if linea == "/salir":
            break
        if linea == "/traza":
            traza_visible = not traza_visible
            print(f"traza {'visible' if traza_visible else 'oculta'}")
            continue
        ses = CTX.sesiones.obtener(tel)
        botones = next((m["botones"] for m in reversed(ses.historial) if m["de"] == "asistente"), []) if ses else []
        if linea.isdigit() and 1 <= int(linea) <= len(botones):
            b = botones[int(linea) - 1]
            ctx = atender(CTX, tel, {"tipo": "boton", "id": b["id"], "label": b["label"]})
        else:
            ctx = atender(CTX, tel, {"tipo": "texto", "texto": linea})
        if ctx is None:
            print("No hay una solicitud o visita para este número.")
            continue
        _mostrar(ctx, traza_visible)


if __name__ == "__main__":
    main()
