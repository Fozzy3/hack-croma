# Quién hace qué dónde (3W)

Actualizado el 12 de diciembre de 2026.

El 3W/4W de OCHA, armado con lo que ya está en la plataforma: **quién** (el actor, una entidad u organización) hace **qué** (rubro e ítem, o tipo de ayuda) **dónde** (municipio) y **cuándo** (fechas).

- Asignaciones del cupo aceptadas o en revisión. La fecha es el día en Bogotá en que se creó la asignación.
- Entregas que reportan los actores en `/entregas` ([beneficiarios.md](beneficiarios.md)). Solo se cuentan: no salen seudónimos.

`GET /geo/3w?desde=AAAA-MM-DD&hasta=AAAA-MM-DD&rubro=Agua` devuelve, por municipio, los actores, una fila por actor y qué con cantidad, valor y rango de fechas, y las compras duplicadas. `rubro` es el nombre o el id. En las entregas se compara con el tipo de ayuda: «Agua» encuentra `agua`, pero «Alimentación» no encuentra `mercado`.

En `/geo`, la sección «Quién hace qué dónde» tiene la tabla y la capa del mapa, que arranca apagada. Cada cuadrado lleva el número de actores del municipio. En rojo, los municipios con una compra duplicada.

## Compra duplicada entre actores

Se abre la alerta `compra_duplicada_actores` sobre la asignación más nueva cuando se cumplen las tres condiciones:

- Dos actores distintos contratan el mismo rubro para el mismo municipio.
- El ítem normalizado comparte la mitad o más de sus palabras (`Parecido.items`): sin tildes, plurales ni palabras vacías. Si los números difieren, no es el mismo ítem.
- Pasan `tres-w.ventana-dias` días o menos (`TRES_W_VENTANA_DIAS`, por defecto 30).

La asignación queda en revisión y la evidencia nombra a las dos organizaciones. Antes se llamaba `posible_duplicidad_entre_actores` y tenía 30 días fijos. Las alertas viejas conservan su nombre.

Es un riesgo, no un fraude: dos actores pueden haberse repartido la compra a propósito. El supervisor decide.

## Límites

- El municipio se ubica por nombre con DIVIPOLA. Un nombre ambiguo, como «Armenia» sin departamento, queda sin coordenadas y no aparece en el mapa, aunque sí en la tabla.
- Las entregas solo traen el municipio. Si dos departamentos tienen un municipio con el mismo nombre, pueden quedar en grupos distintos que los de las asignaciones.
- El umbral del 50 % y la ventana de 30 días son una propuesta, sin calibrar.
