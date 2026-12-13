# La voz de la comunidad mueve el cupo

El cupo de un proveedor no es fijo: lo que contestan las familias en las [llamadas](llamada.md) y, con menos
peso, lo que reportan los vecinos en la [veeduría](veeduria.md) mueve su **reputación** (0 a 100), y la reputación
recorta lo máximo que puede recibir en su **próximo** contrato. Lo ya contratado se respeta.

## Cómo se mueve la reputación

Empieza en 100. Cada evento se guarda en `reputacion_evento` (V21), así la curva se reconstruye entera, y cada
cambio de puntaje se sella en la cadena con el puntaje anterior, el nuevo y el cupo máximo antes y después.

| Evento | Puntos |
|---|---|
| Llamada: `no_recibio` (o respuesta «no») | −15 |
| Llamada: `entrega_incompleta` | −5 a −15 según lo que faltó (la mitad: −10; sin cantidad: −10) |
| Llamada: `atributo_distinto` (otra marca, color, presentación) | −8 |
| Llamada: `confirmado` (o respuesta «sí») | +1, sin pasar de 100 |
| Reporte ciudadano (no llegó, incompleto, mala calidad, cobro indebido) en un municipio donde el proveedor tiene contratos aceptados o en revisión | −2 (sin verificar: pesa poco) |
| El supervisor rehabilita a un proveedor en estado crítico | vuelve a 50 |

`no_sabe`, `no_contesta` y los reportes «otro» no mueven nada. Una llamada cuenta una sola vez.

## Cómo recorta el cupo (regla P3)

| Reputación | Máximo del próximo contrato |
|---|---|
| 80 a 100 | sin recorte |
| 50 a 79 | baja en línea del 98 % al 50 % de la base |
| menos de 50 | 0: no contrata. Se abre la alerta `reputacion_critica` sobre el proveedor y solo el supervisor lo rehabilita (`POST /proveedores/{nit}/reputacion/rehabilitar`) |

**Base**: si el proveedor tiene monto máximo propio (inscripción tardía), lo que le queda de él; si no, el
contrato más grande que ya le aceptaron (la escala que demostró). Si el contrato pedido pasa el máximo, la
asignación queda **bloqueada con P3**, se sella como cualquier bloqueo y la API responde 409:

> La comunidad reportó 1 entrega que no llegó, 1 entrega incompleta y 1 entrega distinta a la facturada de este
> proveedor (reputación 67/100): su cupo máximo para el próximo contrato bajó de $ 22.000.000 a $ 17.232.600.

Los umbrales son **propuestos** para la demo; se calibran con datos de entregas reales.

## API y pantallas

- `GET /proveedores/{nit}/reputacion`: puntaje, factor, base, máximo, mensaje, conteos, curva y eventos.
- `POST /demo/reputacion`: la demo reproducible, en un simulacro que se revierte. Tres contratos de 20 tanques
  ($ 22 M cada uno), tres familias contestan mal (no llegó, la mitad, otra marca): la reputación baja de 100 a 67,
  el máximo a $ 17.232.600, el siguiente contrato de $ 22 M se bloquea con P3 y uno de 15 tanques sí pasa.
- `/proveedores`: «Reputación y cupo» en cada fila (curva SVG con las zonas 80 y 50) y la tarjeta «La voz de la
  comunidad mueve el cupo» con el botón de la demo.
- `/cupo`: al elegir el proveedor, el formulario muestra el máximo recortado y avisa si el contrato lo pasa.

## Límites

- `reputacion_evento` no entra en la huella de `Movimientos` (igual que la veeduría): lo que prueba la curva es el
  texto sellado de cada cambio. Las confirmaciones con 100 puntos quedan en la curva pero no en la cadena (no
  cambian nada).
- Los reportes ciudadanos no abren la alerta `reputacion_critica` (no hay un rol que la firme); igual dejan el cupo
  en 0 si la bajan de 50.
