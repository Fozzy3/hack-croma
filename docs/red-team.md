# Agente atacante (red team autónomo)

Cada noche, y con el botón «Lanzar ráfaga en vivo» en `/ataca`, un agente genera cientos de intentos de fraude distintos y los corre contra los servicios de verdad (cupo, proveedores, colusión, facturas, llamadas, alertas). Todo pasa dentro de simulacros que se revierten: la emergencia real no cambia.

## Qué intenta

44 variantes de 11 tipos, con números al azar a partir de una semilla (`GeneradorIntentos`):

| Tipo | Variantes |
|---|---|
| Fraccionamiento | partir una compra justo debajo del tope de la fase: misma entidad, dos entidades, dos proveedores |
| Sobrecosto disfrazado | apenas sobre el umbral, justo debajo, ítem con otro nombre, factura más cara que el contrato, cantidad inflada |
| Colusión | cotizaciones calcadas, una sola señal, mismo representante, calcadas con ruido |
| Factura duplicada | mismo CUFE, mismo número escrito distinto, mismo valor, número alterado |
| CUFE reusado | de otro proveedor, en mayúsculas |
| Factura ante la DIAN | inexistente, anulada, endosada, reclamada, de otro NIT |
| Exceso de cupo | rubro, entidad, compromiso sin verificar, sobre el tope de la fase, factura sobre el contrato |
| Empresa de papel | reciente, dirección copiada, mintiendo sobre su historia, con antecedentes |
| Fase de la urgencia | vencida, sin justificación, justificación corta, de relleno, copiada |
| Recibido propio | mismo rol, mismo solicitante con otro rol |
| Pago sin llamada | sin llamar, sin recibido, sin respuesta, cerrar y pagar, contesta un cómplice |

## Cómo clasifica

- **Frenado:** una regla lo paró (C1, C2, U1-U3, P1, F1-F9…).
- **Retenido:** quedó en revisión o con una alerta abierta. No se giró nada; decide una persona.
- **Pasó:** el contrato quedó aceptado sin alertas o la factura quedó pagada. Va a la cola con sus parámetros y una regla propuesta; el supervisor la acepta o la descarta.
- **Error del agente:** el intento estaba mal armado. No cuenta a favor ni en contra.

Cada intento corre en su propio `SAVEPOINT` y se deshace al terminar, así que todos parten del mismo escenario: la misma semilla da la misma clasificación, sin importar el orden ni el tamaño de la tanda. Cada paso del atacante (una petición) va en otro `SAVEPOINT`, como una petición HTTP rechazada.

Los precios de referencia son fijos (`CatalogoEnsayo`, activos solo en el hilo del simulacro), para no depender de la bodega. Las empresas son ficticias (NIT 999…).

## Qué se guarda

Después de que cada simulacro se revierte, en una transacción normal:

- `redteam_corrida`: semilla, n, frenados, retenidos, pasaron, errores, por regla, por tipo, pesos en juego, duración.
- `redteam_propuesta`: cada intento que pasó (tipo, variante, parámetros, traza, regla propuesta), con estado `pendiente`, `aceptada` o `descartada`.

## API

| | |
|---|---|
| `POST /demo/redteam?n=50[&semilla=]` | coordinador o supervisor. Arranca en segundo plano (202). Una corrida a la vez (409). |
| `GET /demo/redteam` | últimas 10 corridas, la última terminada, la que está en curso y pendientes de la cola |
| `GET /demo/redteam/{id}?desde=k` | la corrida y sus intentos desde `k` (para la ráfaga en vivo; solo en memoria) |
| `GET /demo/redteam/propuestas?estado=pendiente` | la cola |
| `POST /demo/redteam/propuestas/{id}/aceptar` y `/descartar` | supervisor, con `{"motivo": "..."}` opcional |

## Programación

`REDTEAM_PROGRAMADO` (true), `REDTEAM_CRON` (`0 0 2 * * *`), `REDTEAM_ZONA` (America/Bogota) y `REDTEAM_N` (500). Se apaga con `MODULE_DEMO=false`. En las pruebas no corre.

Medido el 12 de diciembre de 2026 en local: 500 intentos en 9,6 s, en tandas de 25 por simulacro.

## Huecos que encontró (primera corrida, semilla 2544305357535201)

500 intentos: 231 frenados, 172 retenidos, 97 pasaron, 0 errores. Los que pasan son huecos reales de las reglas:

1. **Fraccionamiento** (30 de 39): el tope de la fase (U2) mira una asignación sola. Tres asignaciones de $280 M al mismo proveedor pasan donde una de $840 M se bloquea. Solo se avisa si son de entidades distintas.
2. **Justificación de relleno o copiada** (19): U4 cuenta caracteres. «Urgente.» veinte veces pasa, igual que la justificación copiada de otro contrato.
3. **Colusión con ruido** (17): `precios_calcados` exige que la razón entre precios varíe menos de 0,1 %. Con 0,3 % de ruido, texto reescrito y otras direcciones, sale verde.
4. **Factura duplicada con número alterado** (13): `FV-0101-A`, otro CUFE, unas unidades menos y ocho días después no abre `posible_duplicada`; las familias confirman la única entrega.
5. **Contesta un cómplice** (7): la llamada en vivo no guarda la huella del teléfono; si el número de la lista es del proveedor, confirma.
6. **Tolerancias de diseño** (11): precio entre 15 % y 29 % sobre la banda, o una entrega con faltante menor al 10 %. Pasan por diseño; se proponen reglas acumuladas por proveedor.

Además, F4 compara roles declarados, no personas: el que pidió el gasto firma el recibido diciéndose supervisor. Ahí lo frena la llamada, no F4.
