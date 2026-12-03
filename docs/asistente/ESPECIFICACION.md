# Asistente de WhatsApp: especificación para integrarlo al proyecto

Este documento es la fuente de verdad para construir el asistente dentro de `plus-energia`.
Lo leen los agentes que implementan y lo usa quien revisa.

## 1. Dónde encaja

Hoy el repo cubre lo que pasa **después** de que la cita existe (contratista, técnico, rutas, indicadores).
El backend ya deja listas las acciones del asistente como API con el rol `ASSISTANT` (usuario `asistente`, clave `Pluz2026!`).
Falta el asistente en sí, es decir, la parte que conversa con el cliente por WhatsApp y llega a la cita.

```
Cliente (WhatsApp / simulador)
        │  mensajes, botones, ubicación, fotos
        ▼
pluz-visits-assistant  (NUEVO · Python · FastAPI + LangGraph · puerto 8000)
   router ─► agendamiento | consulta | revisor_fotos | relevo | asesor | aclarar | respaldo
   decisor (Jev → LLM → reglas)  ·  LLM solo redacta / ve fotos  ·  el código actúa
        │  HTTP + JWT (usuario "asistente")
        ▼
pluz-visits-web-services  (Spring Boot · puerto 8080)  ── fuente de verdad de la cita
        │  HttpWhatsAppGateway (NUEVO): todo WhatsApp saliente → POST al asistente
        ▼
web del contratista (4200) · app del técnico
```

Hay tres reglas que no se negocian:

1. **El backend es la única fuente de verdad de la cita.** El asistente nunca guarda estados de cita propios. Guarda solo la conversación (la sesión).
2. **Jev (o su reemplazo) decide, el LLM redacta o mira fotos y el código actúa.** Ningún LLM cambia una cita. Las acciones pasan por `PluzApiClient`, y el backend aplica las reglas (máquina de estados, plazos, cupos).
3. **El LLM nunca inventa fechas, horas ni códigos.** Todo número que ve el cliente sale de la API. Si un texto del LLM trae dígitos, se reemplaza por una plantilla.

La implementación de referencia, ya probada con 15 tests, está en `C:\Users\franz\Downloads\pluz-agentes`
(`app/agentes.py`, `app/decisor.py`, `app/llm.py`, `app/conocimiento.py`). Se **porta** de ahí. No se reescribe desde cero.
Lo que cambia es la persistencia: `datos.py`/`servicios.py` (citas en memoria) se reemplazan por llamadas a la API de Spring.

## 2. Cambios en el backend (`pluz-visits-web-services`)

Son pequeños, con tests, y ninguno rompe lo que existe.

| # | Endpoint / pieza | Rol | Qué hace |
|---|---|---|---|
| B1 | `GET /api/v1/assistant/availability?zone=PANAMERICANA&from=2026-12-03&days=3` | ASSISTANT | Lista franjas con cupo. Usa solo días hábiles (lun–vie) y los bloques `09-11, 11-13, 14-16, 16-18`. Capacidad = técnicos del contratista por defecto en esa zona × `app.assistant.visits-per-technician-per-window` (por defecto 1). Ocupados = citas no canceladas con esa fecha cuya ventana se cruza con el bloque. Si `from` es hoy, se omiten los bloques que ya empezaron. Respuesta: `[{visitDate, windowStart, windowEnd, capacity, booked, available}]`, solo con `available > 0`. |
| B2 | `PATCH /api/v1/appointments/{id}/address` body `{reference?, latitude?, longitude?}` | ASSISTANT | Actualiza la referencia y/o la ubicación (caso "no es ahí"). Se permite mientras la cita no esté cerrada. Va como método del agregado (`updateAddressDetails`) y se valida que latitud y longitud vengan juntas. |
| B3 | `GET /api/v1/assistant/appointments?phone=987123456` | ASSISTANT | Devuelve las citas **no cerradas** de ese teléfono, de la más reciente a la más antigua (mismo `AppointmentResource`, con `visitCode`). Sirve para que el asistente reconozca a un cliente que escribe. |
| B4 | `HttpWhatsAppGateway` | — | Implementa `WhatsAppGateway`. Se activa con `app.whatsapp.gateway=http` (por defecto sigue `simulated`, así CI no cambia). Hace `POST {app.whatsapp.url}` (por defecto `http://localhost:8000/api/v1/whatsapp/outbound`) con `{phone, text, sentAt}`, con un timeout de 2 s. **Si falla, registra un warning y no lanza la excepción** (no puede tumbar una transacción). |

