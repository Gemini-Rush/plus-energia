# Pluz Visits Web Services

API REST del agendamiento de visitas de factibilidad de Pluz Energía. Monolito modular con DDD y CQRS
(misma organización que `restock-web-services`): cada bounded context tiene `domain`, `application`,
`infrastructure` e `interfaces`.

| Contexto | Qué resuelve |
| --- | --- |
| `iam` | Inicio de sesión con JWT. Roles: `CONTRACTOR` (coordinador, web), `TECHNICIAN` (app) y `ASSISTANT` (integración del asistente de WhatsApp). |
| `workforce` | Contratistas y técnicos (zona, idiomas, base de salida). |
| `scheduling` | La cita (`Appointment`) y sus estados: Pendiente, Confirmado, Reprogramado, No contactado, Cancelado, Atendiendo, Atendido, Cliente ausente. Asignación de técnico con sugerencia por idioma, zona y carga. Código de visita de 4 dígitos. |
| `routing` | Orden de la ruta del día y hora estimada de llegada. Se reordena sola cuando una cita se asigna, reprograma o cancela. Iniciar ruta avisa "en camino" al primer cliente y, al cerrar cada visita, al siguiente. |
| `communications` | Mensajes de WhatsApp al cliente (simulados y guardados como bandeja de salida) y chat técnico-cliente con respuestas rápidas. |
| `analytics` | Indicadores en vivo: atendidos, pendientes, reprogramados, ausentes y presencia del cliente (atendidos / (atendidos + ausentes)) contra la meta de 80 % y la línea base de 10 %. |

El asistente de WhatsApp no está construido: sus acciones están disponibles como API (rol `ASSISTANT`) y
`scripts/simular-asistente.sh` agenda una cita como lo haría él.

## Requisitos

- Java 21 y Maven 3.9+
- Nada más: por defecto usa H2 en memoria y carga datos de ejemplo al iniciar.

## Ejecutar

```bash
mvn spring-boot:run
```

- API: http://localhost:8080/api/v1
- Swagger: http://localhost:8080/swagger-ui.html

Con MySQL: `mvn spring-boot:run -Dspring-boot.run.profiles=mysql` (variables `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`).

### Usuarios de ejemplo (clave `Pluz2026!`)

| Usuario | Rol |
| --- | --- |
| `marco.lara` | Coordinador de rutas de Contratista Lima 1 (web) |
| `carlos.ramos`, `diego.salas`, `ruben.castillo`, `marta.ccori`, `jorge.llanos`, `elena.paucar`, `ivan.rojas`, `sonia.tito` | Técnicos (app) |
| `tomas.prueba` | Técnico (app): técnico de pruebas, sin visitas |
| `asistente` | Cuenta de servicio del asistente de WhatsApp |

María Quispe queda confirmada para hoy y sin técnico (su código de visita es `4827`), igual que en el prototipo.

## Endpoints del asistente de WhatsApp

Solo los usa el rol `ASSISTANT`; el coordinador del contratista recibe 403. Las franjas se calculan para el contratista por defecto.

| Método | Ruta | Qué hace |
| --- | --- | --- |
| `GET` | `/api/v1/assistant/availability?zone=PANAMERICANA&from=2026-12-03&days=3` | Franjas con cupo (`available > 0`) de lunes a viernes: 09-11, 11-13, 14-16 y 16-18. `from` es hoy por defecto y `days` 3 (máximo 14). Capacidad = técnicos de la zona × `app.assistant.visits-per-technician-per-window` (por defecto 1). Las franjas ya iniciadas hoy se omiten. |
| `PATCH` | `/api/v1/appointments/{id}/address` | Body `{"reference"?, "latitude"?, "longitude"?}`. Corrige la referencia y/o la ubicación ("no es ahí"). Latitud y longitud van juntas. Responde 409 si la cita ya está cerrada. |
| `GET` | `/api/v1/assistant/appointments?phone=987123456` | Citas no cerradas de ese teléfono, de la más reciente a la más antigua, con `visitCode`. El teléfono se compara por sus dígitos. |

### Salida de WhatsApp

Con `WHATSAPP_GATEWAY=simulated` (por defecto) los mensajes solo se registran y quedan en la bandeja de salida. Con `WHATSAPP_GATEWAY=http` cada mensaje se envía con `POST {WHATSAPP_URL}` como `{"phone","text","sentAt","appointmentId","kind","origin","data"}`, con timeout de 2 s. Si el asistente falla o no responde, se registra un warning y la operación sigue.

- `kind`: el tipo de notificación (`TECHNICIAN_ASSIGNED`, `ON_THE_WAY`, `RESCHEDULED`, `CANCELLED`, `VISIT_STARTED`, `VISIT_ATTENDED`, `CUSTOMER_ABSENT`, `CHAT_RELAY`) o `TECHNICIAN_CHAT` para lo que escribe el técnico en el chat.
- `origin`: `tecnico` en `TECHNICIAN_CHAT` y `pluz` en el resto.
- `data`: en `ON_THE_WAY`, `{"visitCode","etaMinutes","technicianName"}`; en los demás, `{}`.

Ejemplo:

```json
{"phone":"987654321","text":"…","sentAt":"2026-12-02T15:00:00Z","appointmentId":42,"kind":"ON_THE_WAY","origin":"pluz","data":{"visitCode":"4827","etaMinutes":15,"technicianName":"Carlos Ramos"}}
```

## Tests

```bash
mvn test
```

- Unitarios de dominio: máquina de estados de la cita, corrección de dirección, disponibilidad del asistente, sugerencia de técnicos, planificador de rutas, textos de WhatsApp e indicadores.
- Gateway HTTP de WhatsApp: contra un servidor HTTP falso (envío, error del asistente, asistente caído y lentitud).
- Integración (`VisitFlowIntegrationTest`): por HTTP con MockMvc, el asistente agenda, el contratista asigna, el técnico ve su ruta ordenada, inicia ruta, confirma el código (uno incorrecto es rechazado) y cierra la visita; se verifican los WhatsApp enviados, la reprogramación que reordena la ruta, cliente ausente, permisos por rol e indicadores.

## Variables de entorno

| Variable | Por defecto |
| --- | --- |
| `PORT` | `8080` |
| `JWT_SECRET` | clave de demo en Base64 (cámbiala en producción) |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:4200,http://127.0.0.1:4200` |
| `APP_SEED_ENABLED` | `true` |
| `WHATSAPP_GATEWAY` | `simulated` (solo registra los mensajes). Usa `http` para enviarlos al asistente. |
| `WHATSAPP_URL` | `http://localhost:8000/api/v1/whatsapp/outbound` (solo con `WHATSAPP_GATEWAY=http`) |
