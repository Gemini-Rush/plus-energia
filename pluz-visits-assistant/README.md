# pluz-visits-assistant

Asistente de WhatsApp de Pluz para agendar la visita técnica de nueva conexión eléctrica en Lima.
Conversa con el cliente, pero **la cita vive en el backend Spring** (`pluz-visits-web-services`): este servicio
guarda solo la conversación (SQLite) y cambia la cita únicamente a través de la API.

Especificación: `docs/asistente/ESPECIFICACION.md` (§3 y §4). Implementación portada de `pluz-agentes`.

## Reglas de diseño

1. **El backend es la única fuente de verdad de la cita.** Aquí no hay estados de cita: se leen con `GET` y se cambian con `PluzApiClient`.
2. **Jev (o su reemplazo) decide, el LLM redacta o mira fotos, y el código actúa.** Ningún LLM cambia una cita.
3. **El LLM nunca deja pasar dígitos al cliente.** Si su texto trae números, se usa la plantilla. Las fechas y horas salen de la API.

## Requisitos

- Python 3.11 (probado en Windows 11)
- Para la demo con backend: Java 21 y Maven (ver `pluz-visits-web-services/README.md`)

## Instalación

```bash
cd pluz-visits-assistant
python -m venv .venv
.venv\Scripts\python -m pip install -r requirements.txt     # Windows (en Linux/macOS: .venv/bin/python)
copy .env.example .env                                       # en Linux/macOS: cp
```

Edita `.env`. Nunca subas `.env` al repo (ya está en `.gitignore`).

## Cómo correrlo

### 1. Sin backend ni IA (`OFFLINE=1`)

Usa `PluzApiFake` (backend en memoria con las mismas reglas), sin LLM y con decisor por reglas. No necesita claves ni red.

```bash
set OFFLINE=1 && .venv\Scripts\python -m app.chat_cli        # Windows cmd
# PowerShell:  $env:OFFLINE="1"; .venv\Scripts\python -m app.chat_cli
```

### 2. Decisor por reglas, sin clave (`DECIDER=reglas`)

Con el backend real pero sin ninguna clave de IA. El `.env` por defecto ya trae `DECIDER=reglas` y `LLM_PROVIDER=offline`.

```bash
.venv\Scripts\python -m uvicorn app.main:app --port 8000
```

### 3. Gratis: Groq para texto + Gemini para fotos

1. Crea una clave gratis en https://console.groq.com y otra en https://aistudio.google.com.
2. En `.env`:
   ```
   LLM_PROVIDER=groq
   LLM_MODEL=openai/gpt-oss-120b
   GROQ_API_KEY=<tu clave>
   VISION_PROVIDER=google_genai
   VISION_MODEL=gemini-3-flash
   GOOGLE_API_KEY=<tu clave>
   DECIDER=llm
   ```
   `gemini-3-flash` es un ID de ejemplo: copia el ID exacto desde Google AI Studio.
3. Las claves solo sirven para datos sintéticos.

Otras opciones: Ollama local (`LLM_PROVIDER=ollama`, los datos no salen de tu equipo) y Claude Haiku 5.5 para la demo final (`LLM_PROVIDER=anthropic`, de pago). Ver `.env.example`.

### Chat por terminal

```bash
.venv\Scripts\python -m app.chat_cli --telefono 987000001 --nombre "Ana Prueba" --distrito Comas
```

Escribe el número de un botón o texto libre. `/traza` muestra qué decidió cada pieza; `/salir` termina.

## Tests

```bash
.venv\Scripts\python -m pytest
```

Son 100 % offline: `PluzApiFake`, SQLite temporal y un LLM falso. Los tests fijan `DECIDER=reglas`, `LLM_PROVIDER=offline` y `UMBRAL=0.85` en `tests/conftest.py`, así que el `.env` de quien los corre no los cambia.

`tests/test_despues_de_agendar.py` cubre la fase posterior a la cita: idioma al inicio, foto de la fachada, modo «agendamiento completo», recordatorios, saliente enriquecido, CORS y horario liberado.

