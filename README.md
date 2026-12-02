# Pluz Energía: visitas de factibilidad (contratista y técnico)

Solución para el reto OpenLab de Pluz Energía. Cubre lo que pasa **después** de que el asistente de WhatsApp
agenda la cita: el contratista asigna un técnico, el cliente recibe su nombre, el técnico ve su ruta ordenada en
un mapa, avisa que va en camino, confirma la visita con el código del cliente y la cierra. Los indicadores
(presencia del cliente frente a la meta de 80 %) se actualizan con cada cierre.

| Proyecto | Stack | Quién lo usa |
| --- | --- | --- |
| [`pluz-visits-web-services`](pluz-visits-web-services) | Spring Boot 4, Java 21, JPA (H2 o MySQL), JWT | API para la web, la app y la integración del asistente |
| [`pluz-visits-web-application`](pluz-visits-web-application) | Angular 21, Leaflet | Coordinador de rutas del contratista |
| [`pluz-visits-mobile-application`](pluz-visits-mobile-application) | Flutter, BLoC, get_it, go_router, flutter_map | Técnico de campo |

El asistente de WhatsApp queda fuera de alcance: sus acciones existen como API (rol `ASSISTANT`) y los mensajes
al cliente se guardan como bandeja de salida visible en el panel. `pluz-visits-web-services/scripts/simular-asistente.sh`
agenda una cita como lo haría el asistente.

## Probar el flujo en 5 minutos

```bash
# 1. API con datos de ejemplo
cd pluz-visits-web-services && mvn spring-boot:run

# 2. Panel del contratista: http://localhost:4200  (marco.lara / Pluz2026!)
cd pluz-visits-web-application && npm install && npm start

# 3. App del técnico (carlos.ramos / Pluz2026!)
cd pluz-visits-mobile-application
flutter create --org pe.pluzenergia --project-name pluz_visits --platforms=android,ios .   # solo la primera vez
flutter run
```

1. En **Citas por asignar**, María Quispe espera técnico. El sistema sugiere a quien habla su idioma, trabaja en su zona y tiene menos visitas.
2. Asigna a Carlos Ramos: el panel muestra el WhatsApp que recibió María.
3. En la app, Carlos ve a María en su ruta, ordenada por horario y cercanía. **Iniciar ruta** avisa "en camino" al primer cliente con su código.
4. En la visita, el técnico escribe el código del cliente (el de María es `4827`), marca **Atendido** y el siguiente cliente recibe el aviso.
5. En **Resumen** y en **Indicadores** de la app sube la presencia del cliente.

## Tests

| Proyecto | Comando |
| --- | --- |
| Backend | `mvn test` (dominio + flujo completo por HTTP) |
| Web | `npm test` (Vitest) y `npm run e2e` (Chromium contra el backend real) |
| App | `flutter test` y `flutter test test/integration --dart-define=API_BASE_URL=http://localhost:8080/api/v1/` |

`.github/workflows/ci.yml` corre todo en GitHub Actions, incluido el flujo completo con el backend encendido.