Reglas para el agente del backend:
- Respetar la organización DDD/CQRS existente (domain / application / infrastructure / interfaces). Seguir el estilo de `AppointmentsController`.
- Escribir tests de dominio para B1 y B2 y extender `VisitFlowIntegrationTest` con MockMvc para B1–B3. B4 se prueba con un test unitario con un servidor HTTP falso o un mock. `mvn test` debe quedar en verde.
- Documentar en `pluz-visits-web-services/README.md` los endpoints y la variable `WHATSAPP_GATEWAY=http` / `WHATSAPP_URL`.
- Los archivos ya muestran cambios solo por los fines de línea (CRLF). **No reformatear ni tocar archivos que no hagan falta.**

## 3. El servicio nuevo `pluz-visits-assistant/`

```
pluz-visits-assistant/
  app/
    config.py          .env: PLUZ_API_URL, PLUZ_ASSISTANT_USER, PLUZ_ASSISTANT_PASSWORD,
                       LLM_PROVIDER, LLM_MODEL, VISION_PROVIDER, VISION_MODEL, DECIDER (jev|llm|reglas),
                       JEV_API_KEY, UMBRAL=0.85, OFFLINE=0
    pluz_api.py        PluzApiClient (httpx): login con caché del JWT, reintento de login si hay 401,
                       errores 4xx → excepción ReglaNegocio(mensaje del backend). Métodos:
                       availability, schedule, get, by_phone, confirm_schedule, reschedule, cancel,
                       update_address, register_photo, customer_message, notifications
    pluz_api_fake.py   Implementación en memoria con la MISMA interfaz y reglas mínimas
                       (estados, ventanas, cupos). Se usa en tests y con OFFLINE=1.
    franjas.py         Convierte la disponibilidad en botones y textos ("mié 3 dic · 9–11 a. m.")
                       y aplica el plazo: solo los próximos 3 días hábiles; después de las 17:00 se salta mañana.
    sesiones.py        Sesion por teléfono: datos de la solicitud, appointment_id, esperando,
                       historial [{de: cliente|asistente|pluz|tecnico, texto, botones, hora}],
                       ofrecidas, referencia, ubicacion, medidor. Se guarda en SQLite (data/sesiones.db).
    decisor.py         portado tal cual (Jev → LLM → reglas, solo_cliente, negaciones)
    llm.py, conocimiento.py  portados
    agentes.py         grafo LangGraph portado. Las herramientas llaman a PluzApiClient
    main.py            FastAPI (ver §4)
    chat_cli.py        chat por terminal para probar sin interfaz
  tests/               pytest, 100 % offline (pluz_api_fake + LLM falso)
  requirements.txt  .env.example  README.md
```

### Flujo principal

1. **Llega la solicitud** (`POST /api/v1/assistant/requests`). Se valida el teléfono (9 dígitos y empieza en 9; si no, `telefono_invalido` y no se envía nada). Se crea la sesión y se envía la ronda 1: saludo, la dirección con el punto del mapa y la pregunta "¿es ahí?" con los botones `Sí, es ahí` / `No es ahí`.
2. **Dirección**:
   - Si confirma, se pregunta dónde va el medidor (`Afuera` / `Adentro`). Si es adentro, se avisa que la visita dura 15–20 min y que debe haber alguien.
   - Si dice "no es ahí", se pide la ubicación o una referencia escrita, se guarda y se sigue la conversación.
   - Si el decisor tiene una confianza menor que UMBRAL o la intención es "otro", el mensaje va a `respaldo` (el LLM conversa y elige **una** acción permitida).
3. **Horarios**: se llama a `availability` para la zona y se ofrecen hasta 4 botones más "Otro día". También se entiende texto libre ("el miércoles temprano").
4. **Confirmación**:
   - Si es la primera vez, `POST /appointments` con todos los datos, la fecha y la ventana (queda CONFIRMADO).
   - Si después hubo un "no es ahí", se llama a `update_address`.
   - Se responde con un resumen y el recordatorio de que el técnico pedirá el código de 4 dígitos que llegará el día de la visita.
