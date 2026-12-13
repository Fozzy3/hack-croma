# Modelo de datos

La base principal es Postgres y su esquema lo crean las migraciones de [`db/migration`](https://github.com/Fozzy3/hack-croma/tree/main/apps/api/src/main/resources/db/migration). La bodega con los datos de SECOP es otra base, de solo lectura: está en [datos.md](datos.md).

[![Modelo de datos de KUPO. El camino principal: un actor hace compromisos de dinero y pide asignaciones, que son los contratos. Cada asignación consume un rubro y se le da a un proveedor. Cada asignación puede tener varias facturas. Una factura tiene una verificación, varios recibidos y varias llamadas. Un proveedor tiene una verificación y varios eventos de reputación; un evento puede venir de una llamada. Una alerta apunta a un proveedor, a una asignación o a una factura: exactamente a uno. La tabla emergencia tiene una sola fila y sirve de candado para todas las escrituras. Aparte están las tablas de control, como sorteo, historia_cuadre e intento_bloqueado; las de la comunidad, con entregas, códigos QR, confirmaciones y reportes; las del registro verificable, ledger_entries y sello_tiempo; y las de apoyo, con el agente atacante, la IA y el mapa. El mapa y la IA usan PostGIS y pgvector.](diagramas/modelo-datos.svg)](diagramas/modelo-datos.svg)

Fuente editable: [`diagramas/modelo-datos.json`](diagramas/modelo-datos.json).

## El recorrido del dinero

```mermaid
erDiagram
  actor ||--o{ compromiso : "pone dinero"
  actor ||--o{ asignacion : pide
  rubro ||--o{ asignacion : "consume tope"
  proveedor ||--o{ asignacion : recibe
  proveedor ||--o| verificacion_proveedor : "se comprueba"
  proveedor ||--o{ reputacion_evento : acumula
  asignacion ||--o{ factura : "se cobra"
  asignacion ||--o{ comparacion_colusion : "cotizaciones"
  asignacion ||--o| entrega_qr : "se imprime"
  factura ||--o| verificacion_factura : "se comprueba"
  factura ||--o{ recibido : "se confirma"
  factura ||--o{ llamada : "se pregunta"
  llamada ||--o| reputacion_evento : mueve
  entrega_qr ||--o{ entrega_confirmacion : "responde la comunidad"
  entrega_foto ||--o{ entrega_confirmacion : adjunta
```

Una `alerta` apunta a un proveedor, una asignación o una factura: exactamente a uno.

## Tablas

### Presupuesto y contratos

| Tabla | Qué guarda | Lo que hay que saber |
|---|---|---|
| `emergencia` | Nombre, fechas de inicio, declaratoria y corte, y máximo para proveedores tardíos | Tiene una sola fila. Es también **el candado** de las escrituras de dinero |
| `actor` | Entidad pública, privada, ONG o cooperante | Nombre único |
| `compromiso` | Dinero que pone un actor y su documento de respaldo | Solo suma si está `vigente` y `verificado` |
| `rubro` | Porcentaje del total, en puntos básicos, y divisiones CIIU | El tope no se guarda: se calcula |
| `asignacion` | El contrato: ítem, cantidad, precio, municipio, fase de la urgencia y regla que lo bloqueó | `valor = cantidad × precio_unitario`, comprobado por la base. Tiene regla si y solo si está bloqueada |
| `historia_cuadre` | Una foto de cada fila de `actor`, `compromiso`, `rubro`, `asignacion` y `factura` cada vez que cambia | La llenan disparadores. No deja editar ni borrar. Permite el cuadre a una fecha |

### Proveedores

| Tabla | Qué guarda | Lo que hay que saber |
|---|---|---|
| `proveedor` | Lo que declaró la empresa y su estado | NIT de empresa, único |
| `verificacion_proveedor` | Lo que dicen las fuentes oficiales | Una por proveedor |
| `croma_consulta` | Respuestas del RUES y la Procuraduría | Caché de 24 horas |
| `reputacion_evento` | Cada cambio del puntaje, de 0 a 100 | El puntaje actual es el del último evento; sin eventos es 100 |
| `comparacion_colusion` | Señales entre cotizaciones | Sin asignación si se hizo desde `/colusion` |

### Facturas, pago y control

| Tabla | Qué guarda | Lo que hay que saber |
|---|---|---|
| `factura` | CUFE, total y estado | El CUFE es único entre las que no se bloquearon |
| `verificacion_factura` | Qué respondió la DIAN, los eventos de RADIAN y si ya se cobró en SECOP | Una por factura |
| `recibido` | Quién recibió, cuánto y con qué soporte | Puede haber varios por factura |
| `llamada` | Lo que respondió cada familia y su comparación con lo facturado | Teléfono solo como HMAC; la familia va con un código. `pase_sha256` es el pase de un solo uso de quien dijo que no recibió; `pidio_persona_en`, si pidió que le hable una persona |
| `sorteo` | La semilla y las entregas elegibles | La semilla no sale por la API hasta revelarla. Solo uno pendiente a la vez |
| `alerta` | Evidencia, estado, motivo y justificación | Sin justificación si y solo si está abierta |
| `intento_bloqueado` | Lo que una regla frenó o retuvo, con su monto | Alimenta «pesos protegidos». No tiene llaves foráneas |

### Comunidad

| Tabla | Qué guarda | Lo que hay que saber |
|---|---|---|
| `zona_ayuda` | Hogares afectados por municipio o vereda | `sintetica` marca los datos de la demo |
| `lote_entregas`, `entrega` | Ayuda que reporta cada actor | El beneficiario es un HMAC calculado en el navegador: la cédula no llega |
| `alerta_ayuda` | Hogares con la misma ayuda de dos actores | Conteos, nunca quiénes |
| `veeduria_alerta`, `veeduria_reporte` | Reportes ciudadanos agrupados por municipio y tipo | Texto sin datos personales y ubicación redondeada |
| `entrega_qr` | Semilla del QR de una entrega y hash de su token | El token no se guarda |
| `ciudadano` | Una persona, por el HMAC de su correo (datos reales) o el SHA-256 de su clave al azar (demo) | Nunca nombre, documento, teléfono ni correo. Exactamente uno de los dos |
| `ciudadano_ayuda` | Las entregas que le tocan, por la llamada que contestó o por el QR | Se borra con la persona |
| `ciudadano_novedad` | Sus reportes de novedad | Se borra con la persona; el reporte queda, sin relación con ella |
| `caso`, `caso_evento` | Un borrador de petición, veeduría o tutela, su estado y su historia | Número `KC-AAAA-NNNN`. Solo se presenta lo autorizado: el texto y su huella quedan guardados. KUPO no lo radica |
| `entrega_confirmacion`, `entrega_foto` | Respuesta de cada persona, con foto opcional | Una por persona y entrega. La foto se guarda sin metadatos |

### Auditoría, IA y apoyo

| Tabla | Qué guarda |
|---|---|
| `ledger_entries` | La cadena: contenido, fecha, hash anterior y hash |
| `sello_tiempo` | Sellos externos RFC 3161, con la respuesta original de la autoridad |
| `idempotencia` | Respuestas guardadas por `Idempotency-Key` |
| `redteam_corrida`, `redteam_propuesta` | Corridas del agente atacante y huecos que encontró |
| `ai_messages`, `ai_chunks` | Conversaciones, y documentos partidos con su vector de 1.024 dimensiones |
| `geo_features` | Capas del geovisor, en WGS84 |
| `llamada_real` | Sin uso: quedó de las llamadas telefónicas, que se quitaron |

## Estados

```mermaid
stateDiagram-v2
  direction LR
  state "Asignación" as A {
    [*] --> aceptada
    [*] --> revision: alerta que retiene
    [*] --> bloqueada: regla
    revision --> aceptada: se liberan sus alertas y pasa las reglas
    revision --> rechazada: se confirma una alerta
    aceptada --> rechazada: se confirma una alerta
    aceptada --> anulada: sin facturas
  }
  state "Factura" as F {
    [*] --> registrada
    [*] --> bloqueada_f: regla
    registrada --> pagada: sin pendientes
    registrada --> rechazada_f: se confirma una alerta
  }
  state "bloqueada" as bloqueada_f
  state "rechazada" as rechazada_f
```

Solo una asignación `aceptada` usa cupo. Una factura `pagada` no vuelve atrás aunque después se confirme una alerta: el dinero ya salió, y la confirmación queda en la cadena.

El proveedor queda `aprobado`, en `revision` o `rechazado`. La alerta queda `abierta`, `liberada` o `confirmada`.

## Cómo se calcula el cuadre

- **Total** = compromisos vigentes y verificados.
- **Tope del rubro** = total × porcentaje, redondeado hacia abajo.
- **Asignado** = asignaciones aceptadas.
- **Saldo del actor** = sus compromisos vigentes y verificados − sus asignaciones aceptadas.

Nada de esto se guarda. Se calcula de las filas en cada consulta, así que no se puede descuadrar.

## Qué protege la cadena

Cada bloque lleva la huella del estado, calculada en `Movimientos.huella()`. Cubre columnas escogidas de once tablas:

`actor`, `compromiso`, `rubro`, `proveedor`, `asignacion`, `factura`, `recibido`, `alerta`, `llamada`, `verificacion_proveedor` y `verificacion_factura`.

Si alguien edita una de esas filas directo en la base, `GET /ledger/verify` responde `valid: false`.

**No entran en la huella:** `emergencia`, `reputacion_evento`, `comparacion_colusion`, `historia_cuadre`, `sorteo`, las tablas de la comunidad y de la ciudadanía y, dentro de las cubiertas, columnas posteriores como la fase y la justificación de la asignación, el motivo de la alerta, los detalles del cotejo de la llamada o los eventos de RADIAN. De varias queda su hash o un resumen en el texto del bloque, pero editarlas por fuera no hace fallar la verificación.

Lo que esto no puede probar lo explica [blindaje.md](blindaje.md): quien controle la base puede rehacer la cadena entera, y por eso está el sello externo.

## Migraciones

- Corren solas al arrancar. Hibernate solo valida.
- Faltan V15, V17, V19 y V23 a V25: se numeraron en ramas paralelas. No hay que rellenarlas, porque Flyway rechaza una versión menor a la última aplicada.
- Una base local que quedó a medias arranca con `SPRING_FLYWAY_OUT_OF_ORDER=true`, o se empieza de cero con `make reset`, que **borra todos los datos locales**.
- Antes de V26 no hay historia: un cuadre anterior a esa migración sale con `exacto: false`.
- V29 (`ciudadania`) crea `ciudadano`, `ciudadano_ayuda`, `ciudadano_novedad`, `caso` y `caso_evento`, y agrega a `llamada` el pase de un solo uso y `pidio_persona_en`. De un caso, la cadena sella solo la autorización: la ruta, la huella del documento y la del estado, sin el texto ni el número.
