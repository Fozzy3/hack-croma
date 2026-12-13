# Diagramas

Salen del código, de `despliegue/compose.yml`, del `Caddyfile` y de los flujos de GitHub Actions, no de memoria. Este archivo lo escribe `generar.py`: se edita el `.json` y se vuelve a generar.

| Diagrama | Final | Fuente editable |
|---|---|---|
| [Arquitectura](#arquitectura) | [`arquitectura.svg`](arquitectura.svg) | [`arquitectura.json`](arquitectura.json) |
| [Tecnologías](#tecnologias) | [`tecnologias.svg`](tecnologias.svg) | [`tecnologias.json`](tecnologias.json) |
| [Recorrido del dinero](#recorrido-dinero) | [`recorrido-dinero.svg`](recorrido-dinero.svg) | [`recorrido-dinero.json`](recorrido-dinero.json) |
| [Llamada y caminos](#llamada-rutas) | [`llamada-rutas.svg`](llamada-rutas.svg) | [`llamada-rutas.json`](llamada-rutas.json) |
| [Modelo de datos](#modelo-datos) | [`modelo-datos.svg`](modelo-datos.svg) | [`modelo-datos.json`](modelo-datos.json) |
| [Despliegue](#despliegue) | [`despliegue.svg`](despliegue.svg) | [`despliegue.json`](despliegue.json) |

## Cómo se editan

1. Cambiar el texto, los nodos o las flechas en el `.json`. No hay que mover coordenadas: las cajas crecen con el texto.
2. Generar, desde la raíz del repo:

```bash
npm ci --prefix apps/web                 # una vez: de ahí salen las fuentes
uv run docs/diagramas/generar.py         # todos, y este README
uv run docs/diagramas/generar.py despliegue   # uno solo
```

`generar.py` se detiene si un texto no cabe, si una flecha cruza una caja ajena o pisa el título de un grupo, o si una etiqueta tapa algo. Aun así hay que mirar el resultado a 390 y a 1440 px.

## Cómo se usan

- Cada SVG es autocontenido: lleva adentro los íconos y solo las letras que usa. Sin script ni archivos remotos.
- Mide 720 px de ancho. A 360 px ningún texto baja de 11 px.
- Llevan `role="img"`, `<title>` y `<desc>`. En un `<img>` hay que poner además el `alt`: es el texto alternativo de abajo.
- El borde punteado significa «previsto» o «solo si está configurado».

**Para animar la arquitectura**, el SVG se pone dentro de la página. Cada nodo, capa y flecha es un elemento con `id` fijo (`nodo-web`, `capa-vm`, `arista-web-api-real`); dentro de cada flecha, la línea es `.linea` y la punta, `.punta`. [`arquitectura.json`](arquitectura.json) es la única fuente: nodos con su `capa`, `estado` y `descripcion`, capas y aristas. Las aristas con `"dibujada": false` son relaciones ciertas que no se dibujan para no llenar el diagrama; no tienen elemento en el SVG. Una arista sin `id` en el JSON usa `arista-<de>-<a>`, sin el prefijo `nodo-`.

**Cuando algo previsto llega a producción**, se cambia `"estado": "previsto"` por `"estado": "en producción"` en su nodo y se genera otra vez. El borde punteado, el rótulo «Previsto», la leyenda y el texto alternativo salen de ahí. Hoy solo está previsto `nodo-sello`.

## Créditos

Logos de [svgl](https://svgl.app), [devicon](https://devicon.dev) y [gilbarbara/logos](https://github.com/gilbarbara/logos), y el de Caddy, de su sitio; son marcas de sus dueños. Los demás íconos son de [Lucide](https://lucide.dev) (ISC). Letras: IBM Plex Sans y JetBrains Mono (SIL OFL 1.1).

<a id="arquitectura"></a>

## Arquitectura

![KUPO en producción](arquitectura.svg)

**Texto alternativo.** Arquitectura de KUPO en producción, de arriba hacia abajo. Las personas entran por el navegador. El vecino que escanea el QR de una entrega entra sin sesión y solo puede ver y responder esa entrega. La extensión de Chrome y los agentes MCP consultan la misma API. Todo llega por HTTPS a una máquina virtual de Google Cloud con Docker Compose. Ahí, un proxy de entrada termina el TLS y pasa la petición a Caddy, que sirve la web y le pregunta a oauth2-proxy si la sesión de Google vale. Con sesión de Google la petición va a la API de datos reales; con «Probar la demo» va a la API de la demo. Las dos son la misma imagen con dos bases de PostgreSQL separadas: la real y la de datos ficticios. El bot de Telegram, si está configurado, usa las mismas API. Cada movimiento queda en el registro verificable, una cadena de huellas SHA-256 dentro de cada base. Cada hora, si hubo cambios, DigiCert sella la huella de esa cadena con un sello de tiempo externo. Las API leen la bodega de datos abiertos y, si están configurados, consultan Croma, DeepInfra y ElevenLabs, que pone la voz de la llamada, del asistente y de la rendición de cuentas. El inicio de sesión usa Google y el mapa base viene de OpenStreetMap.

**Sale de:** `despliegue/compose.yml`, `despliegue/README.md`, `despliegue/desplegar.sh`, `apps/web/Caddyfile`, `apps/web/Dockerfile`, `docker/demo/reiniciar.sh`, `docker/real/cargar.py`, `docker/postgres/Dockerfile`, `apps/api/src/main/resources/application.yml`, `shared/Movimientos.java`, `blockchain/application/SelloService.java`, `blockchain/infrastructure/tsa/TsaHttp.java`, `ciudadania/application/CiudadaniaService.java`, `rendicion/infrastructure/elevenlabs/ElevenLabsVoz.java`, `asistente/infrastructure/web/AsistenteConfigController.java`, `shared/croma/ConCroma.java`.

<a id="tecnologias"></a>

## Tecnologías

![Con qué está hecho KUPO](tecnologias.svg)

**Texto alternativo.** Tecnologías de KUPO por capa. Lo que se ve: Angular 22 con TypeScript, Astro 7 para la portada y Leaflet para el mapa. Otras entradas: extensión de Chrome, bot de Telegram en Python y servidor MCP en Python. La puerta: Caddy 2.11 y oauth2-proxy 7.15 con Google. La API: Java 25, Spring Boot 4.1, WebSocket para los avisos en vivo, PDFBox para leer facturas y ZXing para los códigos QR. Los datos: PostgreSQL 18 con PostGIS y pgvector, Flyway para las migraciones y una bodega aparte con datos abiertos. Solo si está configurado: DeepInfra, ElevenLabs y Croma. La operación: Docker Compose en Google Cloud, GitHub Actions, imágenes firmadas con Cosign y revisión con Trivy y gitleaks.

**Sale de:** `apps/web/package.json`, `apps/design-system/package.json`, `apps/web/Dockerfile`, `apps/api/pom.xml`, `apps/api/Dockerfile`, `apps/telegram/Dockerfile`, `apps/mcp/pyproject.toml`, `apps/extension/manifest.json`, `docker/postgres/Dockerfile`, `despliegue/compose.yml`, `.github/workflows`, `apps/api/src/main/resources/application.yml`.

<a id="recorrido-dinero"></a>

## Recorrido del dinero

![Siete pasos, y en cada uno KUPO puede frenar](recorrido-dinero.svg)

**Texto alternativo.** Recorrido del dinero en siete pasos, con las reglas que lo frenan. 1, cupo: el coordinador choca con C3, sin puntos suficientes, y C7, tope bajo lo asignado; el ordenador, con C10, si retira dinero ya contratado. 2, proveedor: con antecedentes declarados queda rechazado; con otras señales, como no declarar sus beneficiarios finales, queda en revisión y no contrata. 3, contrato: U1 urgencia vencida, U2 tope de la fase, U3 falta la justificación, P1 proveedor sin aprobar, P2 máximo del proveedor, P3 reputación, C2 saldo del actor y C1 cupo del rubro; lo retienen U4, justificación de menos de 150 caracteres en la fase 3, el sobreprecio, una actividad distinta a la del rubro, la compra repetida o la colusión. 4, factura: F1 duplicada, F6 no existe en la DIAN, F7 anulada, F8 endosada, F9 con reclamo, F3 otro NIT y F2 supera el contrato; la retienen, entre otras, una fecha anterior a la emergencia o un cobro previo en SECOP; si la DIAN o SECOP no responden, queda sin verificar y retenida. 5, recibido: F4, no lo confirma quien pidió el gasto. 6, llamada a las familias: si no recibieron, recibieron menos o era otra cosa, el pago se retiene. 7, pago: se revisan otra vez F8 y F9 en la DIAN, F10 si la comunidad reporta que esa entrega no llegó, que frena solo esa factura hasta que decide el supervisor, y F5 por cualquier pendiente. Cada movimiento queda en el registro verificable. Con datos reales suena una sola llamada en vivo, sin respuestas simuladas; y si la DIAN no responde, la factura queda sin verificar y solo sigue si el supervisor la aprueba por escrito.

**Sale de:** `docs/reglas.md`, `cupo/application/CupoService.java`, `cupo/domain/Fase.java`, `proveedores/application/ProveedorService.java`, `facturas/application/FacturaService.java`, `facturas/infrastructure/dian/DianSimulada.java`, `llamadas/application/LlamadaService.java`, `alertas/application/AlertaService.java`, `shared/web/CodigoError.java`, `shared/web/RolesConfig.java`, `shared/Movimientos.java`.

<a id="llamada-rutas"></a>

## Llamada y caminos

![Qué pasa cuando la familia contesta](llamada-rutas.svg)

**Texto alternativo.** Recorrido de la llamada al beneficiario, tal como está programada hoy. Cuando la factura tiene el recibido completo y ninguna alerta abierta, el supervisor lanza una ronda de cinco familias: cuatro respuestas simuladas y una en vivo. Con datos reales suena una sola llamada en vivo, sin simuladas. Habla la voz del celular o, si está configurado, ElevenLabs. Se pregunta cuántas unidades llegaron y, si la factura lo trae, la marca o la presentación; nunca se dice lo esperado. Una regla compara la respuesta con la factura, con 10 % de tolerancia. Si cuadra, el veredicto es confirmado y el pago puede seguir. Si la familia dice «No sé», no hay veredicto ni alerta, y la reputación no se mueve. Si no cuadra, se abre una alerta, beneficiario_no_recibio, entrega_incompleta o atributo_distinto, y el pago se frena. Otras dos alertas no salen de la respuesta: telefono_compartido, al lanzar la ronda, y sin_respuesta, al cerrarla. El supervisor la libera, y el pago puede seguir, o la confirma, y la factura queda rechazada. Si la familia dice que no recibió o que recibió menos, la conversación sigue con la voz del celular o con botones en la pantalla. Primero se le ofrece contarle qué puede hacer. Después se le pregunta si hay un riesgo urgente; si lo hay, lo primero es llamar al 123. Si no lo hay, se le pregunta si les pasó a otras familias. Luego elige entre derecho de petición, veeduría ciudadana o acción de tutela: KUPO recomienda la petición, la veeduría si les pasó a varias familias o la tutela si hay urgencia, pero nunca elige por ella. Si autoriza guardar lo que contó, se abre un caso con número y un borrador que solo ella ve. La persona lo lee, lo corrige, lo autoriza, lo firma y lo presenta; KUPO nunca lo presenta. Si dos veces seguidas no se le entiende, la voz calla y quedan los botones. Si pide hablar con una persona, queda el aviso para el supervisor y se le da el teléfono de la Defensoría del Pueblo. Aparte, se puede preparar un borrador de denuncia con los datos del caso y sin datos de la familia. KUPO nunca lo envía: la persona lo lleva a la Personería, la Contraloría, la Procuraduría o la Fiscalía.

**Sale de:** `llamadas/application/LlamadaService.java`, `llamadas/domain/Cotejo.java`, `llamadas/infrastructure/web/LlamadaController.java`, `llamadas/application/DenunciaService.java`, `llamadas/domain/Denuncia.java`, `facturas/application/FacturaService.java`, `alertas/application/AlertaService.java`, `reputacion/domain/Reputacion.java`, `docs/llamada.md`, `docs/ciudadania.md`, `ciudadania/application/CiudadaniaService.java`, `ciudadania/domain/Ruta.java`, `apps/web/src/app/core/rutas.ts`, `apps/web/src/app/features/ciudadania`, `apps/web/src/app/features/llamada`.

<a id="modelo-datos"></a>

## Modelo de datos

![41 tablas y un camino principal](modelo-datos.svg)

**Texto alternativo.** Modelo de datos de KUPO. El camino principal: un actor hace compromisos de dinero y pide asignaciones, que son los contratos. Cada asignación consume un rubro y se le da a un proveedor. Cada asignación puede tener varias facturas. Una factura tiene una verificación, varios recibidos y varias llamadas. Un proveedor tiene una verificación y varios eventos de reputación; un evento puede venir de una llamada, y cada llamada deja como mucho uno. Una alerta apunta a un proveedor, a una asignación o a una factura: exactamente a uno. La tabla emergencia tiene una sola fila y sirve de candado para las escrituras de dinero. La ciudadanía tiene cinco tablas: un ciudadano, que es solo una huella, tiene sus ayudas, sus novedades y sus casos, y cada caso guarda sus eventos. Las ayudas y los casos apuntan a una asignación; una ayuda puede venir de una llamada. Aparte están las tablas de control, como sorteo, historia_cuadre e intento_bloqueado; las de la comunidad, con entregas, códigos QR, confirmaciones y reportes; las del registro verificable, ledger_entries y sello_tiempo; y las de apoyo, con el agente atacante, la IA y el mapa. El mapa y la IA usan PostGIS y pgvector.

**Sale de:** `apps/api/src/main/resources/db/migration (se aplicaron las 25 migraciones en un PostgreSQL limpio y se leyeron sus tablas y llaves)`, `shared/Movimientos.java`, `ciudadania/application/CiudadaniaService.java`, `docs/modelo-datos.md`.

<a id="despliegue"></a>

## Despliegue

![De un commit a producción](despliegue.svg)

**Texto alternativo.** Camino de un commit a producción. Antes de confirmar, un gancho que se activa con make hooks busca secretos en el equipo de quien programa. En cada cambio, GitHub Actions corre dos flujos: ci prueba la API, la web, el bot, el servidor MCP y la extensión; seguridad busca secretos y vulnerabilidades en los flujos, las dependencias y la imagen de la API. Una persona pone una etiqueta de versión, sin que se exija que ci ni seguridad estén en verde, y eso arranca release: busca secretos otra vez, construye seis imágenes con su inventario de componentes, las publica en GitHub Packages y las firma con Cosign. Después despliegue entra a Google Cloud con una identidad temporal, lee la llave de acceso en Secret Manager, abre un túnel privado a la máquina virtual y corre desplegar.sh, que baja las imágenes, levanta los contenedores, espera a que estén sanos y vuelve a sembrar la demo. Por último consulta /health hasta veinte veces. Si responde UP, la versión queda en producción. Si no, o si desplegar.sh falla, vuelve a las imágenes y la configuración anteriores; las migraciones de la base no se deshacen.

**Sale de:** `.githooks/pre-commit`, `.github/workflows/ci.yml`, `.github/workflows/seguridad.yml`, `.github/workflows/gitleaks.yml`, `.github/workflows/release.yml`, `.github/workflows/despliegue.yml`, `despliegue/desplegar.sh`, `despliegue/README.md`.
