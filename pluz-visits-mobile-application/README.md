# Pluz Visits Mobile Application

App del técnico de campo para las visitas de factibilidad de Pluz Energía. Flutter con la misma estructura y
dependencias base que `restock-mobile-application`: bounded contexts con `domain`, `application`,
`infrastructure` y `presentation`, `flutter_bloc`, `get_it`, `go_router`, `http` y `flutter_secure_storage`.
Para el mapa usa `flutter_map` con OpenStreetMap (no necesita API key) y `url_launcher` para abrir la navegación.

## Qué hace

| Pantalla | Para qué |
| --- | --- |
| Ingresar | Usuario y clave del técnico. Los coordinadores son enviados al panel web. |
| Hoy | Visitas por hacer, botón **Iniciar ruta** (avisa "en camino" al primer cliente con su código), la visita a la que va y el resto de la ruta en orden. Avisa cuando la ruta se reordenó. Se actualiza sola cada 30 s. |
| Semana | Lunes a viernes con las visitas de cada día. |
| Mapa | Mapa real con la base, las paradas numeradas en orden y la parada actual con aro ámbar. **Cómo llegar** abre Google Maps. |
| Indicadores | Presencia del cliente frente a la meta de 80 %, atendidos, pendientes, reprogramados, ausentes y barras de la semana. |
| Detalle de la visita | Código de 4 dígitos que da el cliente (Atendiendo), **Marcar atendido**, **Cliente ausente**, datos del cliente, fotos revisadas por IA y guía del murete. |
| Chat | Respuestas rápidas ("Ya llegué", "No encuentro la casa"...). El cliente lo lee por el WhatsApp oficial de Pluz. |

## Estructura

```text
lib/
├── iam/            # inicio de sesión, token, cliente HTTP autenticado
├── workforce/      # perfil del técnico
├── routing/        # ruta del día, iniciar ruta, mapa (TodayBloc compartido por Hoy y Mapa)
├── scheduling/     # visitas, semana, detalle con código, atendido y ausente
├── communications/ # chat con el cliente
├── analytics/      # indicadores del técnico
└── shared/         # router, tema, widgets, ApiClient, storage
```

## Primera vez

Este repositorio trae `lib/`, `test/`, fuentes y el `AndroidManifest.xml` (con permiso de internet). Genera el
resto de carpetas nativas una sola vez:

```bash
flutter create --org pe.pluzenergia --project-name pluz_visits --platforms=android,ios .
flutter pub get
```

## Ejecutar

Levanta el backend (`pluz-visits-web-services`, `mvn spring-boot:run`) y luego:

```bash
flutter run                                                         # emulador Android: usa http://10.0.2.2:8080
flutter run --dart-define=API_BASE_URL=http://192.168.1.20:8080/api/v1/   # celular real en tu red
```

Usuario de prueba: `carlos.ramos`, clave `Pluz2026!`.

## Tests

```bash
flutter test                         # unitarios, BLoC y widgets
flutter test test/integration --dart-define=API_BASE_URL=http://localhost:8080/api/v1/   # contra el backend real
```
