# Gasto de la emergencia con control previo: requerimientos

Versión inicial, 12 de diciembre de 2026. Lo marcado **(propuesto)** es decisión nuestra y se puede cambiar; lo demás sale del [reto](https://hack.usecroma.com/retos/gasto-de-la-emergencia).

## 1. La idea

Una plataforma donde todos los actores de la emergencia registran su gasto y **ningún peso avanza si no cumple las reglas**. El sistema valida antes de asignar y vuelve a validar antes de pagar.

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

**Roles en la demo:** coordinador, actor y revisor. Se eligen con un selector, sin inicio de sesión.

## 3. Reglas del cupo (lo que más pesa)

- **Total** = suma de los compromisos vigentes de los actores, con respaldo verificable.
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

## 4. Requerimientos del mínimo

### R1. Actores y compromisos
- Registrar un actor (público, privado, ONG o cooperante) y su compromiso con un documento de respaldo.
- Aumentar o retirar un compromiso recalcula los topes.

### R2. Rubros y topes
- Crear rubros con su porcentaje y mover puntos entre ellos con un motivo.
- Ver el historial de cambios.

### R3. Proveedores
- Inscribir con NIT, razón social, fecha de creación, actividad económica (CIIU), beneficiarios finales, experiencia y antecedentes.
- Consultar RUES y DIAN **simulados**, y decirlo en pantalla.
- Resultado: aprobado, en revisión o rechazado, siempre con motivos.
- Quien se inscribe después de la fecha de corte tiene un monto máximo acumulado menor.

### R4. Asignación
- Pide actor, rubro, proveedor, municipio, ítem, cantidad y precio unitario.
- Solo acepta proveedores aprobados, dentro de su monto máximo y de las reglas C1 y C2.
- Compara el precio **antes de asignar**. Si hay sobreprecio, queda en revisión y no descuenta cupo hasta que se apruebe. **(propuesto)**
- Si se bloquea, dice qué regla falló y cuánto falta.

### R5. Factura y recibido
- Al cargar la factura, la IA extrae NIT, número, CUFE, fecha, ítem, cantidad, precio unitario y total. Una persona confirma los datos.
- Si la IA falla, los campos se llenan a mano.
- El recibido lleva quién recibe, fecha, cantidad y soporte.
- Se habilita para pago solo si hay recibido, lo facturado acumulado no supera lo asignado, la cantidad facturada no supera la recibida y no hay alertas abiertas.

### R6. Alertas

| Alerta | Se activa cuando **(umbrales propuestos)** | Efecto |
|---|---|---|
| Duplicada exacta | Mismo CUFE, o mismo NIT y número de factura | Rechaza; no se puede liberar |
| Posible duplicada | Mismo proveedor y valor, con 7 días o menos de diferencia | Retiene el pago |
| Sobreprecio | Precio más de 30 % por encima de la mediana de referencia | Asignación a revisión; si aparece en la factura, retiene el pago |
| Proveedor atípico | Empresa con menos de 6 meses, CIIU que no corresponde al rubro o sin contratos previos | Proveedor a revisión, antes de asignar |

Cada alerta muestra el dato que la causó. El revisor puede liberarla con una justificación, que queda registrada. Una alerta señala un riesgo; no afirma que haya fraude.

### R7. Tablero de cuadre
- Por rubro: porcentaje, tope, asignado, facturado, pagado, disponible y estado.
- Se actualiza con cada registro y muestra las alertas abiertas.
- Debe cumplirse `pagado ≤ facturado ≤ asignado`. Un rubro por encima de su tope aparece como excedente.

### R8. Auditoría con blockchain
Reusa el ledger de la plantilla: cada bloque lleva el hash SHA-256 del anterior, así que editar un registro viejo rompe la cadena.

- El sistema sella un bloque al comprometer o retirar presupuesto, mover topes, validar un proveedor, asignar, bloquear, registrar factura o recibido, abrir o liberar una alerta y pagar.
- El bloque se guarda **en la misma transacción** que el movimiento: se guardan los dos o ninguno.
- Nadie escribe en la cadena por la API; solo se consulta y se verifica.
- Los bloques no llevan datos personales, solo identificadores, valores y motivos. Lo sellado no se puede borrar, y la Ley 1581 da derecho a suprimir datos.
- La pantalla muestra si la cadena está íntegra y, si no, en qué bloque se rompió.

**Cómo explicarlo al jurado:** es una cadena de hashes en nuestra base, no una red distribuida como Ethereum. Detecta ediciones, pero no impide que quien controla la base rehaga la cadena completa ni detecta que borren los últimos bloques. Para cubrir eso, el último hash se publica fuera del sistema (sección 8).

### R9. Geovisor de contratos
Reusa el mapa de la plantilla (Leaflet + PostGIS).

- Dos capas que se prenden y apagan: **asignaciones de la plataforma** y **contratos de SECOP**.
- Cada punto muestra entidad o actor, proveedor, objeto, valor, rubro y estado; los de SECOP enlazan al contrato original.
- Filtros por rubro, municipio y alertas abiertas. Las asignaciones con alerta se ven distintas, no solo por color.
- La ubicación es **el municipio, no el sitio exacto de la obra**, y el mapa lo dice. Los contratos sin municipio se cuentan aparte.
- El mapa es de consulta: no se crean ni borran puntos a mano.
- El texto que viene de SECOP se muestra como texto, nunca como HTML.

## 5. Arquitectura

| Pieza | Para qué |
|---|---|
| **Postgres** | Dinero y estados: compromisos, rubros, asignaciones, facturas. Aquí se decide el bloqueo. |
| **ClickHouse** | Análisis: contratos de SECOP, precios de referencia e historial de proveedores. |
| **Spring Boot** | Reglas y API. |
| **Angular** | Pantallas. |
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

En ClickHouse: `contratos_secop` y `precios_referencia`. Sus columnas se definen con la investigación de contratos reales, que está en curso.

### API

| Método y ruta | Uso |
|---|---|
| `POST /actores` · `POST /compromisos` · `POST /compromisos/{id}/retirar` | R1 |
| `GET /rubros` · `POST /rubros` · `POST /rubros/mover-puntos` | R2 |
| `POST /proveedores` · `GET /proveedores` | R3 |
| `POST /asignaciones` | R4. Si una regla la bloquea, responde 409 con `{regla, mensaje, faltante}` |
| `POST /facturas/extraer` · `POST /facturas` · `POST /facturas/{id}/recibido` · `POST /facturas/{id}/pagar` | R5 |
| `GET /alertas` · `POST /alertas/{id}/liberar` | R6 |
| `GET /cuadre` | R7 |
| `GET /ledger` · `GET /ledger/verify` | R8 (ya funciona) |
| `GET /geo/contratos?capa=&rubro=&bbox=` | R9 |

## 6. Trabajo en conjunto

| Frente | Entrega | Depende de |
|---|---|---|
| **A. Cupo y auditoría** | R1, R2, R4, R8 y la prueba del ejemplo | Nada; empieza primero |
| **B. Datos y alertas** | ClickHouse, carga de SECOP, R3 y R6 | Investigación de contratos |
| **C. Facturas** | R5, extracción con IA y facturas de prueba | Tabla `asignacion` |
| **D. Pantallas, mapa y pitch** | R7, R9, flujo completo, video y publicación | La API; arranca con datos de ejemplo |

**Orden:** A funcionando → flujo completo sin IA → alertas → geovisor → extracción con IA → video. Si falta tiempo, se recorta de atrás hacia adelante, sin tocar el cupo ni el video.

**Terminado** significa que se puede mostrar en pantalla con datos, que su regla tiene una prueba y que no rompe el flujo de la demo.

## 7. Demo (1 a 1,5 minutos)

1. Se valida un proveedor.
2. Una asignación pasa y la siguiente se bloquea por el tope.
3. Un actor compromete más dinero, los topes suben y la asignación pasa.
4. Se carga una factura con su recibido y queda habilitada para pago.
5. Se carga la misma factura otra vez y se detiene antes del pago.
6. El tablero muestra el cuadre, el mapa ubica los contratos y la auditoría confirma que nadie alteró los registros.

## 8. Por fuera del mínimo

Se construye en este orden, solo cuando la demo funcione completa:

1. Aviso en el mapa cuando dos actores compran lo mismo para el mismo municipio.
2. Publicar el último hash de la cadena en un lugar externo, para detectar si alguien la rehace o la recorta.
3. Inicio de sesión y permisos por rol.
4. Extracción con IA de los documentos de inscripción del proveedor.
5. Consulta en lenguaje natural sobre los datos del gasto.

No se hará: integración real con DIAN o RUES, giros reales ni reemplazo de SECOP.

## 9. Por confirmar

- [ ] **Con el PNUD:** ¿"compromiso" es el dinero que aporta cada actor? Todo el cupo depende de esto.
- [ ] **Con el PNUD:** ¿está de acuerdo con respetar lo ya asignado cuando baja el total (C5)?
- [ ] **Con la organización:** ¿hay un premio o requisito específico de ClickHouse?
- [ ] **Con los datos:** ¿SECOP permite comparar precios unitarios, o solo el valor total del contrato?
- [ ] **Equipo:** personas, responsable de cada frente y hora de entrega.