Cubren: el cliente HTTP (login, reintento de 401, errores de negocio y de conexión), que el fake y el cliente tengan la misma interfaz, plazo y franjas, teléfono, sesiones, el grafo (camino feliz, "No es ahí", reprogramar, cancelar con confirmación, relevo al técnico, cliente sin sesión recuperado por teléfono, rondas), los guardarraíles de dígitos, los endpoints de §4 y la concurrencia (el saliente del backend llega mientras el turno sigue abierto).

## Demo contra el backend real (criterio de aceptación §6)

Dos terminales:

```bash
# Terminal 1: backend, con el gateway HTTP hacia este servicio
cd ..\pluz-visits-web-services
set WHATSAPP_GATEWAY=http
set WHATSAPP_URL=http://localhost:8000/api/v1/whatsapp/outbound
mvn spring-boot:run

# Terminal 2: asistente
cd ..\pluz-visits-assistant
set PLUZ_ASSISTANT_PASSWORD=<clave de demo del README del backend>
.venv\Scripts\python -m uvicorn app.main:app --port 8000

# Terminal 3: el recorrido
.venv\Scripts\python scripts\demo_flujo.py
```

El script (solo datos sintéticos) hace: solicitud → "No es ahí" → referencia → "Adentro" → horario → cita CONFIRMADO → el contratista asigna técnico (API) → "Tu visita fue asignada" entra al historial → "¿A qué hora viene?" responde desde la API. Sale con código 1 si algún paso falla.

Variables opcionales del script: `ASISTENTE_URL`, `PLUZ_API_URL`, `DEMO_CONTRATISTA_USER` (por defecto `marco.lara`) y `DEMO_CONTRATISTA_CLAVE` (la clave de demo del README del backend). El paso "revisa la cita en localhost:4200" lo verifica una persona.

## API (§4)

| Método | Ruta | Uso |
| --- | --- | --- |
| POST | `/api/v1/assistant/requests` | Solicitud del sitio. Valida teléfono y zona. Ronda 1 |
| POST | `/api/v1/whatsapp/inbound` | Mensaje del cliente: `text`, `buttonId`, `location`, `imageBase64` (`imageType` opcional: toda foto se registra como `FACHADA`) |
| POST | `/api/v1/whatsapp/outbound` | Lo llama el backend: `{phone, text, sentAt, appointmentId?, kind?, origin?, data?}` (sigue aceptando `origen`) → 204 |
| GET | `/api/v1/whatsapp/conversations` | Lista de conversaciones |
| GET | `/api/v1/whatsapp/conversations/{phone}` | Historial (cada mensaje con `tipo` y `datos`) y cita |
| POST | `/api/v1/assistant/rounds/{reminder\|no-contact}` | Rondas de la demo |
| POST | `/api/v1/assistant/rounds/{day-before\|visit-day}?phone=` | Recordatorios. Sin `phone`, a las citas de mañana (día hábil) o de hoy; con `phone`, a esa cita sin mirar la fecha |
| POST | `/api/v1/assistant/demo/visit-today?phone=` | Solo demo: mueve la cita abierta a hoy (ventana de 2 h desde la hora en punto siguiente; de noche, 21:00–23:00) con `PATCH /reschedule` y envía el aviso del día. → `{ok, appointmentId, visitDate, window}`; 404 si no hay cita abierta |
| POST | `/api/v1/assistant/reset` | Borra conversaciones (con OFFLINE, también el backend simulado) |
| GET | `/health` | Estado de backend, LLM y decisor |

CORS: la variable `CORS_ORIGINS` del `.env` (lista separada por comas). Por defecto `http://localhost:5173` y `http://localhost:4200`. Con `CORS_ORIGINS=*` se permite todo, para abrir el simulador desde un celular en la misma red:

```bash
set CORS_ORIGINS=*
.venv\Scripts\python -m uvicorn app.main:app --host 0.0.0.0 --port 8000
```

