# Arquitectura

<p class="kupo-eyebrow">Un solo motor de reglas, varias entradas</p>

KUPO tiene una API con las reglas, una base de datos para el dinero y varias entradas que la usan: la web, un bot de Telegram, una extensión de Chrome y un servidor MCP. Ninguna entrada decide por su cuenta: todas llaman a la misma API.

<!-- diagrama: arquitectura
[![Arquitectura de KUPO: entradas, API, base de datos y servicios externos](diagramas/arquitectura.svg)](diagramas/arquitectura.svg)

Fuente editable: [`diagramas/arquitectura.drawio`](diagramas/arquitectura.drawio).
-->

## Piezas

| Pieza | Dónde | Hace | No hace |
| --- | --- | --- | --- |
| Web | `apps/web` (Angular 22) | Todas las pantallas, el tour de la demo, el chat y la voz | No decide ninguna regla. Calcula en el navegador el seudónimo de las cédulas |
| API | `apps/api` (Java 25, Spring Boot 4.1) | Reglas, alertas, permisos, cadena de auditoría y análisis | No guarda cédulas, teléfonos ni correos en claro |
| Base de datos | Postgres 18 con PostGIS y pgvector | Dinero, estados y auditoría; el geovisor con PostGIS y la búsqueda por similitud del asistente con pgvector. Las migraciones son de Flyway | – |
| Bodega | Otra base, solo lectura ([Datos abiertos](datos.md)) | Contratos de SECOP I y II, precios de la Tienda Virtual y RUES | El cupo y los pagos no se deciden ahí |
| Bot de Telegram | `apps/telegram` (Python, sin dependencias) | Canal del asistente y de los reportes ciudadanos | No tiene reglas propias |
| Extensión de Chrome | `apps/extension` (Manifest V3) | Muestra el análisis de un contrato sobre la página de SECOP II | Solo lee |
| Servidor MCP | `apps/mcp` (Python) | Deja que un agente lea el libro abierto | Solo lectura: GET a una lista fija de rutas |
| Landing | `apps/design-system` (Astro) | La página de presentación y el sistema de diseño | – |
| Caddy y oauth2-proxy | `despliegue/` | TLS, cabeceras, login con Google, `Remote-User` | No deciden cargos |

