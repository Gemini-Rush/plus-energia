# Costo aproximado del asistente (versión ideal: Jev + Claude Sonnet 5.5 + WhatsApp oficial)

> Estimación con precios públicos al 2 de diciembre de 2026. Es una aproximación con supuestos explícitos, no una cotización.

## 1. Volumen de referencia

Según la data de Pluz (`RETO_FACTIBILIDADES_DATA_MAYO_NOV.xlsx`), hubo **16 845 factibilidades** entre mayo y mediados de noviembre de 2026. Eso da unas **2 630 citas al mes** (≈ 105 por día hábil).

## 2. Precios oficiales usados

| Servicio | Precio | Nota |
|---|---|---|
| **Jev** (TypeSafe) | US$0.042 / millón de tokens de entrada · salida **gratis** | TypeSafe no tiene una página de precios propia. El precio sale de su listado en OpenRouter y AI/ML API. |
| **Claude Sonnet 5.5** | US$2 / M de entrada · US$10 / M de salida · US$2.50 / M por escritura en caché | La página oficial muestra la lectura de caché a US$0.20 / M en una tabla y a US$0.10 / M en otra. Se usó **US$0.20**, el valor conservador. |
| **WhatsApp Business Platform – Perú** (desde el 1 oct 2026) | Marketing US$0.08085 · **Utilidad US$0.0345** · Autenticación US$0.0345 · **Servicio US$0.0300** por mensaje entregado | Se cobra por mensaje. |

Cambios de Meta del 1 de octubre de 2026 que encarecen el servicio:
- **Los mensajes de servicio vuelven a cobrarse.** Cada número tiene **1 000 gratis al mes**, que no se acumulan al mes siguiente.
- **Las plantillas de utilidad ahora se cobran** aunque la ventana de 24 h esté abierta. Antes eran gratis dentro de la ventana.
- Perú subió sus tarifas de utilidad y autenticación (≈ +50 %).
- Desde abril de 2026 se puede facturar en soles (PEN).

## 3. Supuestos por cita

**WhatsApp**

| Tipo | Cantidad por cita | Detalle |
|---|---|---|
| Plantillas de utilidad | 4.4 | Primer mensaje, técnico asignado, "en camino" con el código, cierre, y un recordatorio para el 40 % que no responde |
| Mensajes de servicio | 8 | Respuestas en la conversación: dirección, medidor, horarios, confirmación, dudas |

**IA**

| Modelo | Uso por cita |
|---|---|
| Jev | 8 mensajes del cliente × 2 decisiones × ~800 tokens |
| Sonnet 5.5 (texto) | 8 respuestas × (~3 000 tokens de entrada, 2 000 de ellos en caché, + 150 de salida) |
| Sonnet 5.5 (visión) | 2 fotos (fachada y medidor) × (~2 100 tokens de entrada + 200 de salida) |
| Margen | +50 % sobre Sonnet, por razonamiento y reintentos |

## 4. Costo por cita

| Concepto | Costo por cita |
|---|---|
| Jev | US$0.0005 |
| Sonnet 5.5 | US$0.044 – 0.065 |
| WhatsApp (versión ideal) | US$0.38 |
| **Total** | **≈ US$0.43 – 0.45** |

## 5. Costo mensual (≈ 2 630 citas)

| Concepto | Versión ideal | Versión optimizada |
|---|---|---|
| Jev | US$1.4 | US$1.4 |
| Claude Sonnet 5.5 | US$115 – 172 | US$115 – 172 |
| WhatsApp: utilidad | US$400 | US$309 |
| WhatsApp: servicio (descontando 1 000 gratis) | US$602 | US$365 |
| **Total al mes** | **≈ US$1 120 – 1 175** | **≈ US$790 – 850** |
| **Por cita** | **≈ US$0.43 – 0.45** | **≈ US$0.30 – 0.32** |

**Versión optimizada:**
- Junta el resumen y los botones en un solo mensaje.
- Elimina el aviso de cierre.
- Baja de 8 a unos 5 mensajes de servicio por cita.

## 6. Lectura para el pitch

- **El costo es WhatsApp, no la IA.** Jev cuesta menos de US$2 al mes porque su salida es gratis. Sonnet es solo el 10–15 % del total.
- **Cada cita cuesta menos de medio dólar** y busca evitar que un técnico viaje a una casa vacía (hoy solo el 10 % de los clientes está presente). Si se tiene el costo de una visita fallida, esa comparación es el argumento más fuerte.
- **Hay margen para bajar:**
  - Meta ofrece tarifas por volumen para utilidad. El umbral para Perú está en su tarifario y no aparece publicado en las fuentes revisadas.
  - Hay menos mensajes con buenos botones.
  - Se puede usar Haiku 5.5 (US$0.10 / US$0.50 por millón) en lugar de Sonnet para las respuestas simples.

## 7. No incluido

- Servidores (backend Spring Boot, servicio del asistente y base de datos).
- Comisión de un proveedor de WhatsApp (BSP) si no se usa la Cloud API de Meta directamente.
- Costos de implementación e integración con SAP.

Los precios de Meta cambian cada trimestre. Antes de presentarlos como definitivos, hay que revisar el tarifario vigente.

## Fuentes

- [Meta – Pricing on the WhatsApp Business Platform](https://developers.facebook.com/documentation/business-messaging/whatsapp/pricing)
- [SleekFlow – WhatsApp Business API Pricing (tarifas por país, 1 oct 2026)](https://help.sleekflow.io/en_US/pricing)
- [Gupshup – Changelog octubre 2026 (alza de tarifas en Perú)](https://partner-docs.gupshup.io/changelog/october-2026)
- [Anthropic – Claude Sonnet 5.5, ficha del modelo y precios](https://platform.claude.com/docs/ja/models/sonnet-5-5/overview)
- [SmartScope – Discrepancia de precio de caché en Sonnet 5.5](https://smartscope.blog/en/blog/claude-sonnet-5-5-cache-read-price-cut-2026/)
- [OpenRouter – TypeSafe Jev 1.13](https://openrouter.ai/models/typesafe/jev-1.13)
- [eesel – TypeSafe Jev pricing](https://www.eesel.ai/blog/typesafe-jev-pricing)