5. **Después de agendar**: el cliente puede preguntar por su cita (`consulta`, que lee de `get`), reprogramar (`reschedule`, solo si `canReschedule`), cancelar (con confirmación), mandar fotos de la fachada y del medidor (`revisor_fotos`, LLM de visión, luego `register_photo` con REVISADA_IA o RECHAZADA_IA) o pedir un asesor.
6. **Técnico en camino** (`chatOpen=true`): el texto libre del cliente se manda al técnico con `customer_message` y se responde "Se lo pasé a {técnico}".
7. **Mensajes salientes del backend** (técnico asignado, en camino con código, chat del técnico, cancelaciones) llegan a `POST /api/v1/whatsapp/outbound` y se agregan al historial de la sesión como `de: "pluz"` o `"tecnico"`.
8. **Rondas** (endpoints para la demo):
   - `reminder` reenvía la pregunta pendiente a quien no respondió.
   - `no-contact` crea la cita sin fecha (PENDIENTE) y la marca como no contactada con `offeredDates` para quien siguió sin responder.

### Nodos (igual que la referencia)

`router`, `agendamiento`, `consulta`, `revisor_fotos`, `relevo` (técnico ↔ cliente), `asesor`, `aclarar`, `respaldo`.
`respaldo` solo puede devolver una de estas acciones: `confirmar_direccion, pedir_ubicacion, guardar_referencia, ofrecer_horarios, confirmar_cita, responder_duda, cancelar, pasar_a_asesor, solo_responder`.

## 4. API del asistente (la usará el simulador de WhatsApp)

| Método | Ruta | Cuerpo / respuesta |
|---|---|---|
| POST | `/api/v1/assistant/requests` | `{customerName, customerPhone, street, reference?, district, zone?, latitude, longitude}`. La zona se deduce del distrito si no viene. → `{phone, replies}` |
| POST | `/api/v1/whatsapp/inbound` | `{phone, text?, buttonId?, location?:{latitude,longitude}, imageBase64?, imageType?: FACHADA\|MEDIDOR}` → `{replies:[{text, buttons:[{id,label}]}], trace:[{tipo, nodo, detalle}]}` |
| POST | `/api/v1/whatsapp/outbound` | (lo llama el backend) `{phone, text, sentAt}` → 204 |
| GET | `/api/v1/whatsapp/conversations` | lista de sesiones `{phone, name, lastMessage, appointmentId, status}` |
| GET | `/api/v1/whatsapp/conversations/{phone}` | `{phone, name, appointment, messages:[...]}` ordenado por hora |
| POST | `/api/v1/assistant/rounds/{reminder\|no-contact}` | → `{affected:[phone]}` |
| POST | `/api/v1/assistant/reset` | borra las sesiones (solo para la demo) |
| GET | `/health` | `{ok, backend: up/down, llm: provider/model, decider}` |

Habilitar CORS para `http://localhost:5173` y `http://localhost:4200`, porque ahí correrá el simulador.

## 5. Mapa distrito → zona

| Zona | Distritos |
|---|---|
| PANAMERICANA | Los Olivos, Independencia, Comas, San Martín de Porres, Carabayllo, Puente Piedra |
| COLONIAL | Cercado de Lima, Breña, Rímac, San Miguel, Pueblo Libre, Callao, Bellavista, La Perla, Carmen de la Legua |
| NORTE_CHICO | Huaral, Huacho, Huaura, Barranca, Supe, Chancay |

## 6. Criterios de aceptación

- `pytest` en `pluz-visits-assistant` pasa sin claves ni backend.
- Con el backend encendido (`mvn spring-boot:run`, `WHATSAPP_GATEWAY=http`) y `uvicorn app.main:app --port 8000`, el script `scripts/demo_flujo.py` hace todo esto:
  solicitud → "No es ahí" → referencia → Adentro → horario → cita CONFIRMADO visible en `http://localhost:4200` →
  el contratista asigna un técnico → llega el WhatsApp "Tu visita fue asignada" al historial → el cliente pregunta
  "¿a qué hora viene?" y la respuesta sale de la API.
- Ningún texto del LLM con dígitos llega al cliente.
- No se usan datos reales de clientes, solo datos sintéticos.
