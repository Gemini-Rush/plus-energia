"""Guía de preparación DE EJEMPLO.

Reemplazar por la guía pública de Pluz. Los textos son genéricos y no son especificaciones técnicas.
"""
from __future__ import annotations

from .decisor import norm

GUIA = {
    "medidor": {
        "titulo": "Lugar del medidor",
        "texto": "Deja libre y accesible el lugar donde irá el medidor. Si estará adentro del predio, "
                 "alguien mayor de edad debe estar para abrir. El técnico confirmará la ubicación final.",
        "claves": ["medidor", "lugar", "adentro", "afuera", "fachada", "acceso"],
    },
    "tablero": {
        "titulo": "Tablero y cableado",
        "texto": "El tipo de tablero y de cable depende de la potencia que solicitaste (monofásica o trifásica). "
                 "Revisa la sección correspondiente en la guía de Pluz o consúltalo con el técnico en la visita "
                 "antes de comprar.",
        "claves": ["tablero", "cable", "cableado", "comprar", "interruptor", "monofasic", "trifasic"],
    },
    "murete": {
        "titulo": "Murete o caja",
        "texto": "Si tu conexión necesita murete o caja, debe estar terminado antes de la visita. "
                 "Si aún está en obra, avísanos para buscar una fecha posterior.",
        "claves": ["murete", "caja", "obra", "construccion", "listo", "terminado"],
    },
    "fotos": {
        "titulo": "Fotos que ayudan",
        "texto": "Envía de día una foto de la fachada y otra del lugar donde irá el medidor, a un metro de la pared.",
        "claves": ["foto", "fotos", "imagen", "enviar"],
    },
    "plazo": {
        "titulo": "Plazos de la visita",
        "texto": "Te ofrecemos horarios de lunes a viernes dentro del plazo de atención de tu solicitud.",
        "claves": ["plazo", "cuando", "dias", "demora", "tarda"],
    },
}


def buscar(pregunta: str) -> tuple[str, dict] | None:
    q = norm(pregunta)
    mejor, puntos = None, 0
    for k, s in GUIA.items():
        p = sum(1 for c in s["claves"] if c in q)
        if p > puntos:
            mejor, puntos = k, p
    return (mejor, GUIA[mejor]) if mejor else None
