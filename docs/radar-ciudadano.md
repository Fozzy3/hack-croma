# Radar ciudadano contra entregas fantasma

La factura dice «recibido», pero en la vereda nadie vio los tanques. La comunidad es la única que sabe si la ayuda llegó. Cada orden de entrega lleva un QR; quien lo escanea responde «llegó», «no llegó» o «llegó incompleto», con una foto opcional. Si tres personas distintas dicen que no llegó una entrega que ya tiene recibido, se abre una alerta roja **prioritaria** para el supervisor y **el pago de esa factura se retiene (F10)** hasta que la resuelva. Los demás pagos del proveedor siguen: tres reportes sin verificar no bastan para congelar a una empresa.

## Flujo

1. El funcionario abre el contrato y toca «QR para la comunidad»: sale una hoja para imprimir con el QR y cómo responder. La hoja dice qué se entrega y dónde, no el proveedor ni el valor.
2. La comunidad (la junta, quien recibe) escanea el QR. Abre `https://<dominio>/confirmar/<token>`, sin sesión ni menú, o el bot con `t.me/<bot>?start=<token>`.
3. Elige la respuesta y, si quiere, una foto. La respuesta se sella en la cadena, solo con su huella.
4. Con `RADAR_UMBRAL` (3) personas distintas que dicen «no llegó» sobre una entrega cuya factura tiene recibido, se abre la alerta `entrega_fantasma` sobre esa factura. Desde ese momento `POST /facturas/{id}/pagar` responde 409 con la regla **F10** para **esa** factura, y la alerta sale primero en la bandeja del supervisor. Las demás facturas del proveedor se pagan si cumplen lo de siempre.
5. El supervisor la resuelve en `/alertas` como cualquier otra. Al liberarla, F10 deja de retener esa factura. Si la confirma sobre una factura que ya estaba pagada, la factura no pasa a «rechazada» (el dinero ya salió y su valor no se libera para volver a facturar); queda en la cadena y en el expediente.

## Qué cuenta como «no llegó»

- Respuestas `no_llego` al QR de esa asignación.
- Reportes de la [veeduría](veeduria.md) de tipo `no_llego` del mismo municipio, desde que se creó la asignación. Sin polígonos municipales en el repo, el municipio del reporte ya viene del centro DIVIPOLA más cercano (hasta 35 km), y aquí se compara por nombre (y departamento, si los dos lo traen). No se usa PostGIS.
- Se cuentan **personas**, no mensajes. Por Telegram, quien responde es el mismo HMAC de la veeduría (`telegram:<huella del chat>`): quien reporta por los dos lados cuenta una vez. Por la web es el HMAC de la IP: varias personas detrás de la misma red cuentan como una (se queda corto, nunca se infla).
- Solo facturas con recibido (registradas o pagadas). Si la comunidad respondió antes del recibido, la cuenta se hace cuando alguien lo firma.
- Una alerta por factura. Si el supervisor la libera, la misma entrega no la vuelve a abrir sola.

## El token del QR

- 128 bits en base32 (26 caracteres `a-z2-7`): cabe en el `start` de Telegram y en una URL sin escapar. No lleva ids, nombres ni montos.
- Es `HMAC-SHA256(VEEDURIA_SECRETO, semilla)` recortado, con una semilla de 128 bits al azar por asignación. La base guarda la semilla y el SHA-256 del token, nunca el token: sin el secreto no se rehace con lo que hay en la base. Con el secreto, el mismo QR se vuelve a imprimir cuantas veces haga falta.
- `POST /entregas/qr/{asignacionId}/rotar` (coordinador o supervisor) cambia la semilla: el QR viejo deja de servir, las respuestas quedan. Queda sellado.
- Un token mal escrito, inventado o rotado responde lo mismo: 404, «ese código de entrega no existe o ya no sirve».

## Foto

- Una por respuesta, JPEG o PNG reconocidos por sus primeros bytes, hasta 700 KB y 8000 píxeles por lado (se miran las dimensiones antes de decodificar: una imagen enorme de un solo color pesa pocos KB).
- Se decodifica a píxeles y se vuelve a codificar desde cero, a 1600 px como máximo. EXIF (con el GPS), XMP, IPTC y comentarios no sobreviven; si el resultado los trajera, no se guarda. Se guarda en la base (`entrega_foto`, bytea). El original nunca se guarda ni se sirve.
- La web la achica en el celular antes de mandarla (canvas a JPEG); el bot baja el tamaño más grande que Telegram ofrezca por debajo de 700 KB. La garantía es la re-codificación de la API, no eso.
- La ve solo el supervisor: `GET /entregas/fotos/{id}` con `X-Rol: supervisor`.
- La orientación EXIF se pierde con lo demás: una foto girada en el celular puede verse de lado.

