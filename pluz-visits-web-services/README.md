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
| `asistente` | Cuenta de servicio del asistente de WhatsApp |

María Quispe queda confirmada para hoy y sin técnico (su código de visita es `4827`), igual que en el prototipo.

## Tests

```bash
mvn test
```

- Unitarios de dominio: máquina de estados de la cita, sugerencia de técnicos, planificador de rutas, textos de WhatsApp e indicadores.
- Integración (`VisitFlowIntegrationTest`): por HTTP con MockMvc, el asistente agenda, el contratista asigna, el técnico ve su ruta ordenada, inicia ruta, confirma el código (uno incorrecto es rechazado) y cierra la visita; se verifican los WhatsApp enviados, la reprogramación que reordena la ruta, cliente ausente, permisos por rol e indicadores.

## Variables de entorno

| Variable | Por defecto |
| --- | --- |
| `PORT` | `8080` |
| `JWT_SECRET` | clave de demo en Base64 (cámbiala en producción) |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:4200,http://127.0.0.1:4200` |
| `APP_SEED_ENABLED` | `true` |
