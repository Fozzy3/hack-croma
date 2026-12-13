# Referencia de la API

Todos los endpoints del back. En local, `http://localhost:8080`; el esquema exacto de cada respuesta está en `/swagger-ui.html`.

- Reintentos, errores, límites y salud: [api-operacion.md](api-operacion.md)
- Qué significa cada regla y alerta: [reglas.md](reglas.md)

## Lo común

| Encabezado | Cuándo |
|---|---|
| `X-Rol` | En las escrituras: `coordinador`, `ordenador`, `supervisor` o `tesorero` |
| `Idempotency-Key` | Opcional en un POST: reintentar no duplica. No aplica a `/ai/` ni a `/asistente` |
| `X-Api-Token` | Solo si la API tiene `API_TOKEN`: en `/ai` y en las escrituras |
| `X-Veeduria-Token` | Lo manda el bot de Telegram |

- El cuerpo va en JSON, salvo donde se indica.
- Dinero en pesos enteros, porcentajes en puntos básicos (3.000 = 30 %) y fechas `AAAA-MM-DD`.
- Sin otra indicación, responde 200.
- Los errores son `{"error": "texto para mostrar", "codigo": "código estable"}`. Si bloqueó una regla, traen además `regla` y `faltante`.

### Permisos

Con datos reales, además, el cargo debe ser el del correo de la sesión y quien no tiene cargo solo lee ([cómo funciona](https://github.com/Fozzy3/hack-croma/blob/main/apps/api/README.md#quién-puede-hacer-qué)).

| Cargo | Puede |
|---|---|
| Coordinador | Crear actores y rubros, mover puntos, verificar compromisos, fijar la política de proveedores, cargar zonas, hacer el sorteo |
| Ordenador | Comprometer y retirar dinero, inscribir proveedores, pedir y anular contratos, registrar facturas |
| Supervisor | Confirmar el recibido, lanzar y cerrar llamadas, revelar el sorteo, resolver alertas y propuestas, rehabilitar proveedores, ver fotos de entregas |
| Tesorero | Pagar |

Comparten el coordinador y el supervisor: sellar la cadena, exportar el expediente, rotar un QR y lanzar el agente atacante. Registran entregas el ordenador y el coordinador.

Ciudadanía no es un cargo. Sus rutas (`/ciudadania/**`) no piden `X-Rol`: cada persona se identifica con su sesión o con su clave ([Ciudadanía](ciudadania.md#quién-ve-qué)).

En las tablas, **–** quiere decir que no hay un cargo específico.

## El flujo del dinero

### Presupuesto y contratos

| Endpoint | Cargo | Qué hace |
|---|---|---|
| `GET /metricas/reto` | – | La métrica de éxito del reto: el porcentaje de lo facturado que ya tiene proveedor validado, rubro aprobado, factura y recibido completo. Trae `porcentaje` (nulo sin facturas), `conSoportes`, `facturado`, `pagado` y `pagadoConSoportes`. Se calcula en cada consulta |
| `GET /ocds` | – | Los contratos aceptados y sus pagos en OCDS 1.1, el estándar de contratación abierta: un paquete de entregas con entidad, proveedor (NIT), adjudicación, contrato y cada factura pagada como transacción. Sin datos de beneficiarios ni intentos bloqueados ([viabilidad](viabilidad.md#ocds)) |
| `GET /cuadre` | – | Total, reserva y, por rubro: tope, asignado, facturado y pagado |
| `GET /cupo/cuadre?fecha=` | – | El cuadre como estaba en esa fecha. `exacto: false` si no hay historia completa |
| `GET /actores` | – | Actores, con lo comprometido y lo asignado |
| `POST /actores` | coordinador | `{nombre, tipo}`. Tipo: `publico`, `privado`, `ong` o `cooperante`. 201 |
| `GET /compromisos` | – | Todos, con su estado |
| `POST /compromisos` | ordenador | `{actorId, valor, respaldo}`. 201. No suma hasta verificarse |
| `POST /compromisos/{id}/verificar` | coordinador | Comprueba el documento: desde aquí suma al total |
| `POST /compromisos/{id}/retirar` | ordenador | `{valor, motivo}`. Con `valor` en `null` retira todo |
| `POST /rubros` | coordinador | `{nombre, porcentajePb, ciiu}`. `ciiu`: divisiones de dos dígitos, como `"36,42"`. 201 |
| `POST /rubros/mover-puntos` | coordinador | `{origenId, destinoId, puntosPb, motivo}`. Un id en `null` es la reserva |
| `GET /asignaciones` | – | Los últimos 500 contratos |
| `POST /asignaciones` | ordenador | Pide un contrato. 201 si queda aceptado **o en revisión**: mirar `estado`. 409 si una regla lo bloquea |
| `POST /asignaciones/{id}/anular` | ordenador | `{motivo}`. Solo aceptado y sin facturas |
| `GET /cupo/fase?fecha=` | – | Fase de la urgencia, con su tope y requisitos |
| `POST /cupo/simular-fase?fecha=` o `?dia=` | – | Mismo cuerpo que un contrato: dice qué pasaría ese día, sin guardar nada |
| `GET /precios/factor?municipio=` | – | Ajuste del precio por lo lejos que queda el municipio |
| `GET /precios/ajustado?item=&unidad=&municipio=` | – | Precio de referencia ajustado. Opcionales: `precio` para saber si se pasa y `base` si no hay referencia |

Cuerpo de `POST /asignaciones`:

```json
{
  "actorId": 1, "rubroId": 1, "proveedorId": 1,
  "municipio": "Pereira, Risaralda",
  "item": "Agua potable", "unidad": "bolsa de 6 litros",
  "cantidad": 1000, "precioUnitario": 4500,
  "acto": "Resolución 123 de 2026",
  "justificacion": "Obligatoria desde la fase 2",
  "cotizaciones": []
}
```

`justificacion` y `cotizaciones` son opcionales; con cotizaciones se revisa colusión (forma en [colusión](#colusión-y-red-de-empresas)).

### Proveedores

| Endpoint | Cargo | Qué hace |
|---|---|---|
| `GET /proveedores` | – | Inscritos, con lo declarado, lo verificado y lo asignado |
| `POST /proveedores` | ordenador | `{nit, razonSocial, fechaCreacion, ciiu, direccion, contratosPrevios, beneficiarios, antecedentes}`. 201: mirar `estado` |
| `GET /proveedores/politica` | – | Fecha de corte y máximo para quien se inscribe después |
| `POST /proveedores/politica` | coordinador | `{fechaCorte, maximoTardio}` |
| `GET /proveedores/{nit}/reputacion` | – | Puntaje, curva, eventos y cupo que le queda |
| `POST /proveedores/{nit}/reputacion/rehabilitar` | supervisor | `{motivo}`. Solo con menos de 50 puntos: vuelve a 50 |

`ciiu` son cuatro dígitos; `beneficiarios` y `antecedentes` son `true` o `false`: si entregó la declaración de beneficiarios finales y si tiene sanciones.

### Factura, recibido y pago

| Endpoint | Cargo | Qué hace |
|---|---|---|
| `GET /facturas` | – | Las últimas 500, con `nivel` (verde, amarillo o rojo) y sus `pendientes` |
| `POST /facturas` | ordenador | `{asignacionId, nit, numero, cufe, fecha, cantidad, precioUnitario, maquinas, dias}`. 201 o 409 |
| `POST /facturas/{id}/recibido` | supervisor | `{recibe, fecha, cantidad, soporte}`. Se puede por partes |
| `POST /facturas/{id}/pagar` | tesorero | Sin cuerpo. Registra el pago; el giro lo hace la entidad en su sistema |

El CUFE tiene 96 caracteres hexadecimales. `maquinas` y `dias` van juntos y solo para horas de maquinaria.

### Llamadas a beneficiarios

| Endpoint | Cargo | Qué hace |
|---|---|---|
| `GET /llamadas` | – | Las últimas 500, con lo esperado solo en las ya contestadas |
| `POST /facturas/{id}/llamadas` | supervisor | Opcional: `{atributoTipo, atributo}`. Lanza la ronda. 204. Solo en demo |
| `GET /llamadas/entrante?factura=` | – | La que está sonando; 204 si no hay |
| `POST /llamadas/{id}/respuesta` | – | `{cantidad, atributo}`, o `{respuesta}` con `si`, `no`, `incompleto` o `no_sabe`. 204; con `no` o `incompleto` responde 200 con `{pase}`, de un solo uso, para abrir el caso en `/ciudadania` |
| `POST /facturas/{id}/llamadas/cerrar` | supervisor | Cierra las que nadie contestó y abre `sin_respuesta`. 204 |
| `GET /llamadas/{id}/denuncia` | – | Borrador de denuncia y entidad a la que acudir. No se envía |
| `GET /llamadas/sorteos`, `GET /llamadas/sorteos/{id}` | – | Los últimos 20, o uno |
| `POST /llamadas/sorteos` | coordinador | Publica el hash de la semilla antes de elegir. 201. Es una recomendación verificable: no lanza llamadas ni impide lanzarlas |
| `POST /llamadas/sorteos/{id}/revelar` | supervisor | Revela la semilla: cualquiera puede repetir el sorteo |

### Alertas

| Endpoint | Cargo | Qué hace |
|---|---|---|
| `GET /alertas` | – | Todas, con su evidencia |
| `POST /alertas/{id}/liberar` | supervisor | `{motivo, justificacion}`. 204. [Motivos](reglas.md#cómo-se-resuelve-una-alerta) |
| `POST /alertas/{id}/confirmar` | supervisor | `{motivo, justificacion}`. 204 |
| `GET /alertas/precision` | – | Cuántas acertó cada regla |
| `GET /alertas/protegido` | – | Pesos frenados o retenidos, por regla y municipio |
| `GET /alertas/{id}/expediente.json` y `.md` | supervisor o coordinador | Expediente para la Contraloría, con su hash |

### Auditoría

| Endpoint | Cargo | Qué hace |
|---|---|---|
| `GET /ledger` | – | La cadena completa, sin correos |
| `GET /ledger/verify` | – | `{valid, blocks, brokenAt}`. `brokenAt` es el primer bloque que no cuadra |
| `GET /cadena/sellos` | – | Los últimos 100 sellos externos y su verificación |
| `POST /cadena/sellos` | coordinador o supervisor | Sella ahora. 201, o 503 si la autoridad no responde |
| `GET /cadena/sellos/{id}/tsr` | – | El sello original, para comprobarlo con `openssl` |

## Comunidad

### Entregas y cobertura

| Endpoint | Cargo | Qué hace |
|---|---|---|
| `GET /beneficiarios/config` | – | Tipos de ayuda, ventana en días, máximo por lote y umbrales de cobertura |
| `POST /beneficiarios/entregas` | ordenador o coordinador | `{actorId, entregas: [{tipo, divipola, municipio, zona, fecha, beneficiario}]}`. Hasta 5.000. 201 |
| `GET /beneficiarios/entregas?limit=` | – | 500 por defecto, máximo 2.000 |
| `GET /beneficiarios/lotes` | – | Últimos 500, y si siguen íntegros |
| `GET /beneficiarios/zonas` | – | Hogares afectados por zona |
| `POST /beneficiarios/zonas` | coordinador | `{divipola, municipio, zona, lat, lon, hogares, fuente}`. 201 |
| `GET /beneficiarios/cobertura?tipo=&ventana=` | – | Ayuda de más y de menos. Los conteos de 1 a 4 salen como `<5` |
| `GET /beneficiarios/alertas` | – | Ayuda duplicada, sin decir a quién |
| `POST /beneficiarios/demo` | coordinador | Carga datos sintéticos, una vez. 201. Solo en demo |

`tipo`: `mercado`, `kit`, `agua`, `techo`, `subsidio`, `albergue` u `otro`. `beneficiario` es el HMAC de la cédula. **Un campo de más, como `cedula`, rechaza el lote entero.**

### Veeduría y radar

| Endpoint | Cargo | Qué hace |
|---|---|---|
| `POST /veeduria/reportes` | `X-Veeduria-Token` | `{texto, lat, lon, municipio, canal, reportante}`. 201 con un ticket |
| `GET /veeduria/alertas`, `GET /veeduria/municipios` | – | Reportes agrupados |
| `GET /entregas/qr/{asignacionId}`, `.png`, `.svg` | cualquiera de los cuatro | El QR de una entrega. Se crea la primera vez |
| `POST /entregas/qr/{asignacionId}/rotar` | coordinador o supervisor | Uno nuevo; el anterior deja de servir |
| `GET /entregas/confirmar/{token}` | abierto | Lo que ve quien escanea: ítem, cantidad y municipio |
| `POST /entregas/confirmar/{token}` | abierto | `{respuesta, foto, respondente}`. Respuesta: `llego`, `no_llego` o `incompleto`. 201. Una por persona |
| `GET /entregas/radar` | – | Respuestas por entrega, con `<5` |
| `GET /entregas/fotos/{id}` | supervisor | Foto sin metadatos |

### Ciudadanía

Para quien recibe la ayuda. Sin `X-Rol`. Quién es lo decide el servidor: con datos reales, el correo de la sesión; en la demo, la clave de `X-Ciudadano`. Una persona nunca ve lo de otra: su caso responde 404.

| Endpoint | Quién | Qué hace |
|---|---|---|
| `GET /ciudadania/rutas?urgente=&vencida=&colectivo=` | abierto | Petición, veeduría y tutela con requisitos, plazo, fuentes y la ruta recomendada |
| `GET /ciudadania/resumen` | abierto | Cuántos casos hay por ruta y en total, con `<5` para conteos de 1 a 4 |
| `POST /ciudadania/demo` | abierto, solo en demo | Crea una persona de ejemplo con dos ayudas. 201 con su `clave` |
| `POST /ciudadania/entrar` | abierto | `{pase}`: gasta el pase de una llamada y ata esa entrega a la persona |
| `POST /ciudadania/persona` | abierto | `{pase}`: pide que le hable una persona. 204 |
| `GET /ciudadania/yo` | la persona | Sus ayudas, novedades y casos |
| `DELETE /ciudadania/yo` | la persona | Borra a la persona, sus casos y sus vínculos. 204 |
| `POST /ciudadania/ayudas` | la persona | `{codigo}`: el código del QR de una entrega. 204 |
| `POST /ciudadania/novedades` | la persona | `{texto, municipio}`. 201 con un ticket |
| `POST /ciudadania/casos` | la persona | Abre un caso con borrador. 201 |
| `GET /ciudadania/casos/{numero}` | la persona | Un caso, con su documento y su historia |
| `PUT /ciudadania/casos/{numero}` | la persona | Corrige o cambia de camino, mientras no esté presentado |
| `POST /ciudadania/casos/{numero}/autorizar` | la persona | `{huella}`: SHA-256 del texto leído. 409 si el texto cambió |
| `POST /ciudadania/casos/{numero}/presentado` | la persona | `{fecha, donde, radicado}` |
| `POST /ciudadania/casos/{numero}/respondido`, `/cerrar` | la persona | Cambian el estado |
| `GET /ciudadania/casos/{numero}/documento.pdf` | la persona | El borrador en PDF |

El detalle de cada ruta, los estados y las fuentes legales están en [Ciudadanía](ciudadania.md).

### Rendición de cuentas

| Endpoint | Qué hace |
|---|---|
| `GET /rendicion/{municipio}` | Guion por nombre o código DIVIPOLA, con cada cifra comprobada |
| `GET /rendicion/audio/{huella}` | El audio de un guion ya pedido. 404 después de reiniciar la API |

## Análisis de datos abiertos

Son lecturas de la bodega. Sin `ANALISIS_DB_URL` responden 503.

| Endpoint | Qué hace |
|---|---|
| `GET /analisis/estado` | Fecha de corte de las tablas |
| `GET /analisis/contratos/{id}` | Un contrato, como `CO1.PCCNTR.123` |
| `GET /analisis/proveedores/{nit}` | Historial de una empresa |
| `GET /analisis/avisos/{codigo}` | Contratos de un aviso, como `CO1.NTC.123` |
| `GET /analisis/buscar?q=` | Por id de contrato o NIT |
| `GET /analisis/sismo?departamento=&limit=&offset=` | Contratos del sismo. 50 por página, máximo 200 |
| `GET /analisis/cufe/{cufe}` | Pagos de SECOP II que usaron ese CUFE |
| `GET /analisis/precios?item=&unidad=` | Precios de la Tienda Virtual. Al menos 3 letras |
| `GET /analisis/contrafactual?corte=` | Qué habrían señalado las reglas en esa fecha |
| `GET /analisis/observacion?departamento=&limit=` | Señales por entidad. 20 por defecto, máximo 100 |

### Colusión y red de empresas

Estas no necesitan la bodega.

| Endpoint | Qué hace |
|---|---|
| `POST /analisis/colusion` | Compara cotizaciones, de empresas distintas. Con `X-Rol` guarda y sella el resultado; sin él, solo responde (con datos reales el cargo es obligatorio) |
| `GET /analisis/colusion` | Últimas 100 comparaciones |
| `GET /analisis/colusion/asignacion/{id}` | La de un contrato |
| `GET /analisis/red?nit=&unspsc=` | Empresas relacionadas |

El cuerpo es una lista de `{nit, razonSocial, direccion, propuesta, precios, representante}`, con `precios` como `{"ítem": valor}`.

## Mapa

| Endpoint | Qué hace |
|---|---|
| `GET /geo/features?bbox=&category=&limit=` | Capas en GeoJSON. `bbox`: `minLon,minLat,maxLon,maxLat`. Máximo 2.000 |
| `GET /geo/features/near?lon=&lat=&meters=&limit=` | Lo más cercano a un punto. 1.000 metros por defecto |
| `POST /geo/features` | `{name, category, geometry, properties}`. 201 |
| `DELETE /geo/features/{id}` | 204, o 404 si no existe |
| `GET /geo/stats` | Cuántas hay por categoría |
| `GET /geo/3w?desde=&hasta=&rubro=` | Quién hace qué dónde |

## Inteligencia artificial

Sin `DEEPINFRA_API_KEY`, lo que usa el modelo responde 503. Los límites por IP son más bajos aquí.

| Endpoint | Qué hace |
|---|---|
| `GET /ai/status` | Modelo, llave y documentos indexados |
| `POST /ai/facturas` | Cuerpo `application/pdf`. Lee los datos de una factura; una persona los confirma |
| `POST /ai/alertas/{id}/explicacion` | La alerta en lenguaje claro |
| `POST /ai/chat` | `{conversationId, message}`. Responde por SSE: `start`, `token`, `done` o `error` |
| `GET /ai/conversations/{id}` | Historial |
| `GET /ai/documents`, `POST /ai/documents`, `DELETE /ai/documents/{title}` | Documentos para consultar. El POST lleva `{title, content}` |
| `POST /ai/ask` | `{question}`. Responde con los documentos y cita cuáles usó |
| `GET /asistente/config` | Si hay IA y voz |
| `POST /asistente` | `{conversacion, texto, canal, rol}` ([contrato](asistente.md)) |
| `POST /asistente/voz/texto` | Audio a texto. Hasta 2 MB |

## Demo

Todo lo que ataca corre en un simulacro que se revierte.

| Endpoint | Cargo | Qué hace |
|---|---|---|
| `GET /demo/ataques`, `POST /demo/ataques/{numero}` | – | Lista de fraudes de ejemplo, y ejecutar uno |
| `POST /demo/reputacion` | – | Cómo baja el cupo de un proveedor que no entrega |
| `POST /demo/redteam?n=50&semilla=` | coordinador o supervisor | Lanza el agente atacante. Hasta 2.000 intentos. 202 |
| `GET /demo/redteam`, `GET /demo/redteam/{id}?desde=` | – | Tablero, y una corrida en vivo |
| `GET /demo/redteam/propuestas?estado=` | – | Huecos que encontró |
| `POST /demo/redteam/propuestas/{id}/aceptar` y `/descartar` | supervisor | Opcional: `{motivo}` |

## Sistema

| Endpoint | Qué hace |
|---|---|
| `GET /yo` | Correo, cargo y si es la demo |
| `GET /modo` | `demo` o `real`, con la fuente, el corte de los datos y `soloLectura` si ese correo no tiene cargo |
| `GET /vivo` | WebSocket: avisa qué área cambió, sin datos ([en vivo](api-operacion.md#en-vivo-vivo)) |
| `GET /health`, `GET /health/readiness` | Estado de cada servicio |
| `GET /v3/api-docs`, `GET /swagger-ui.html` | OpenAPI |