El celular entra con la IP de la PC (`ipconfig` → IPv4, p. ej. `http://192.168.1.20:8000`). Puede que el Firewall de Windows pida permitir Python en redes privadas. Úsalo solo en una red de confianza y con datos sintéticos.

## Después de agendar

- **Idioma**: el primer mensaje saluda y pregunta «¿En qué idioma prefieres que te atendamos?» (Español / Quechua / English). Se manda como `language` (`ESPANOL`/`QUECHUA`/`INGLES`) en `POST /appointments`. La conversación sigue en español; si elige otro idioma se le avisa que pediremos un técnico que lo hable. Si escribe sin elegir, se toma español.
- **Foto de la fachada**: tras confirmar la cita se pide solo la fachada (`esperando = foto_fachada`). Toda foto se registra como `FACHADA`. Si el modelo de visión la rechaza, se usa una plantilla fija con su motivo (máximo 100 caracteres, sin dígitos; si no cumple, un texto genérico). Sin modelo de visión la foto no se registra: queda para que el técnico la revise.
- **Agendamiento completo** (cita `CONFIRMADO` o `REPROGRAMADO`): sin respaldo ni charla libre. Solo reprogramar, cancelar, consultar la cita, hablar con un asesor (o una queja), la foto, los botones de los recordatorios, «Llegaré tarde» y el relevo al técnico con el chat abierto. Lo demás recibe una respuesta fija con la fecha de la API y los botones Reprogramar / Cancelar visita / Hablar con un asesor. Las preguntas que abrió el asistente (horarios, confirmar la cancelación, referencia tras «No es ahí») se siguen procesando.
- **Saliente enriquecido**: con `kind=ON_THE_WAY`, o si el texto dice «viene en camino», el mensaje guarda `tipo` y `datos` (código de cuatro dígitos y técnico, sacados por regex del texto del backend) y lleva el botón «Estoy en casa», que avisa al técnico.
- **Horario liberado**: si un cliente cancela por el asistente, el horario se ofrece al siguiente cliente de la misma zona con cita más tarde (Sí → reprogramar).

Rondas de recordatorio para la demo (con el asistente en el puerto 8000):

```bash
curl -X POST "http://localhost:8000/api/v1/assistant/rounds/day-before"
curl -X POST "http://localhost:8000/api/v1/assistant/rounds/day-before?phone=987000001"
curl -X POST "http://localhost:8000/api/v1/assistant/rounds/visit-day"
curl -X POST "http://localhost:8000/api/v1/assistant/rounds/visit-day?phone=987000001"
curl -X POST "http://localhost:8000/api/v1/assistant/demo/visit-today?phone=987000001"
```

Teléfono: 9 dígitos que empiezan en 9; acepta `+51` y espacios. Si no es válido, `422 telefono_invalido` y no se envía nada.

## Concurrencia

El backend nos llama con `POST /whatsapp/outbound` mientras nuestra petición de agendar, reprogramar o cancelar sigue abierta. Por eso:

- Los endpoints son `def` (threadpool), no `async def`: llamar al backend con httpx síncrono no bloquea el event loop.
- El historial está en su propia tabla y solo recibe `INSERT`. Un saliente que llega en medio de un turno no se pierde al guardar el estado del turno.
- SQLite en modo WAL, una conexión por operación y transacciones cortas. El saliente no espera ningún lock.
- El saliente nunca vuelve a llamar al backend. Sin sesión, responde 204 y no guarda nada.

Los tests de `tests/test_concurrencia.py` cubren la reentrada y un saliente desde otro hilo mientras el turno espera al backend.

## Mensajes duplicados

Al reprogramar o cancelar, el backend ya avisa al cliente por WhatsApp. El asistente no repite esa confirmación: solo agrega lo que el backend no dice (que el técnico pedirá el código de cuatro dígitos el día de la visita). Al agendar por primera vez (`POST /appointments`) el backend no manda nada, así que ahí sí confirma el asistente.

