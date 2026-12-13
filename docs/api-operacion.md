# API: reintentos, errores, límites y salud

Para quien la consume: la página, la extensión o un monitor.

## Reintentos sin duplicar

Cualquier `POST`, menos los de `/ai`, acepta `Idempotency-Key` (de 8 a 100 letras, números o guiones). Con la misma llave y los mismos datos la operación se hace **una vez**: el reintento recibe la respuesta original y el encabezado `Idempotent-Replayed: true`. Sin la llave, un doble clic en «Asignar» crea dos contratos.

**Falta en el front:** generar la llave una vez por intento, con `crypto.randomUUID()`, y conservarla si se reintenta por una falla de red. Si la persona cambia algún dato, va una llave nueva.

| Respuesta | Qué significa |
|---|---|
| 409 `operacion_en_curso` | La primera petición no ha terminado, o la API se cayó a mitad. Hay que mirar si quedó registrada antes de repetirla con otra llave. |
| 422 `llave_reutilizada` | Esa llave ya se usó con otros datos. |

Los bloqueos por regla también se repiten igual. Una falla 5xx suelta la llave: se puede reintentar con la misma.

## Errores

```json
{
  "error": "El rubro no tiene cupo suficiente",
  "codigo": "tope_excedido",
  "details": { "regla": "C1", "faltante": 30000000 },
  "regla": "C1",
  "faltante": 30000000
}
```

- Se decide por `codigo`. El texto de `error` es para mostrar y puede cambiar.
- `details` solo viene cuando una regla bloquea. `regla` y `faltante` siguen también sueltos para no romper la página actual.
- El catálogo completo está en `/v3/api-docs` (esquema `Error`) y en Swagger. Sale de `CodigoError.java`, así que no se desactualiza.

## Límites

| Límite | Valor | Respuesta |
|---|---|---|
| Tamaño del cuerpo | 1 MB | 413 `peticion_muy_grande` |
| Escrituras por IP | 120 por minuto (`LIMITE_ESCRITURAS`) | 429 `demasiadas_peticiones` |
| `/ai` por IP | 20 por minuto (`LIMITE_IA`) | 429 `demasiadas_peticiones` |

El 429 trae `Retry-After` con los segundos de espera. Quienes comparten una red, como el wifi del evento, comparten también el límite.

## En vivo (`/vivo`)

WebSocket simple (sin STOMP) para que los navegadores sepan qué cambió sin consultar a cada rato. Solo habla el servidor y nunca manda datos del negocio:

```json
{"tipo":"cambio","area":"facturas","id":12,"bloque":345}
{"tipo":"ping"}
```

- **De dónde sale.** De un solo lugar: `LedgerService.append`, por donde pasa toda escritura que se sella. Se avisa **después del commit** (`@TransactionalEventListener(AFTER_COMMIT)`); lo que se revierte, como los simulacros de `/ataca` y del agente atacante, no avisa nada.
- **Áreas.** `cupo` (actores, compromisos, rubros, puntos, asignaciones), `alertas`, `facturas` (también recibidos y radar), `proveedores` (también política, colusión y reputación), `llamadas` (también sorteos), `beneficiarios` (lotes y zonas), `veeduria` (reportes ciudadanos) y `cadena` para lo demás. Todo aviso implica un bloque nuevo en la cadena. `id` es el primer `#n` del sello y no va si en la ráfaga hubo varios registros.
- **Ráfagas.** Por área, el primer cambio espera 300 ms (`app.vivo.espera-ms`) a que lleguen los demás, y entre dos avisos de la misma área pasa al menos 1 s (`app.vivo.intervalo-ms`). Una carga de cientos de bloques llega como pocos avisos.
- **Conexiones.** Un `ping` cada 25 s (`app.vivo.latido-s`) mantiene viva la conexión en los proxies. Máximo 8 conexiones por IP (`app.vivo.por-ip`): la novena recibe 429 en el handshake.
- **Seguridad.** El handshake solo acepta los orígenes de `CORS_ORIGINS`. En producción pasa por el `forward_auth` de Caddy como cualquier petición a `api.<dominio>`, y la cookie de la demo lo manda a `api-demo`: cada modo oye solo sus cambios. `ApiTokenFilter` y `LimitesFilter` no lo frenan (es un GET).
- **Web.** `core/vivo.ts` abre una sola conexión (wss en https), reconecta con espera exponencial y azar, se pausa con la pestaña oculta y al volver refresca una vez. Cada pantalla vuelve a pedir en silencio solo lo que muestra. El punto junto a la etiqueta de modo dice «en vivo» o «reconectando».
- **Una sola copia de la API.** Los avisos viven en memoria; con varias copias habría que repartirlos (por ejemplo, LISTEN/NOTIFY de Postgres).