## API

| Ruta | Quién | Qué |
|---|---|---|
| `GET /entregas/qr/{asignacionId}` | `X-Rol` | Enlaces web y Telegram (llevan el token) |
| `GET /entregas/qr/{asignacionId}.png` y `.svg` | `X-Rol` | El QR para imprimir |
| `POST /entregas/qr/{asignacionId}/rotar` | coordinador o supervisor | QR nuevo |
| `GET /entregas/confirmar/{token}` | público | Ítem, unidad, cantidad y municipio. Sin ids ni proveedor |
| `POST /entregas/confirmar/{token}` | público o el bot | `{"respuesta": "llego"\|"no_llego"\|"incompleto", "foto": "<base64 o data URL>"}`. El bot agrega `X-Veeduria-Token` y `"respondente": "<huella del chat>"`. `201` con `{ticket: "RC-000001", respuesta, foto, huella, aviso}`; `409` si esa persona ya respondió; `429` por límites |
| `GET /entregas/radar` | abierto | Respuestas por asignación, con k-anonimato |
| `GET /entregas/fotos/{id}` | supervisor | La foto ya limpia |

En la demo, `X-Rol` lo declara la página y no autentica; con datos reales debe ser el cargo de ese correo. El POST público no pide `X-Api-Token` (ApiTokenFilter lo deja pasar) y Caddy lo deja pasar sin sesión, igual que el GET.

## Límites

- Por IP: `RADAR_LIMITE_IP_MINUTO` (30) lecturas y respuestas por minuto, en memoria. El bot no cuenta por IP (todo le sale de la misma), cuenta por chat.
- Por persona: `RADAR_LIMITE_HORA` (10) respuestas por hora. Por QR: `RADAR_LIMITE_QR_HORA` (200) por hora.
- Una respuesta por persona y entrega.
- Lo de siempre de LimitesFilter: escrituras por minuto e IP, y cuerpo de hasta 1 MB.

## Cadena

- Cada respuesta: `radar respuesta #N | huella <sha256> | estado <huella>`. Ni la respuesta, ni la entrega, ni quién.
- La alerta: `alerta #N abierta | entrega_fantasma | factura #F | asignación #A | radar ciudadano | estado …`.
- Las tablas del radar no entran en la huella de `Movimientos` (son reportes sin verificar); la alerta sí, porque vive en `alerta`.

## k-anonimato en lo público

Lo que se publica y podría señalar a personas naturales sale con k = 5 (`KAnonimato.java`): de 1 a 4 llega `"<5"`, el 0 y desde 5 llegan tal cual. Si un grupo publica su total y solo una celda quedó oculta, se oculta también la menor visible (`"≥5"`), para que no se despeje restando.

- `GET /veeduria/municipios`: `reportes`, `vecinos` y cada tipo de `tipos`.
- `GET /veeduria/alertas`: `reportes` y `vecinos`.
- `GET /beneficiarios/cobertura`: `entregas`, `atendidos` y `duplicados` por vereda; con las entregas ocultas, `indice` llega `null` (con los hogares afectados despejaría las entregas). `protegida: true` avisa.
- `GET /geo/3w`: `entregas` por municipio y la `cantidad` de cada actividad de tipo entrega (las asignaciones son contratos con empresas y van completas).
- `GET /entregas/radar`: respuestas y fotos por asignación.

Los servicios siguen con el número real para las reglas (umbral de F10, alertas, reputación); el supervisor lo ve en la evidencia de la alerta.

## Variables

| Variable | Para qué |
|---|---|
| `VEEDURIA_SECRETO` (o `VEEDURIA_TOKEN`) | Llave del token del QR y del HMAC de quien responde. Sin ninguna, el QR responde 503. Si cambia, los QR impresos dejan de servir |
| `RADAR_WEB_URL` | Dónde vive `/confirmar/{token}` (va dentro del QR). Por defecto `http://localhost:4200` |
| `TELEGRAM_BOT_USUARIO` | `@usuario` del bot para el enlace `t.me`. Vacío = sin enlace de Telegram |
| `RADAR_UMBRAL` | Personas distintas con «no llegó» para abrir la alerta (3) |
| `RADAR_LIMITE_HORA`, `RADAR_LIMITE_QR_HORA`, `RADAR_LIMITE_IP_MINUTO` | Límites (10, 200, 30) |
| `MODULE_RADAR` | `false` apaga el QR y las respuestas. F10 sigue mirando las alertas que ya estén abiertas |