## Disponibilidad y plazo

`GET /assistant/availability` cuenta `days` en días calendario y salta sábados y domingos. El asistente pide 7 días y se queda con los 3 primeros días hábiles del plazo. Después de las 17:00 se salta el día siguiente.

## Estructura

```
app/
  config.py          variables de entorno
  pluz_api.py        PluzApiClient (httpx): único camino a la cita
  pluz_api_fake.py   mismo interfaz, en memoria, para tests y OFFLINE=1
  sesiones.py        SQLite: estado de la conversación + historial
  franjas.py         plazo, textos de franjas, teléfono y zonas
  decisor.py         Jev → LLM → reglas (con umbral)
  llm.py             proveedor de LLM y visión
  conocimiento.py    guía de preparación de ejemplo
  agentes.py         grafo LangGraph
  main.py            FastAPI (§4) + CORS
  chat_cli.py        chat por terminal
tests/               pytest, offline
scripts/demo_flujo.py  criterio de aceptación contra el backend real
```

## Diferencias con pluz-agentes

- Las citas no viven en memoria: todo pasa por `PluzApiClient`.
- Se quitó el rellenador de cupos (la oferta de cupo liberado no está en §3). Su test no se porta.
- Hay un nodo `accion` para los botones, además de los de §3.
- El revisor de fotos no marca `REVISADA_IA` si no hubo modelo de visión: queda pendiente y se responde "Recibimos tu foto". La referencia lo marcaba igual.
- Se añadió el guardarraíl de dígitos también a la redacción de la consulta (la referencia no lo tenía).

## Revisor de fotos: errores del modelo de visión

`app/vision.py` recorre una cadena de candidatos, en este orden, saltando los que no estén configurados:

1. `VISION_MODEL` con la clave 1 (`GOOGLE_API_KEY`)
2. `VISION_MODEL_RESPALDO` con la clave 1
3. `VISION_MODEL` con la clave 2 (`GOOGLE_API_KEY_RESPALDO`)
4. `VISION_MODEL_RESPALDO` con la clave 2

Tiempo:

- Cada intento dura como máximo `VISION_TIMEOUT_INTENTO` (6 s) y toda la revisión `VISION_LIMITE_TOTAL` (24 s).
- Un intento que pasa de su tiempo no se repite: se pasa al siguiente candidato. Así un modelo colgado ya no se come todo el tiempo.
- Solo un 503 que responde rápido (en menos de 2 s) se reintenta una vez en el mismo candidato, tras 1 s, si queda tiempo.

Reglas para saltar:

- 429 / cuota agotada, o 401/403: se saltan todos los candidatos de esa clave y se pasa a la otra.
- 404 (el modelo no existe): se salta ese modelo en las dos claves.
- 400 (la foto es el problema): no se sigue.
- Otros errores (500, conexión): siguiente candidato.

Si nadie responde, el cliente recibe «Recibimos tu foto. El técnico la revisará antes de la visita.» y la foto no se registra (queda para revisión manual).

Logs (logger `pluz.vision`, visibles en Railway): cada fallo con `logging.warning` (modelo, «clave 1/2», tipo de error y lo que tardó) y, si alguno respondió, un `logging.info` con quién. Ejemplo:

```
WARNING pluz.vision: Revisor de fotos: falló gemini-3.1-flash-lite con clave 1: TiempoAgotado (tiempo) tras 6.0 s
INFO pluz.vision: Revisor de fotos: respondió gemini-3-flash con clave 1 en 2.3 s
```

Las claves nunca se imprimen: en logs y en `/health` solo aparece «clave 1» / «clave 2». `/health` muestra `vision`, `vision_respaldo` y `vision_claves` (1 o 2).

**La clave 2 debe ser de OTRA cuenta o proyecto de Google.** Las claves del mismo proyecto comparten la cuota: si la primera da 429, la segunda también. La clave 2 solo se usa con el proveedor `google_genai`.