## Salud

`GET /health` responde el estado general y, en `components`, el de cada servicio con lo que tardó en milisegundos:

| Componente | Si falla |
|---|---|
| `postgres` | `DOWN`, con HTTP 503: no se puede trabajar |
| `analisis` (el warehouse) | `DEGRADADO`, con HTTP 200: lo demás sigue y los contratos quedan en revisión |
| `ia` | `DEGRADADO`, con HTTP 200 |

`UNKNOWN` quiere decir que el servicio no está configurado. El resultado se guarda diez segundos. ClickHouse no aparece porque la API no se conecta a él. `GET /health/readiness` solo mira Postgres: es el que usa el despliegue.

## Croma

Con `CROMA_API_KEY` en el `.env` del back (nunca en la web), la API consulta en vivo por Croma (`https://api.croma.run`, `Authorization: Bearer`, 5 s como máximo). Sin clave, todo sigue simulado como antes.

| Consulta | Uso | Si falla o tarda |
|---|---|---|
| `POST /co/dian/electronic-document/v1` (CUFE + NIT del emisor, sin caché) | Al registrar la factura y otra vez antes de pagarla | Al registrar: alerta `dian_sin_verificar`, el pago queda retenido. Al pagar: F5, salvo que el supervisor haya liberado esa alerta |
| `POST /co/rues/entity-by-nit/v1` | Matrícula, solo si el warehouse no la tiene (`core.dim_proveedor.fecha_matricula` va primero) | Se omite; si ninguna fuente responde, `sin_verificar` |
| `POST /co/rues/entity-by-nit/v1` (la misma consulta y caché) | Red de proveedores (`GET /analisis/red`): representantes, socios, teléfono, CIIU y dirección, convertidos en huella al leer. En vivo solo la raíz y 5 vecinas | Se omite; la red sigue con el warehouse y lo declarado |
| `POST /co/procuraduria/disciplinary-records/v1` (`document_type: NIT`) | Antecedentes: con registros, alerta `antecedentes_procuraduria` y el proveedor a revisión | Se omite |

- RADIAN: un endoso (evento 037, factoring: el pago es de otro) bloquea con **F8**; un reclamo (031), con **F9**. Al registrar y antes de pagar.
- RUES y Procuraduría se guardan 24 horas en `croma_consulta` (NIT + fuente): cada consulta en vivo cuesta 10 créditos. Los errores no se guardan. Solo quedan datos de la empresa, huellas de documentos y teléfonos, y el número de antecedentes; la respuesta cruda no.
- A Croma solo van NIT de empresa (9 dígitos, empieza por 8 o 9). Las ficticias 999… nunca salen: responden la DIAN simulada (CUFE en `e037` endosado, `e031` reclamado) y el registro simulado.
- Todo lo que se lee de las respuestas está en `CromaMapper.java`. La DIAN no trae un campo de estado: «anulada» se deduce de una validación o evento que lo diga (supuesto).

## Pruebas de carga

`make carga` lanza 500 asignaciones, 50 a la vez, contra un rubro donde caben 100. Comprueba que entren exactamente 100, que el tope nunca se pase y que la auditoría siga íntegra. Deja datos, así que no se corre sobre la base de la demo.

## Prueba de propiedades

`FuzzCuadreTest` corre 1.000 operaciones al azar en la suite normal y 10.000 con `mvn test -Dtest=FuzzCuadreTest -Dfuzz.n=10000`. Invariantes y resultados: [blindaje.md](blindaje.md).
