# API de KUPO

Guía del back: cómo está armado, cómo correrlo y cómo cambiarlo sin romper el cuadre.

| Quiero… | Está en |
|---|---|
| Ver todos los endpoints | [docs/api.md](../../docs/api.md) |
| Saber qué bloquea y qué solo avisa | [docs/reglas.md](../../docs/reglas.md) |
| Entender las tablas | [docs/modelo-datos.md](../../docs/modelo-datos.md) |
| Reintentos, errores, límites y salud | [docs/api-operacion.md](../../docs/api-operacion.md) |
| Desplegar | [despliegue/README.md](../../despliegue/README.md) |

## Con qué está hecho

Java 25, Spring Boot 4.1 y PostgreSQL 18 con PostGIS y pgvector. Las migraciones son de Flyway. El acceso a datos es SQL con `JdbcTemplate`; JPA solo se usa en la cadena de auditoría.

## Correrlo

Desde la raíz del repo, con Docker:

```bash
make dev    # base + API en http://localhost:8080
make demo   # datos ficticios, con la API arriba y la base vacía
make test   # pruebas, en la base hack_test
```

Arranca sin ninguna llave: lo externo tiene respaldo (ver [Servicios externos](#servicios-externos)). Swagger queda en `/swagger-ui.html` y el contrato OpenAPI en `/v3/api-docs`.

Primera prueba, con la base vacía:

```bash
curl -s -X POST localhost:8080/actores -H 'Content-Type: application/json' \
  -H 'X-Rol: coordinador' -d '{"nombre":"Alcaldía Ejemplo","tipo":"publico"}'
curl -s localhost:8080/ledger/verify   # la cadena ya tiene un bloque
```

## Cómo está organizado

Cada módulo es un paquete de `com.hackcroma` con las mismas tres carpetas:

| Carpeta | Qué va |
|---|---|
| `domain` | Datos y reglas puras. Sin Spring ni SQL: se prueban solas. También los puertos, que son las interfaces hacia afuera. |
| `application` | Los servicios: abren la transacción, aplican las reglas y guardan. |
| `infrastructure` | Controladores (`web`), SQL contra otras bases (`persistence`) y clientes de servicios externos. |

| Módulo | Qué hace | Se apaga con | Más |
|---|---|---|---|
| `cupo` | Compromisos, rubros, asignaciones, fases de la urgencia, cuadre a una fecha | – | [requerimientos](../../docs/requerimientos.md) |
| `proveedores` | Inscripción y verificación contra SECOP, RUES y Procuraduría | – | [operación](../../docs/api-operacion.md#croma) |
| `facturas` | Factura, recibido y pago | – | [cómo se paga](../../docs/como-se-paga.md) |
| `llamadas` | Ronda de llamadas, sorteo verificable y denuncia asistida | – | [la llamada](../../docs/llamada.md) |
| `alertas` | Resolver alertas, precisión por regla, expediente e intentos frenados | – | [blindaje](../../docs/blindaje.md) |
| `colusion` | Cotizaciones parecidas y red de empresas | – | [colusión en el front](../../docs/front-colusion.md) |
| `reputacion` | Puntaje del proveedor según la comunidad | – | [reputación](../../docs/reputacion.md) |
| `rendicion` | Guion y audio por municipio, con cada cifra comprobada | – | [rendición](../../docs/rendicion.md) |
| `blockchain` | Cadena de auditoría y sello de tiempo externo | `MODULE_BLOCKCHAIN` (ver nota) | [blindaje](../../docs/blindaje.md) |
| `analisis` | Consultas a SECOP en la bodega de datos | `MODULE_ANALISIS` | [datos](../../docs/datos.md) |
| `geo` | Geovisor y quién hace qué dónde | `MODULE_GEO` | [3W](../../docs/tres-w.md) |
| `beneficiarios` | Entregas con seudónimo y ayuda duplicada | `MODULE_BENEFICIARIOS` | [beneficiarios](../../docs/beneficiarios.md) |
| `veeduria` | Reportes ciudadanos por bot | `MODULE_VEEDURIA` | [veeduría](../../docs/veeduria.md) |
| `radar` | QR por entrega y alerta de entrega fantasma | `MODULE_RADAR` | [radar](../../docs/radar-ciudadano.md) |
| `ai`, `asistente` | Lectura de facturas, explicación de alertas, chat y voz | `MODULE_AI` | [asistente](../../docs/asistente.md) |
| `demo` | Ataques de ensayo y agente atacante | `MODULE_DEMO` | [red team](../../docs/red-team.md) |
| `shared` | El núcleo de escritura, los filtros, los cargos, el modo de datos y Croma | – | este documento |

Un módulo apagado no registra sus endpoints (404), pero sus migraciones corren igual.

> **`MODULE_BLOCKCHAIN=false` no sirve hoy.** `Movimientos` exige `LedgerService` para sellar, así que sin ese módulo la API no arranca.

Los módulos se usan entre sí por sus servicios de `application`, no por HTTP. Lo que puede estar apagado se pide con `ObjectProvider`, y quien lo usa decide qué hacer si falta.

## Qué le pasa a una petición

```mermaid
flowchart TB
  C[Cliente] --> CO[CORS] --> L[Límites: tamaño y peticiones por minuto] --> T[X-Api-Token, si está configurado]
  T --> I[Idempotency-Key] --> R[Cargo y permisos] --> S[Controlador y servicio] --> B[(Postgres)]
  S -. excepción .-> E[ApiErrorHandler: error y codigo]
```

Los filtros están en `shared/web` y los permisos en `RolesConfig`. Todo error sale como `{"error": "...", "codigo": "..."}`. El cliente decide por `codigo`; el texto puede cambiar.

| Excepción | Respuesta |
|---|---|
| `IllegalArgumentException` | 400 `datos_invalidos` |
| `ReglaIncumplida` | 409 con el código de la regla |
| `ResponseStatusException` | El estado que traiga |
| `IllegalStateException` | 503 `servicio_no_disponible` |

## Cómo se escribe: el patrón de `Movimientos`

Todo lo que mueve dinero o cambia su control sigue este orden:

1. Consultar lo externo (precios, DIAN, SECOP) **antes** del candado. Si tarda, no frena a los demás.
2. `movimientos.bloquear()`: bloquea la única fila de `emergencia`. Desde aquí los movimientos van de a uno, y por eso dos contratos simultáneos no usan el mismo saldo.
3. Leer el estado, aplicar la regla y guardar.
4. `movimientos.sellar(rol, detalle)`, siempre después del último cambio: agrega un bloque con el detalle, el rol, la huella de quien lo hizo y la huella del estado de los datos.
5. `movimientos.alertar(...)` si algo merece revisión. También sella.

Todo va en una transacción: si algo falla, el bloque tampoco queda.

**Un bloqueo se guarda.** Una asignación o una factura que incumple una regla queda en la base con estado `bloqueada` y sellada. El servicio la devuelve y el controlador lanza el 409 después del commit. Si el servicio lanzara la excepción, se perdería la evidencia. Las demás reglas (C3, C7, C10, F4, F5, F8 a F10 al pagar) sí revierten.

**La cadena** guarda en cada bloque `SHA-256(hash anterior | contenido | fecha)`. `GET /ledger/verify` la recalcula completa y compara la huella de los datos con la del último bloque: detecta tanto un bloque editado como una tabla editada por fuera de la API. Qué tablas entran está en [modelo de datos](../../docs/modelo-datos.md#qué-protege-la-cadena).

### Convenciones

- Dinero en pesos enteros (`long`), con tope de 100 billones por operación. Un decimal en el JSON se rechaza.
- Porcentajes en puntos básicos: 3.000 es el 30 %.
- «Hoy» es la fecha de Bogotá: `Movimientos.hoy()`.
- Textos de hasta 500 caracteres, sin caracteres de control: `Movimientos.texto(...)`.
- Cédulas, teléfonos, correos y chats nunca se guardan en claro: solo su HMAC.

## Quién puede hacer qué

Hay cuatro cargos: coordinador, ordenador, supervisor y tesorero. Viajan en `X-Rol` y los permisos por ruta están en `RolesConfig` ([tabla completa](../../docs/api.md#permisos)). De dónde sale el cargo depende del modo:

| | `MODO_DATOS=demo` | `MODO_DATOS=real` |
|---|---|---|
| Cargo | Se elige en la página. **No autentica.** | `X-Rol` debe ser el cargo de ese correo en `CARGOS_REALES` |
| Quien no está en la lista | – | Solo lee |
| Operaciones que inventan datos | Sí | 409 `solo_en_demo` |

`CARGOS_REALES` va como `correo:cargo`, separado por comas, con un solo cargo por correo. Si una entrada está mal escrita, la API no arranca. `*` deja actuar con cualquier cargo: es solo para la carga inicial.

El correo llega en `Remote-User`, que pone Caddy después del inicio de sesión. **La API confía en ese encabezado: no se debe exponer sin el proxy delante.** En la cadena queda como `persona:<huella>`, nunca el correo.

## Servicios externos

| Servicio | Para qué | Si falta la llave o no responde |
|---|---|---|
| Croma | DIAN, RUES y Procuraduría | Sin llave, la DIAN es simulada en la demo; con datos reales queda sin verificar. Con llave y sin respuesta, la factura queda con la alerta `dian_sin_verificar` y no se paga hasta que el supervisor la libere |
| Bodega (`ANALISIS_DB_*`) | SECOP y precios de referencia | `/analisis` da 503. El contrato pasa a revisión por `sin_referencia` o `precio_sin_verificar` |
| DeepInfra | IA | `/ai` da 503; la rendición usa una plantilla |
| ElevenLabs | Voz | Habla el navegador o el celular |
| TSA (RFC 3161) | Sello de tiempo | No se guarda sello; se reintenta en la siguiente pasada |

**La IA nunca decide un pago:** lee, explica y conversa. Deciden las reglas y una persona.

## Tareas programadas

| Tarea | Cuándo | Se ajusta con |
|---|---|---|
| Sello externo de la cadena | 5 minutos después de arrancar y cada hora, si hubo cambios | `SELLO_PROGRAMADO`, `SELLO_CADA_MINUTOS` |
| Agente atacante | 2:00 a. m. de Bogotá, 500 intentos que se revierten | `REDTEAM_PROGRAMADO`, `REDTEAM_CRON`, `REDTEAM_N` |
| Precalentado de los contratos del sismo | Al arrancar y cada 50 minutos, si hay bodega | – |

Con dos instancias de la API, cada una corre las suyas.

## Configuración

Todas las variables, con su valor por defecto y para qué sirven, están comentadas en [`application.yml`](src/main/resources/application.yml) y en [`env.example`](../../env.example). En local se leen del `.env` de la raíz.

Antes de desplegar, revisar estas:

| Variable | Por qué |
|---|---|
| `MODO_DATOS`, `CARGOS_REALES` | Separan la demo de los datos reales |
| `LLAMADAS_SAL_TELEFONO` | Firma teléfonos y personas. El valor por defecto es público, y si se cambia después, la misma persona da otra huella |
| `VEEDURIA_SECRETO` | Firma los QR. Si cambia, los ya impresos dejan de servir |
| `API_TOKEN` | Pide `X-Api-Token` en `/ai` y en las escrituras. Vacío: no lo pide |
| `CORS_ORIGINS` | Orígenes del navegador |

## Pruebas

```bash
make test                                       # todas; necesita Docker
cd apps/api && mvn test -Dtest=FasesUrgenciaTest   # una sola
mvn test -Dtest=FuzzCuadreTest -Dfuzz.n=10000      # más operaciones al azar
```

- Las de `domain` no necesitan base. Las de módulo heredan de `BaseDePrueba`, que vacía las tablas y carga $1.000 millones con Agua al 30 %.
- Usan `hack_test`; otra base se indica con `TEST_DATABASE_URL`.
- `FuzzCuadreTest` hace operaciones al azar y comprueba que el dinero cuadre después de cada una. Si falla, imprime la semilla: con `-Dfuzz.seed` se repite igual.
- Croma, la TSA y el agente nocturno están apagados en las pruebas.

## Cómo agregar…

**Una regla que bloquea:** la lógica pura en `domain` con su prueba; el código en el servicio y su texto en `mensaje(...)`; la entrada en `CodigoError` (la descripción empieza con el código, por ejemplo `"C11: …"`); y la fila en [docs/reglas.md](../../docs/reglas.md). Sin la entrada en `CodigoError` sale como `regla_incumplida`; agregarla también a `CodigoErrorTest`.

**Una alerta:** `movimientos.alertar(sobre, id, tipo, evidencia, rol)`. Para que el expediente muestre un nombre legible, agregarla a `NOMBRES` en `ExpedienteService`.

**Una escritura:** seguir el patrón de `Movimientos` y, si la hace un cargo específico, agregar la ruta a `PERMISOS` en `RolesConfig`. Una ruta que no está en la tabla la puede usar cualquier cargo.

**Una tabla o columna:** una migración nueva `V<n>__nombre.sql`, con un número mayor al último. Nunca editar una ya aplicada. Si el dato debe quedar protegido por la cadena, sumarlo a `Movimientos.huella()` sin cambiar el texto de las filas viejas: si cambia, todo lo ya sellado aparece como adulterado.

**Un módulo que se pueda apagar:** copiar una anotación como `RadarModule`, ponerla en todos sus beans y agregar la bandera en `application.yml`.