## Despliegue en Railway

La carpeta trae un `Dockerfile` (python:3.12-slim, usuario sin privilegios) y un `.dockerignore`. En Railway: nuevo servicio desde el repositorio, **Root Directory** `pluz-visits-assistant`, y Railway detecta el `Dockerfile`. El contenedor escucha en `${PORT:-8000}`.

Probarlo en local:

```bash
docker build -t pluz-visits-assistant .
docker run --rm -p 8000:8000 -e OFFLINE=1 pluz-visits-assistant
```

Variables:

| Variable | Valor en Railway |
| --- | --- |
| `PORT` | La pone Railway. No la definas |
| `PLUZ_API_URL` | URL pública del backend Spring, terminada en `/api/v1` |
| `PLUZ_ASSISTANT_USER` | `asistente` |
| `PLUZ_ASSISTANT_PASSWORD` | Clave de la cuenta del asistente (variable secreta) |
| `LLM_PROVIDER` | `groq`, `google_genai`, `anthropic` u `offline` |
| `LLM_MODEL` | Opcional; si se deja vacío usa el del proveedor |
| `GROQ_API_KEY` | Si `LLM_PROVIDER=groq` (secreta) |
| `VISION_PROVIDER` | Opcional, p. ej. `google_genai` para revisar fotos |
| `VISION_MODEL` | Opcional, p. ej. `gemini-3-flash` |
| `VISION_MODEL_RESPALDO` | Opcional. Segundo modelo del mismo proveedor, que se prueba si el principal falla o se cuelga (p. ej. Gemini saturado) |
| `GOOGLE_API_KEY` | Si se usa `google_genai` (secreta) |
| `GOOGLE_API_KEY_RESPALDO` | Opcional (secreta). Segunda clave de Gemini, de **otra cuenta o proyecto** de Google: se usa si la primera agota su cuota o es rechazada |
| `VISION_TIMEOUT_INTENTO` | Segundos máximos por intento del revisor de fotos. Por defecto `6` |
| `VISION_LIMITE_TOTAL` | Segundos máximos para revisar una foto. Por defecto `24` |
| `DECIDER` | `reglas`, `llm`, `jev` o `auto` |
| `UMBRAL` | `0.85` |
| `CORS_ORIGINS` | URL del simulador desplegado (p. ej. `https://simulador.up.railway.app`), separadas por comas. `*` solo para pruebas |
| `APP_TZ` | `America/Lima` (es el valor por defecto). Railway corre en UTC: sin esto los horarios, el corte de las 17:00 y la demo «visita hoy» saldrían corridos cinco horas |
| `DEMO_KEY` | Recomendada. Con ella, `/api/v1/assistant/reset`, `/rounds/*` y `/demo/*` exigen el header `X-Demo-Key` (si no, 401) |
| `SESIONES_DB` | Por defecto `data/sesiones.db`. El disco de Railway se borra en cada despliegue: para conservar las conversaciones monta un volumen y apunta aquí, p. ej. `/data/sesiones.db` |

Con `DEMO_KEY`, las rondas se llaman así:

```bash
curl -X POST "https://<tu-asistente>.up.railway.app/api/v1/assistant/rounds/day-before?phone=987000001" -H "X-Demo-Key: <tu clave>"
```

El backend Spring debe apuntar su gateway al asistente: `WHATSAPP_GATEWAY=http` y `WHATSAPP_URL=https://<tu-asistente>.up.railway.app/api/v1/whatsapp/outbound`.

Notas:
- El contenedor corre como usuario sin privilegios (uid 10001). Si montas un volumen y SQLite no puede escribir en él, revisa los permisos del volumen en la documentación de Railway.
- SQLite sirve para una sola réplica. No escales el servicio a más de una instancia.
- `/health` sirve como health check (responde aunque el backend esté caído; indica `backend: down`).

## Pendientes

- La guía de preparación (`conocimiento.py`) es de ejemplo: reemplazar por la guía pública de Pluz.
