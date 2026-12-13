# Veeduría ciudadana

Cualquier persona le escribe al bot «en mi vereda no llegó nada», comparte su ubicación y eso abre una alerta sobre los contratos de su municipio. Es un **reporte ciudadano, sin verificar**: pone a mirar, no acusa a nadie ni frena pagos.

## Flujo

1. En Telegram, `/reportar` (o compartir la ubicación sin comando). Abierto a todos: no depende de `TELEGRAM_IDS_REALES`.
2. El bot pide la ubicación con el botón de Telegram, o «municipio, departamento» escrito.
3. Pide en pocas palabras qué pasó. `/reportar no llegó nada` ya trae el texto.
4. Llama a `POST /veeduria/reportes` y responde con el ticket (`VC-000042`), el tipo, el municipio, cuántos vecinos más reportaron lo mismo en 24 horas y cuántos contratos hay en el municipio.
5. En la web aparece en `/alertas` (sección «Veeduría ciudadana») y en el geovisor (rombos morados con su leyenda), siempre con el rótulo «Reporte ciudadano, sin verificar».

## API

`POST /veeduria/reportes`, con `X-Veeduria-Token: $VEEDURIA_TOKEN` (no `X-Rol`: lo llama un bot, no un rol). Si la API tiene `API_TOKEN`, también `X-Api-Token`. Acepta `Idempotency-Key`: el bot manda una por mensaje y el reintento no cuenta doble.

```json
{"texto": "En mi vereda no llegó nada", "lat": 4.8012, "lon": -75.7234, "municipio": null,
 "canal": "telegram", "reportante": "<huella del chat>"}
```

- `lat`/`lon` o `municipio` («Pereira, Risaralda»). `canal`: `telegram`, `whatsapp`, `web` u `otro`.
- `reportante`: algo estable por persona y canal. El bot manda un SHA-256 del chat con su token como sal; la API le aplica un HMAC con `VEEDURIA_SECRETO` antes de guardarlo.

Responde `201`:

```json
{"ticket": "VC-000042", "reporte": 42, "alerta": 7, "tipo": "no_llego", "tipoNombre": "No llegó",
 "municipio": "Pereira", "departamento": "Risaralda", "resolucion": "centroide", "reportes": 4, "vecinos": 3,
 "contratos": 2, "valor": 500000, "nueva": false, "huella": "<sha256>", "aviso": "Reporte ciudadano, sin verificar…"}
```

Errores: `400` sin texto o sin municipio que se pueda ubicar; `401` token que no coincide; `429` más de `VEEDURIA_LIMITE_HORA` reportes de la misma persona en una hora; `503` sin `VEEDURIA_TOKEN`.

Lecturas abiertas, sin datos de quien reporta: `GET /veeduria/alertas` (con los tres últimos textos saneados) y `GET /veeduria/municipios` (conteo por municipio para el mapa). Sus conteos van con k-anonimato: de 1 a 4 reportes o vecinos llega `"<5"` ([radar-ciudadano.md](radar-ciudadano.md#k-anonimato-en-lo-público)).

Los reportes `no_llego` también cuentan para el [radar ciudadano](radar-ciudadano.md): con tres personas distintas sobre una entrega que ya tiene recibido, se abre `entrega_fantasma`, prioritaria para el supervisor, y se retiene el pago de esa factura (F10).

## Reglas

- **Municipio.** Primero por polígono: si `geo_features` tiene límites municipales (`category = 'municipio'`, con `departamento` en `properties`), PostGIS dice dónde cae el punto. Hoy el repo no trae esos polígonos, así que se usa el centro DIVIPOLA más cercano (hasta 35 km), que puede fallar en los bordes; la respuesta lo dice en `resolucion`. Para cargarlos: un `INSERT INTO geo_features (name, category, geom, properties)` por municipio desde el shapefile del DANE (MGN).
- **Tipo.** Palabras clave, sin IA, para que funcione sin red: cobro indebido, mala calidad, llegó incompleto, no llegó, otro (en ese orden de prioridad). Están en `TipoReporte.java`.
- **Deduplicado.** Una alerta por municipio y tipo cada 24 horas desde que se abrió; los reportes siguientes suben `reportes`, y `vecinos` cuenta personas distintas.
- **Contratos.** Las asignaciones de la plataforma en el municipio (aceptadas o en revisión): cuántas, valor y las tres mayores. Si quedan cupos y el warehouse responde, se completan con contratos del sismo en SECOP, solo como contexto.
- **Cadena.** Cada reporte se sella con su huella SHA-256, el tipo y el municipio. Ni el texto ni quién reportó entran al bloque, porque los bloques no se borran.

## Privacidad

- Ni el ID de Telegram ni el teléfono llegan a la base: el bot manda una huella y la API guarda su HMAC, solo para el límite por persona y para contar vecinos.
- La ubicación se guarda redondeada a 0,01° (~1 km). El punto exacto solo se usa en memoria para hallar el municipio. El bot no la escribe en disco ni en los logs.
- El texto se sanea: sin HTML ni caracteres de control, y los números de seis o más cifras (teléfonos, cédulas, cuentas) y los correos se cambian por «[dato oculto]». Máximo 500 caracteres.
- Los reportes no entran en la huella del estado de la cadena (`Movimientos.huella`): no son movimientos del dinero.

## WhatsApp (no implementado)

El mismo endpoint sirve. Con la API de WhatsApp Cloud (Meta):

1. Un webhook recibe el mensaje. Un mensaje `type: "location"` trae `location.latitude` y `location.longitude`; uno `type: "text"`, el texto. El estado de la conversación (ya mandó la ubicación, falta el texto) se guarda en memoria, como hace el bot de Telegram.
2. Para pedir la ubicación se manda un mensaje interactivo `location_request_message`.
3. Se llama a `POST /veeduria/reportes` con `canal: "whatsapp"`, `reportante` = SHA-256 del número `wa_id` con una sal propia, nunca el número, e `Idempotency-Key` = huella del `id` del mensaje.
4. Se responde con el ticket.

Falta: número verificado en Meta, plantilla aprobada para responder fuera de la ventana de 24 horas y el webhook público con su firma `X-Hub-Signature-256`.

## Variables

| Variable | Dónde | Para qué |
|---|---|---|
| `VEEDURIA_TOKEN` | API y bot | Token de servicio. Vacío = el POST responde 503 y el bot dice que no está activa |
| `VEEDURIA_SECRETO` | API | Llave del HMAC de quien reporta. Vacío = usa `VEEDURIA_TOKEN` |
| `VEEDURIA_LIMITE_HORA` | API | Reportes por persona por hora (5) |
| `VEEDURIA_API` | Bot | A qué API manda los reportes. Vacío = `ASISTENTE_API_REAL` |
| `MODULE_VEEDURIA` | API | `false` apaga el módulo entero |
