# Pluz Visits Web Application

Panel web del contratista para las visitas de factibilidad de Pluz Energía. Angular 21 (standalone, signals,
zoneless) con la misma organización por bounded context que `restock-web-application`
(`domain`, `application`, `infrastructure`, `presentation`). Mapas con Leaflet sobre OpenStreetMap.

## Vistas

| Vista | Para qué |
| --- | --- |
| Resumen | Presencia del cliente frente a la meta de 80 % y la línea base de 10 %, tendencia de 8 semanas, atendidos, pendientes, reprogramados y ausentes con comparación, embudo, presencia por zona, clientes por idioma y rendimiento por técnico (ordenable). |
| Citas por asignar | Citas que confirmó el asistente, agrupadas por día, con filtros por zona e idioma y buscador. Cada cita propone un técnico (idioma, luego zona, luego carga) y explica por qué. Al asignar se muestra el WhatsApp que recibió el cliente. También lista los clientes no contactados (ronda 2). |
| Rutas del día | Ruta de cada técnico en orden con hora estimada, mapa real con todas las rutas, cambios automáticos (reprogramaciones, cancelaciones) y WhatsApp enviados. |
| Técnicos | Técnicos con idiomas, zona, visitas de hoy y presencia de la semana; su ruta en mapa. |

Todo se actualiza solo cada 20 segundos.

## Ejecutar

```bash
npm install
npm start          # http://localhost:4200, /api se envía a http://localhost:8080 (proxy.conf.json)
```

Usuario: `marco.lara`, clave `Pluz2026!` (necesita el backend `pluz-visits-web-services` encendido).

## Tests

```bash
npm test           # unitarios con Vitest
npm run e2e        # flujo completo en Chromium contra el backend real (backend y npm start encendidos)
```
