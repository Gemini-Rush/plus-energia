#!/usr/bin/env bash
# Simula al asistente de WhatsApp: agenda una cita confirmada para hoy.
# La cita aparece en "Citas por asignar" del panel del contratista.
#
# Uso: ./scripts/simular-asistente.sh "Nombre del cliente" [HH:MM inicio] [API]
set -euo pipefail
NAME="${1:-Elsa Mendoza}"
START="${2:-16:00}"
API="${3:-http://localhost:8080/api/v1}"
END="$(printf '%02d:%s' $(( 10#${START%%:*} + 2 )) "${START##*:}")"
TODAY="$(date +%F)"

TOKEN=$(curl -s "$API/authentication/sign-in" -H 'Content-Type: application/json' \
  -d '{"username":"asistente","password":"Pluz2026!"}' | sed -E 's/.*"token":"([^"]+)".*/\1/')

curl -s "$API/appointments" -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d @- <<JSON
{
  "customerName": "$NAME",
  "customerPhone": "987123456",
  "language": "ESPANOL",
  "street": "Av. Tomás Valle 1180",
  "reference": "Casa de dos pisos, puerta negra",
  "district": "Los Olivos",
  "zone": "PANAMERICANA",
  "latitude": -11.9922,
  "longitude": -77.0668,
  "visitDate": "$TODAY",
  "windowStart": "$START",
  "windowEnd": "$END"
}
JSON
echo
echo "Listo: cita de $NAME para hoy de $START a $END. El campo visitCode es el código que recibiría el cliente."