Servicios externos, todos opcionales: Croma (DIAN, RUES y Procuraduría), DeepInfra (IA), ElevenLabs (voz) y una autoridad de sellado de tiempo. Sin llave o sin respuesta, cada uno tiene un respaldo ([Guía del back](desarrollo-api.md#servicios-externos)).

## La API por dentro

Cada módulo es un paquete con las mismas tres carpetas:

| Carpeta | Qué va |
| --- | --- |
| `domain` | Datos y reglas puras, sin Spring ni SQL. También los puertos, las interfaces hacia afuera |
| `application` | Los servicios: abren la transacción, aplican las reglas y guardan |
| `infrastructure` | Controladores, SQL contra otras bases y clientes de servicios externos |

Los módulos son: `cupo`, `proveedores`, `facturas`, `llamadas`, `alertas`, `colusion`, `reputacion`, `rendicion`, `blockchain`, `analisis`, `geo`, `beneficiarios`, `veeduria`, `radar`, `ai`, `asistente`, `demo` y `shared`. Se usan entre sí por sus servicios, no por HTTP. Varios se apagan con `MODULE_*`, y un módulo apagado no registra sus endpoints. La tabla con lo que hace cada uno está en la [Guía del back](desarrollo-api.md#cómo-está-organizado).

### Cómo se escribe

Todo lo que mueve dinero sigue el mismo orden, en una sola transacción:

1. Consultar lo externo (precios, DIAN, SECOP) **antes** del candado.
2. Bloquear la única fila de `emergencia`. Desde aquí los movimientos van de a uno.
3. Leer el estado, aplicar la regla y guardar.
4. Sellar: agregar un bloque a la cadena con el detalle, el cargo y la huella del estado de los datos.

Si algo falla, no queda nada a medias, ni el bloque.

## Decisiones técnicas

| Decisión | Por qué | Costo |
| --- | --- | --- |
| Una sola base para el dinero, con el candado en una fila | Dos contratos simultáneos no pueden gastar el mismo saldo. La regla y el sello van en la misma transacción | Las escrituras de dinero van de a una. `make carga` lanza 500 asignaciones simultáneas contra un rubro donde caben 100, y comprueba que entren exactamente 100 |
| SQL con `JdbcTemplate`; JPA solo en la cadena de auditoría | El SQL de las reglas se lee tal cual y se prueba contra la base real | Más SQL a mano |
| Dinero en pesos enteros y porcentajes en puntos básicos | Sin decimales no hay redondeos que descuadren. Un decimal en el JSON se rechaza | Tope de 100 billones por operación |
| Reglas puras en `domain`, sin Spring ni SQL | Se prueban solas y lo externo se cambia sin tocarlas | Más archivos por módulo |
| Cadena de hashes más sello de tiempo externo | Un registro viejo editado rompe la verificación. El sello de una autoridad (RFC 3161) acota una reescritura total a una hora | Es una cadena en nuestra base, no una red distribuida |
| La IA lee y explica, nunca decide | Una regla o una persona decide, así queda auditable | Las respuestas de la IA no pueden cambiar un estado |
| Datos personales como huellas | Cédulas, teléfonos, correos y chats se guardan como HMAC. La cédula de las entregas se convierte en el navegador | Es seudonimización: con la sal se revierte ([datos personales](beneficiarios.md)) |
| Sin respuesta no se aprueba a ciegas | Sin precio de referencia o sin respuesta de la DIAN, queda en revisión | Más trabajo para el supervisor cuando una fuente cae |
| `Idempotency-Key` en los POST | Reintentar no duplica un contrato | El front debe generar la llave una vez por intento |
| Dos APIs con la misma imagen | `api` sirve datos reales y `api-demo` la demo, sobre otra base y con otro `MODO_DATOS` | Dos contenedores y dos bases |
| Avisos en vivo por WebSocket, sin datos | Las pantallas se actualizan sin consultar a cada rato, y el aviso solo dice qué área cambió | Los avisos viven en memoria: con varias copias de la API habría que repartirlos |

Las decisiones de producto, como las fases de la urgencia y los umbrales, están en [Decisiones del diferenciador](decisiones.md) y [Requerimientos](requerimientos.md).

## Tecnologías

<!-- diagrama: tecnologias
[![Tecnologías de KUPO por capa](diagramas/tecnologias.svg)](diagramas/tecnologias.svg)

Fuente editable: [`diagramas/tecnologias.drawio`](diagramas/tecnologias.drawio).
-->

| Capa | Tecnología |
| --- | --- |
| Web | Angular 22 y TypeScript 6; pruebas con Vitest |
| API | Java 25, Spring Boot 4.1, Flyway, springdoc (OpenAPI) y WebSocket |
| Datos | Postgres 18 con PostGIS 3.6 y pgvector; bodega de datos abiertos en solo lectura |
| Bot y MCP | Python; el bot sin dependencias y el MCP con el SDK oficial, fijado con `uv` |
| Diseño | Fiorino, el sistema de diseño, y la landing en Astro |
| Borde | Caddy con TLS 1.3 poscuántico y oauth2-proxy para Google |
| Entrega | Docker Compose, imágenes en GHCR firmadas con cosign y con SBOM, y despliegue con GitHub Actions |

## Despliegue

Una VM con Docker Compose. Caddy recibe el tráfico y sirve el web. La API y Postgres quedan en la red interna.

<!-- diagrama: despliegue
[![Despliegue de KUPO en una VM: Caddy, oauth2-proxy, API real, API demo y Postgres](diagramas/despliegue.svg)](diagramas/despliegue.svg)

Fuente editable: [`diagramas/despliegue.drawio`](diagramas/despliegue.drawio).
-->

Los pasos, el login, los datos reales y el despliegue automático están en [Despliegue en una VM](despliegue.md).
