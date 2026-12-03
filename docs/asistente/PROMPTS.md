# Prompts para los agentes de Claude Code

Se pueden correr **en paralelo**: cada uno toca una carpeta distinta.
Antes de empezar, una sola vez y desde `C:\HACKATON\plus-energia`:

```powershell
git checkout -b feat/asistente-whatsapp
```

---

## Agente 1 · Backend (Spring Boot)

Abrir en `C:\HACKATON\plus-energia`:

```powershell
claude
```

Prompt:

```
Lee docs/asistente/ESPECIFICACION.md completo, en especial §2. Implementa B1, B2, B3 y B4 en
pluz-visits-web-services, siguiendo la organización DDD/CQRS que ya existe (mira AppointmentsController,
Appointment, AppointmentQueryService, SimulatedWhatsAppGateway y VisitFlowIntegrationTest antes de escribir).

Reglas:
- Toca solo pluz-visits-web-services. No reformatees archivos que no cambies: el repo tiene diferencias de
  fin de línea (CRLF) y no deben aparecer cambios de más.
- B4 queda desactivado por defecto (app.whatsapp.gateway=simulated); los fallos HTTP solo registran un warning.
- Agrega tests: dominio para B1/B2, MockMvc para B1–B3 (incluye que CONTRACTOR reciba 403 en los de ASSISTANT),
  y un unitario para B4.
- Corre `mvn test` hasta que esté en verde.
- Actualiza el README del backend con los endpoints nuevos y las variables WHATSAPP_GATEWAY y WHATSAPP_URL.
- No hagas commit.

Al terminar, dame: lista de archivos creados/modificados, salida resumida de `mvn test`, y un ejemplo curl de
cada endpoint nuevo.
```

---

## Agente 2 · Asistente (Python, LangGraph)

Abrir en `C:\HACKATON\plus-energia`, dándole acceso a la implementación de referencia:

```powershell
claude --add-dir C:\Users\franz\Downloads\pluz-agentes
```

Prompt:

```
Lee docs/asistente/ESPECIFICACION.md completo. Vas a crear pluz-visits-assistant/ (§3 y §4) portando la
implementación de referencia que está en C:\Users\franz\Downloads\pluz-agentes (léela entera antes de
escribir: app/agentes.py, decisor.py, llm.py, conocimiento.py, config.py y tests/test_demo.py).

Qué conservar de la referencia: el grafo LangGraph y sus nodos (incluido respaldo con su lista cerrada de
acciones y el guardarraíl de dígitos), el decisor Jev → LLM → reglas con UMBRAL, contexto() y solo_cliente(),
el manejo de "No es ahí" con referencia, y el revisor de fotos con visión.
Qué cambiar: las citas ya no viven en memoria. Todo lo de cita pasa por PluzApiClient contra el backend
Spring (§2 y la API existente: POST /appointments, PATCH /schedule-confirmation, /reschedule, /cancellation,
/address, POST /photos, /assistant/visits/{id}/customer-messages, GET /assistant/availability,
GET /assistant/appointments?phone=). Lee pluz-visits-web-services/README.md y AppointmentsController.java
para los payloads exactos. Si B1–B3 todavía no existen en el backend, trabaja contra pluz_api_fake.py.

Hazlo en este orden y no pases a la siguiente fase sin tests en verde:
1. pluz_api.py + pluz_api_fake.py (misma interfaz) + sesiones.py (SQLite) + franjas.py, con tests.
2. Portar decisor/llm/conocimiento/agentes al nuevo almacenamiento. Portar los 15 tests de la referencia
   adaptados y sumar: cliente que escribe sin sesión (se recupera por teléfono), reprogramar, cancelar con
   confirmación, relevo al técnico cuando chatOpen, mensaje saliente del backend que entra al historial,
   teléfono inválido, y que el LLM nunca deja pasar dígitos.
3. main.py con todos los endpoints de §4 + CORS + chat_cli.py.
4. scripts/demo_flujo.py que recorre el criterio de aceptación de §6 contra el backend real.
5. README.md (cómo correr con Groq + Gemini gratis, con OFFLINE=1 y con DECIDER=reglas), requirements.txt
   con versiones fijas iguales a la referencia, .env.example sin claves reales, y un job "assistant" en
   .github/workflows/ci.yml que corra pytest (sin claves).

Reglas: toca solo pluz-visits-assistant/ y el job nuevo de ci.yml. Nunca imprimas ni copies claves del .env.
Datos de prueba solo sintéticos. Todo texto al cliente en español peruano, corto y claro. No hagas commit.

Al terminar, dame: árbol de archivos, salida de pytest, y los comandos exactos para probarlo.
```

---

## Cuando terminen, me pasas

1. El resumen final de cada agente.
2. La salida de `git status` y de `git diff --stat`.

Con eso reviso el código directamente en la carpeta.
