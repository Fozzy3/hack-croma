# Gasto de la emergencia con control previo: requerimientos

Versión inicial, 12 de diciembre de 2026. Lo marcado **(propuesto)** es decisión nuestra y se puede cambiar; lo demás sale del [reto](https://hack.usecroma.com/retos/gasto-de-la-emergencia).

## 1. La idea

Una plataforma donde todos los actores de la emergencia registran su gasto y **ningún peso avanza si no cumple las reglas**. El sistema valida antes de asignar y vuelve a validar antes de pagar.

Funciona como un **motor de análisis con varias puertas de entrada**: las mismas reglas y los mismos datos se consultan desde la página, desde una extensión del navegador sobre SECOP o desde la API.

Lo que nos diferencia: un tablero muestra lo que ya se gastó; esto impide gastar por fuera de lo acordado.

## 2. Flujo

```mermaid
flowchart LR
  A[Actor compromete presupuesto] --> B[Rubros y topes]
  P[Proveedor validado] --> C{¿Cumple las reglas?}
  B --> C
  C -- No --> X[Bloqueada, con motivo]
  C -- Sí --> D[Asignación]
  D --> E[Factura + recibido]
  E --> F{¿Hay alertas?}
  F -- Sí --> R[Pago retenido]
  F -- No --> G[Habilitada para pago]
  G --> H[Cuadre por rubro]
```

**Roles en la demo:** coordinador, ordenador del gasto, supervisor y tesorero. Se eligen con un selector, sin inicio de sesión.

## 3. Reglas del cupo (lo que más pesa)

- **Total** = suma de los compromisos vigentes que quien coordina ya verificó contra su documento de respaldo.
- **Tope del rubro** = porcentaje del rubro × total.
- **Disponible** = tope − asignado.

| # | Regla |
|---|---|
| C1 | Una asignación pasa solo si `asignado del rubro + nueva ≤ tope`. |
| C2 | Un actor no puede asignar más de lo que comprometió. **(propuesto)** |
| C3 | Los porcentajes suman máximo 100 %. Lo que sobra es reserva sin asignar. **(propuesto)** |
| C4 | Si entra o sale presupuesto, todos los topes se recalculan al instante. |
| C5 | Si el total baja y un rubro queda por encima de su tope, se respeta lo ya asignado, se bloquea lo nuevo y se muestra el excedente. **(propuesto)** |
| C6 | Para desbloquearlo, el coordinador pasa puntos de la reserva o de otro rubro, o entra más presupuesto. |
| C7 | No se le pueden quitar puntos a un rubro si eso lo deja por debajo de lo ya asignado. **(propuesto)** |
| C8 | Dos asignaciones simultáneas no pueden usar el mismo saldo. |
| C9 | Todo cambio guarda quién, cuándo, por qué, valor anterior y valor nuevo. |
| C10 | Un actor no puede retirar lo que ya contrató: solo su saldo libre, completo o por partes. **(propuesto)** |

Con C10, un rubro puede pasar su tope, pero sus contratos siempre tienen detrás el dinero de quien los pidió. Por eso se pagan, y el excedente queda en la auditoría.

### Ejemplo, que también sirve como prueba

Agua tiene el 30 %, la reserva es del 10 % y ya hay $280 M asignados en agua.

| Paso | Total | Tope de agua | Asignado | Resultado |
|---|---|---|---|---|
| Inicio | $1.000 M | $300 M | $280 M | Disponible: $20 M |
| Se piden $50 M | $1.000 M | $300 M | $280 M | **Bloqueada:** faltan $30 M |
| Un actor compromete $200 M más | $1.200 M | $360 M | $280 M | Disponible: $80 M |
| Se piden otra vez los $50 M | $1.200 M | $360 M | $330 M | **Aceptada** |
| Un actor retira $300 M | $900 M | $270 M | $330 M | **Rubro bloqueado:** excedente de $60 M |
| Pasan 7 puntos de la reserva a agua | $900 M | $333 M | $330 M | Desbloqueado: disponible $3 M |

### Fases de la urgencia: la urgencia que se vence

La contratación directa por desastre vale hasta 12 meses después de la declaratoria (Ley 1523 de 2012, art. 66; Decreto 1420 de 2026 y C-394, regla L3), pero el día 3 no es el mes 8. Se cuenta desde `emergencia.fecha_declaratoria` (10 de agosto de 2026) y las reglas de una asignación directa se endurecen por fase. Fases y umbrales **(propuestos)**, configurables en `app.fases`:

| Fase | Días | Tope de una sola asignación directa | Justificación |
|---|---|---|---|
| 1 | 1 a 15 | 100 % de la base ($1.500 M) | Opcional |
| 2 | 16 a 90 | 50 % ($750 M) | Obligatoria |
| 3 | 91 a 365 | 20 % ($300 M) | Reforzada: 150 caracteres o más; si no, al supervisor |
| — | Después del 365 | No hay contratación directa | — |

| # | Regla |
|---|---|
| U1 | Fuera de los 365 días (o antes de la declaratoria) la asignación directa se bloquea. |
| U2 | Una asignación directa no pasa del tope de su fase; `faltante` dice por cuánto. |
| U3 | Desde la fase 2 la asignación sin justificación se bloquea. |
| U4 | En la fase 3, sin justificación reforzada, la asignación queda en revisión: necesita la firma del supervisor (alerta `urgencia_sin_justificacion_reforzada`). |

Las reglas U van antes que las del cupo y el proveedor: sin base legal no hay contratación directa. Cada asignación guarda su fase, su día y su justificación. **Hecho** en `/cupo`: banner con el día y la fase, y una vista previa por día que evalúa la misma asignación sin guardar nada (`GET /cupo/fase?fecha=`, `POST /cupo/simular-fase?dia=` o `?fecha=`). `POST /asignaciones` siempre usa la fecha de hoy: no se puede fechar hacia atrás una operación real.

## 4. Requerimientos del mínimo

### R1. Actores y compromisos
- Registrar un actor (público, privado, ONG o cooperante) y su compromiso con un documento de respaldo.
- Un compromiso nuevo queda por verificar y no mueve los topes. Verificarlo o retirarlo los recalcula.

### R2. Rubros y topes
- Crear rubros con su porcentaje y mover puntos entre ellos con un motivo.
- Ver el historial de cambios.

### R3. Proveedores
- Inscribir con NIT, razón social, fecha de creación, actividad económica (CIIU), beneficiarios finales, experiencia y antecedentes.
- Consultar RUES y antecedentes de la Procuraduría por NIT con **Croma**. Si Croma no responde o el proveedor es ficticio, usar datos simulados y decirlo en pantalla.
- Resultado: aprobado, en revisión o rechazado, siempre con motivos.
- Quien se inscribe después de la fecha de corte tiene un monto máximo acumulado menor. Quien coordina fija la fecha y el monto, y el cambio queda en la auditoría.
- **Hecho** en `/proveedores`, comparando lo declarado con SECOP (contratos y multas) y con el RUES (matrícula) cuando hay dato: la pantalla muestra las dos columnas. El warehouse ya tiene la fecha de matrícula de unas 144.000 de 270.000 empresas; para las demás la pide al RUES por Croma, y si no hay dato la pantalla lo dice. Si no coinciden, o si nadie respondió, queda en revisión: sin verificar nunca se aprueba. Las empresas ficticias (NIT 999…) responden desde un registro simulado, y la pantalla lo dice. Con `CROMA_API_KEY`, la matrícula sale del warehouse (`core.dim_proveedor.fecha_matricula`) y, si no la tiene, del RUES por Croma; la Procuraduría también va por Croma y sus antecedentes mandan el proveedor a revisión. Ambas se guardan 24 horas ([detalle](api-operacion.md#croma)). El NIT debe ser de empresa y se comprueba su dígito. De los beneficiarios finales solo se guarda si entregaron la declaración, sin nombres.

### R4. Asignación
- Pide actor, rubro, proveedor, municipio, ítem, cantidad y precio unitario.
- Solo acepta proveedores aprobados, dentro de su monto máximo y de las reglas C1 y C2.
- Compara el precio **antes de asignar**. Si hay sobreprecio, queda en revisión y no descuenta cupo hasta que se apruebe. **(propuesto)**
- Si se bloquea, dice qué regla falló y cuánto falta: P1 (proveedor no aprobado), P2 (supera su máximo), C1, C2, P3 (reputación) o U1 a U3 (fase de la urgencia).
- **Hecho**: P3, el cupo dinámico por reputación. Lo que contestan las familias en las llamadas y los reportes ciudadanos bajan la reputación del proveedor y, con ella, el máximo de su próximo contrato ([detalle](reputacion.md)).
- **Hecho**. La referencia es la mediana de `mart.precios_referencia` para el mismo ítem y unidad, y el formulario sugiere los ítems que la tienen. Si se escribe distinto, usa el ítem más parecido (la mitad de las palabras en común y los mismos números) y la alerta dice con cuál se comparó. Sin precio de referencia, o si la consulta falla, queda en revisión. Falta probarlo con el warehouse conectado.
- **Hecho**. La banda se ajusta por la geografía del municipio: banda ajustada = mediana × factor, con el factor entre 1,00 y 1,60 según la distancia en línea recta al centro logístico más cercano (Bogotá, Medellín, Cali, Barranquilla, Cartagena, Bucaramanga), la distancia a la capital del departamento y si el departamento es de acceso difícil (Chocó, Amazonas, Vaupés, Guainía, Vichada, Guaviare, San Andrés). Cali queda en 1,00 y Bojayá en 1,34. La alerta muestra el desglose: precio base, factor y por qué, banda ajustada y desviación. La misma banda se usa al facturar. Fórmula en `cupo/domain/Geografia`, parámetros en `app.factor-geografico` y `GET /precios/ajustado?item=&unidad=&municipio=&precio=`. Parámetros propuestos, sin calibrar contra fletes reales.

### R5. Factura y recibido
- Cada factura tiene un nivel, con color, ícono y texto: **rojo** si está bloqueada, rechazada o con una alerta abierta; **amarillo** si falta el recibido; **verde** si está lista para pagar o pagada. Lo calcula el back (`nivel`).
- **Hecho** en la página de cada contrato. El XML se lee sin IA; el PDF con texto, con IA, y una persona confirma. No lee fotos ni PDF escaneados: esos datos se llenan a mano.
- Se bloquea si el CUFE ya existe (F1), si supera lo que queda del contrato (F2), si el NIT no es el del proveedor (F3), o si la DIAN no lo tiene (F6) o la anuló (F7). Sin `CROMA_API_KEY` la consulta a la DIAN es **simulada**: un CUFE terminado en `0000` no existe, uno en `ffff` está anulado, uno en `e037` está endosado y uno en `e031` tiene un reclamo. Con la clave va en vivo por Croma, salvo las empresas ficticias. **Innovación:** con los eventos RADIAN de la misma consulta, la factura se bloquea si fue endosada a un tercero (037, factoring: el pago le corresponde a otro; F8) o reclamada (031; F9), al registrarla y otra vez antes de pagar. Si la DIAN no responde, no se aprueba: queda en revisión. El recibido no lo registra el rol que pidió el gasto (F4) y no se paga con pendientes (F5). **Radar ciudadano:** si tres personas distintas dicen que no llegó una entrega que ya tiene recibido (por el QR de la orden de entrega o por la veeduría del municipio), se abre la alerta prioritaria `entrega_fantasma` y se retiene el pago de esa factura (F10) hasta que un supervisor la resuelva ([radar-ciudadano.md](radar-ciudadano.md)).
- Al cargar una factura en PDF, la IA extrae NIT, número, CUFE, fecha, ítem, cantidad, precio unitario y total. Una persona confirma los datos.
- Si la IA falla, los campos se llenan a mano.
- El recibido lleva quién recibe, fecha, cantidad y soporte. Lo confirma alguien distinto de quien pidió el gasto. **(propuesto)**
- Se habilita para pago solo si hay recibido, lo facturado acumulado no supera lo asignado, la cantidad facturada no supera la recibida, no hay alertas abiertas y [ya se llamó a los beneficiarios](llamada.md).
- Un contrato aceptado y sin facturas se puede anular con un motivo: su valor vuelve al cupo.
- Un pago frenado dice el motivo, quién debe resolverlo y hace cuántos días. **(propuesto)**

### R6. Alertas

| Alerta | Se activa cuando **(umbrales propuestos)** | Efecto |
|---|---|---|
| Duplicada exacta | Mismo CUFE | Rechaza; no se puede liberar |
| Posible duplicada | Mismo NIT y número de factura, o mismo proveedor y valor con 7 días o menos de diferencia | Retiene el pago |
| Sobreprecio | Precio más de 30 % por encima de la mediana de la Tienda Virtual para el mismo ítem y unidad, ajustada por el factor geográfico del municipio | Asignación a revisión; si aparece en la factura, retiene el pago |
| Proveedor atípico | Empresa con menos de 6 meses según RUES, sin contratos previos o sin declaración de beneficiarios finales | Proveedor a revisión, antes de asignar |
| Actividad distinta | El CIIU del proveedor no corresponde al rubro | Asignación a revisión |
| Sin referencia | No hay precio de referencia para el ítem y la unidad | Asignación a revisión |
| Factura anterior | Su fecha es anterior al 10 de agosto de 2026 | Retiene el pago |
| Sin respuesta | Ningún beneficiario contestó la llamada | Retiene el pago |
| Cantidad imposible | Más de 24 horas por máquina al día | Retiene el pago |
| Dirección repetida | La dirección ya es de otro proveedor inscrito, o de otras empresas en SECOP | El nuevo, a revisión |
| Declarado distinto a lo verificado | Declara más del doble de los contratos que tiene en SECOP, una fecha de creación más de 30 días anterior a su matrícula, o no declara multas que sí aparecen | Proveedor a revisión |
| Sin verificar | Ninguna fuente respondió por el proveedor | Proveedor a revisión |
| Otro actor ya compró lo mismo | Otro actor contrató un ítem parecido, en el mismo rubro y municipio, en los últimos 30 días | Asignación a revisión |
| Cotizaciones en rojo | La asignación trae cotizaciones y un mismo par de empresas junta dos señales de colusión o más | Asignación a revisión |
| Cotizaciones en amarillo | La asignación trae cotizaciones con alguna señal de colusión, sin par en rojo | Solo alerta; la asignación usa el cupo |
| Ya cobrada en SECOP | El CUFE aparece en el plan de pagos de un contrato de SECOP II | Retiene el pago |

**Hecho** en `/alertas`. Liberar vuelve a revisar el cupo; rechazar cierra el proveedor, el contrato o la factura. Solo lo hace el rol supervisor.

Cantidad imposible y dirección repetida salen de [casos reales](como-se-paga.md). Cada alerta muestra el dato que la causó. El supervisor puede liberarla con una justificación, que queda registrada. Una alerta señala un riesgo; no afirma que haya fraude.

**Colusión entre cotizaciones.** `POST /analisis/colusion` compara de a pares las cotizaciones de una misma compra. Guía para la pantalla: [front-colusion.md](front-colusion.md). Umbrales **(propuestos)**:

| Señal | Se activa cuando |
|---|---|
| Misma dirección | Dos empresas registran la misma, aunque esté escrita distinto |
| Texto copiado | Las propuestas comparten el 70 % o más de sus frases de tres palabras |
| Precios calcados | En tres ítems o más, una cobra siempre el mismo porcentaje de más, o lo mismo |
| Mismo representante legal | Las dos empresas traen el mismo documento de representante, comparado solo por su huella SHA-256 |

- **Verde:** sin señales. **Amarillo:** alguna. **Rojo:** un mismo par de empresas junta dos o más.
- **Hecho** en `/colusion` y dentro de «Nueva asignación» en `/cupo`. Al asignar con cotizaciones: rojo retiene la asignación en revisión, amarillo solo alerta, verde pasa.
- Cada comparación se guarda (NIT, razón social, nivel y señales) y se sella en la cadena con la huella de su evidencia. El documento del representante ni su huella se guardan.
- Puede haber razones válidas: un formato de la entidad, un precio regulado o un edificio de oficinas. Decide una persona.

### Roles
Cada paso lo hace un rol distinto; el back rechaza lo demás con `sin_permiso`.

| Cargo (`X-Rol`) | Puede |
|---|---|
| Coordinador de la emergencia (`coordinador`) | Crear actores y rubros, verificar compromisos, mover puntos y fijar la política de proveedores |
| Ordenador del gasto (`ordenador`) | Comprometer y retirar dinero, inscribir proveedores, contratar, anular y registrar facturas |
| Supervisor del contrato (`supervisor`) | Confirmar recibidos, llamar a beneficiarios y resolver alertas |
| Tesorero (`tesorero`) | Registrar el pago |

De qué norma sale cada uno y en qué nos apartamos: [legal.md](legal.md#los-cargos).

**Límite de la demo:** el rol se elige en la página y viaja en `X-Rol`, así que no autentica. Con datos reales debe ser el cargo que ese correo tiene en `CARGOS_REALES`; la tabla de permisos (`RolesConfig`) no cambia.

### R7. Tablero de cuadre
Ya está la pantalla del cupo (`/cupo`): tope, asignado, disponible, excedente y el efecto del contrato antes de enviarlo. También muestra facturado, pagado y alertas por resolver.

- Por rubro: porcentaje, tope, asignado, facturado, pagado, disponible y estado.
- Se actualiza con cada registro y muestra las alertas abiertas.
- Debe cumplirse `pagado ≤ facturado ≤ asignado`. Un rubro por encima de su tope aparece como excedente.

### R8. Auditoría con blockchain
Reusa el ledger de la plantilla: cada bloque lleva el hash SHA-256 del anterior, así que editar un registro viejo rompe la cadena.

- El sistema sella un bloque al comprometer o retirar presupuesto, mover topes, validar un proveedor, asignar, bloquear, registrar factura o recibido, abrir o liberar una alerta y pagar.
- El bloque se guarda **en la misma transacción** que el movimiento: se guardan los dos o ninguno.
- Nadie escribe en la cadena por la API; solo se consulta y se verifica.
- Cada bloque guarda también una huella de todos los datos del gasto. Al verificar se compara con la actual: así se nota un valor cambiado directo en la base o el borrado de los últimos bloques.
- El rol solo puede ser coordinador, ordenador, supervisor o tesorero; los dos últimos no piden gasto (403). En la demo el rol se declara, no se autentica.
- Los bloques no llevan datos personales, solo identificadores, valores y motivos. Lo sellado no se puede borrar, y la Ley 1581 da derecho a suprimir datos.
- La pantalla muestra si la cadena está íntegra y, si no, en qué bloque se rompió.

**Alcance:** es una cadena de hashes en nuestra base, no una red distribuida como Ethereum. Detecta ediciones de la cadena y de los datos, pero no impide que quien controla la base rehaga la cadena completa. Para cubrir eso, el último hash se publica fuera del sistema (sección 9).

### R9. Geovisor de contratos
Reusa el mapa de la plantilla (Leaflet). **Hecho** en `/geo`: los contratos de SECOP salen de `GET /analisis/sismo` y las coordenadas, de DIVIPOLA (`gdxc-w37w`), guardadas en `apps/web/public/municipios.json`. Falta probarlo con el warehouse conectado.

- Dos capas que se prenden y apagan: **asignaciones de la plataforma** y **contratos de SECOP**.
- Cada punto muestra entidad o actor, proveedor, objeto, valor, rubro y estado; los de SECOP enlazan al contrato original.
- Filtros por rubro, municipio y alertas abiertas. Las asignaciones con alerta se ven distintas, no solo por color.
- La ubicación es **el municipio, no el sitio exacto de la obra**, y el mapa lo dice. Los contratos sin municipio se cuentan aparte.
- El mapa es de consulta: no se crean ni borran puntos a mano.
- El texto que viene de SECOP se muestra como texto, nunca como HTML.

### R10. Motor de análisis
- Todo el análisis vive en el back. La página y la extensión solo lo muestran, así que dan siempre el mismo resultado.
- Dado un contrato o un proveedor, responde: datos del contrato, historial y antigüedad del proveedor, facturas, comparación de valores, alertas y trazabilidad.
- Cada dato indica su fuente y su fecha de corte. Si algo falta, dice "sin datos"; no lo da por bueno.
- La API queda documentada en Swagger para que otra entidad pueda conectarse.

### R11. Extensión para SECOP
Caso de uso: una persona revisa un proceso en SECOP II, abre nuestra extensión y ve el análisis al lado, sin copiar datos ni cambiar de página.

- Es un panel lateral de Chrome (Manifest V3) que se activa solo en `community.secop.gov.co`.
- Toma el código del aviso (`noticeUID=CO1.NTC.…`) de la URL y consulta el motor. No raspa la página ni llena formularios.
- Un aviso puede tener varios contratos: si pasa, muestra la lista para elegir.
- Si la URL no trae el código, se puede buscar por contrato o NIT.
- Muestra proveedor, valores, facturas, ubicación y un enlace para abrir el caso completo en la página.
- La trazabilidad en la cadena solo existe para lo registrado en nuestra plataforma. En los demás contratos, el panel lo dice.
- Sobre contratos reales muestra **hechos y comparaciones**, sin calificarlos de sospechosos.
- Es de solo lectura, y lo único que envía es el código consultado.

### R12. Accesibilidad
Meta: WCAG 2.1 nivel AA, el estándar que adopta la [Resolución 1519 de 2020 de MinTIC](https://cancilleria.gov.co/normograma/compilacion/docs/resolucion_mintic_1519_2020.htm) para entidades públicas. Aplica a la página y a la extensión.

- Todo se puede usar con teclado, con el foco visible.
- Contraste mínimo de 4,5:1 en texto, y la página sirve con zoom al 200 %.
- Ningún estado depende solo del color: siempre lleva texto o ícono.
- Formularios con etiquetas. Los bloqueos y alertas los anuncia el lector de pantalla.
- El mapa tiene una tabla equivalente con los mismos contratos y filtros.
- Lenguaje claro: cada bloqueo explica qué pasó y qué se puede hacer.

### R13. Reglas legales
Del [marco legal](legal.md), entran al mínimo tres:

- Un contrato por urgencia manifiesta no avanza sin el acto que lo justifica (L2).
- Una adición mayor al 50 % pide acto motivado y soportes; en interventoría se bloquea (L4).
- Sin recibido o prueba de que la obligación es exigible no se habilita el pago (L6).

## 5. Arquitectura

| Pieza | Para qué |
|---|---|
| **Postgres** | Dinero y estados: compromisos, rubros, asignaciones, facturas. Aquí se decide el bloqueo. |
| **ClickHouse** | Análisis: contratos de SECOP, precios de referencia e historial de proveedores. |
| **Spring Boot** | Reglas y API. |
| **Angular** | Página web. |
| **Extensión de Chrome** | Panel sobre SECOP. Consulta la misma API que la página. |
| **Blockchain (ledger)** | Auditoría encadenada por hash, en Postgres. |
| **Geovisor** | Mapa de asignaciones y contratos, con Leaflet y PostGIS. |
| **IA** | Extraer datos de facturas. Nunca decide si se paga. |

- **El cupo se decide en Postgres**, en una transacción que bloquea la fila de la emergencia. Así se cumple C8.
- **ClickHouse aporta la evidencia de las alertas.** Si no responde, la operación queda en revisión; no se aprueba a ciegas.
- **El dinero se guarda en pesos enteros** y los porcentajes en puntos básicos (30 % = 3000), sin decimales flotantes.

### Datos en Postgres

| Tabla | Campos principales |
|---|---|
| `emergencia` | nombre, fecha_corte_proveedores |
| `actor` | nombre, tipo |
| `compromiso` | actor, valor, respaldo, estado |
| `rubro` | nombre, porcentaje_pb |
| `proveedor` | nit, razon_social, fecha_creacion, ciiu, estado, motivos, monto_maximo |
| `asignacion` | actor, rubro, proveedor, municipio, item, cantidad, precio_unitario, valor, estado |
| `factura` | asignacion, numero, cufe, fecha, cantidad, precio_unitario, total, estado |
| `recibido` | factura, recibe, fecha, cantidad, soporte |
| `alerta` | tipo, entidad, evidencia, estado, justificacion |

Además, `ledger_entries` (la cadena) y `municipio` (código DIVIPOLA, nombre y punto).

Los contratos de SECOP y los precios de referencia están en el data warehouse de ClickHouse Cloud, en solo lectura: ver [datos.md](datos.md).

### API

| Método y ruta | Uso |
|---|---|
| `POST /actores` · `POST /compromisos` · `POST /compromisos/{id}/retirar` | R1 |
| `GET /rubros` · `POST /rubros` · `POST /rubros/mover-puntos` | R2 |
| `POST /proveedores` · `GET /proveedores` · `GET` y `POST /proveedores/politica` | R3 |
| `POST /asignaciones` | R4. Si una regla la bloquea, responde 409 con `{regla, mensaje, faltante}` |
| `POST /ai/facturas` (PDF) · `GET /facturas` · `POST /facturas` · `POST /facturas/{id}/recibido` · `POST /facturas/{id}/pagar` | R5 |
| `GET /alertas` · `POST /alertas/{id}/liberar` · `POST /alertas/{id}/confirmar` | R6 |
| `GET /cuadre` | R7 |
| `GET /cupo/cuadre?fecha=AAAA-MM-DDTHH:mm` | R7 a cualquier fecha (hora de Bogotá): topes, compromisos por actor, asignado, facturado, pagado y saldos como estaban en ese instante, desde `historia_cuadre` (V26). Sin fecha da lo mismo que `GET /cuadre`. En `/cupo`, «Ver el cuadre como estaba el…» |
| `GET /ledger` · `GET /ledger/verify` | R8 (ya funciona) |
| `GET /geo/features?bbox=&category=` y `GET /geo/3w` | R9 |
| `GET /analisis/avisos/{codigo}` · `GET /analisis/contratos/{id}` · `GET /analisis/proveedores/{nit}` | R10 y R11 |

## 6. Datos reales

Consultados el 12 de diciembre de 2026 en datos.gov.co. Con el filtro por texto hay **1.215 contratos del sismo en SECOP II, por $297.663 M, de 143 entidades**. El 89 % del valor fue por contratación directa.

El geovisor muestra más, 1.552, porque suma SECOP I y los contratos que solo mencionan el Fondo Milagro.

| Dato | Dataset | Para qué |
|---|---|---|
| Contratos SECOP II | `jbjy-vk9h` | Geovisor e historial del proveedor |
| Facturas | `ibyt-yi2f` | Modelo de factura; se une por `id_contrato` |
| Plan de pagos con CUFE | `uymx-8p3j` | Duplicados |
| RUES | `c82u-588k` | Fecha de matrícula y CIIU |
| Tienda Virtual (ítems) | `3hdv-smhz` | Precio unitario de referencia |

**Sintético:** topes, compromisos, recibidos y líneas de factura. Las facturas de prueba no existen en la DIAN, así que su validación se simula; Croma puede validar una factura real por CUFE y NIT.

<details><summary>Filtro de contratos del sismo (SoQL)</summary>

O = `upper(objeto_del_contrato)`, P = `upper(descripcion_del_proceso)`

```
fecha_de_firma >= '2026-08-10T00:00:00'
AND (O like '%TERREMOTO%' OR O like '%SISMO%' OR O like '%SÍSMICO%' OR O like '%SISMICO%' OR <las mismas cuatro en P>)
AND NOT (O like '%SISMOL%' OR O like '%SISMOR%' OR O like '%SISMO RES%' OR O like '%SISMO-RES%' OR O like '%VIRTUOSISMO%' OR O like '%SIMULACRO%' OR O like '%RIESGO SÍSMICO%' OR O like '%MONITOREO SÍSMICO%')
AND nombre_entidad not like '%GEOLOGICO COLOMBIANO%'
```

</details>

**Cuidados al cargar**
- El filtro no encuentra todo: hay contratos del sismo que no lo mencionan en el texto.
- No cargar cuentas bancarias ni identificaciones de personas; `jbjy-vk9h` las trae.
- Algunos NIT incluyen el dígito de verificación. Hay que normalizarlos antes de cruzar.
- En RUES se toma la fecha de matrícula más antigua: cambiar de ciudad crea una nueva.
- Ser nuevo en SECOP no es ser una empresa nueva. Son señales distintas.
- Números de factura como "01" se repiten en contratos distintos; por eso solo el CUFE rechaza.
- Los precios de la Tienda Virtual varían: el mismo cemento de 50 kg aparece entre $30.782 y $45.378. Hay que comparar con IVA y flete en las mismas condiciones.
- 82 de los 1.215 contratos no tienen municipio definido.

**En la demo, las alertas se muestran sobre proveedores ficticios.** Los contratos reales van en el mapa, sin marcarlos como sospechosos.

### Croma

API y MCP sobre registros oficiales. El evento da el plan Hobby: 20.000 créditos al mes. Una consulta en vivo cuesta 10 y una a un dataset, 1.

| Uso | Consulta |
|---|---|
| Extensión: proceso a partir del `noticeUID` | `POST /co/secop/process/v1` |
| Contrato con adiciones y garantías | `POST /co/secop/contract/v1` |
| Empresa por NIT | `POST /co/rues/entity-by-nit/v1` |
| Antecedentes por NIT | `POST /co/procuraduria/disciplinary-records/v1` |
| Validar una factura real | `POST /co/dian/electronic-document/v1` |

- La clave va solo en el `.env` del back. Ni la página ni la extensión la llevan.
- Croma responde sobre **un caso a la vez**; ClickHouse guarda los contratos para **comparar muchos**.

## 7. Trabajo en conjunto

**Cierre de entregas: domingo 13 de diciembre, 9:50 a. m.** Se entregan video, publicación y repositorio.

| Frente | Entrega | Depende de |
|---|---|---|
| **A. Cupo y auditoría** | R1, R2, R4, R8 y la prueba del ejemplo | Nada; empieza primero |
| **B. Datos y motor** | ClickHouse, carga de SECOP, R3, R6 y R10 | Investigación de contratos |
| **C. Facturas** | R5, extracción con IA y facturas de prueba | Tabla `asignacion` |
| **D. Pantallas, extensión y pitch** | R7, R9, R11, R12, flujo completo, video y publicación | La API; arranca con datos de ejemplo |

**Orden:** A funcionando → flujo completo sin IA → alertas y motor → extensión → geovisor → extracción con IA → video. Si falta tiempo, se recorta de atrás hacia adelante, sin tocar el cupo ni el video.

**Terminado** significa que se puede mostrar en pantalla con datos, que su regla tiene una prueba y que no rompe el flujo de la demo.

## 8. Demo (1 a 1,5 minutos)

1. Se valida un proveedor.
2. Una asignación pasa y la siguiente se bloquea por el tope.
3. Un actor compromete más dinero, los topes suben y la asignación pasa.
4. Se carga una factura con su recibido y queda habilitada para pago.
5. Se carga la misma factura otra vez y se detiene antes del pago.
6. En una página de SECOP, la extensión muestra el análisis del contrato sin salir de ahí.
7. El tablero muestra el cuadre, el mapa ubica los contratos y la auditoría confirma que nadie alteró los registros.

## 9. Por fuera del mínimo

Se construye en este orden, solo cuando la demo funcione completa:

1. Aviso en el mapa cuando dos actores compran lo mismo para el mismo municipio.
2. Publicar el último hash de la cadena en un lugar externo, para detectar si alguien la rehace o la recorta.
3. Inicio de sesión: los permisos por rol ya están, pero el rol se elige en pantalla.
4. Extracción con IA de los documentos de inscripción del proveedor.
5. Consulta en lenguaje natural sobre los datos del gasto.

No se hará: integración directa con DIAN o RUES (se consultan por medio de Croma), giros reales ni reemplazo de SECOP.

## 10. Por confirmar

- [ ] **Con el PNUD:** ¿"compromiso" es el dinero que aporta cada actor? Todo el cupo depende de esto.
- [ ] **Con el PNUD:** ¿está de acuerdo con respetar lo ya asignado cuando baja el total (C5)?
- [ ] **Con la organización:** ClickHouse patrocina este reto. ¿Usarlo es obligatorio o da puntos?
- [x] **Con los datos:** SECOP solo trae el valor total del contrato. Los precios unitarios salen de la Tienda Virtual.
- [ ] **Equipo:** personas (máximo 4) y responsable de cada frente.
- [ ] **Legal:** las dudas marcadas en [legal.md](legal.md).
