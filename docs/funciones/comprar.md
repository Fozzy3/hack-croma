# Comprar

<p class="kupo-eyebrow">Con plata que existe y empresas revisadas</p>

Comprar es lo que pasa antes de contratar. Hay plata verificada, un rubro con cupo y un proveedor que pasó la revisión. Tres pantallas lo cubren.

## Presupuesto

Ruta [`/cupo`](https://kupo.lumak.co/demo?rd=/cupo). Es la pantalla central del cupo.

[![Presupuesto: total comprometido, rubros con su tope y formulario de nuevo contrato](../assets/capturas/demo-cupo.png)](../assets/capturas/demo-cupo.png)

- **Cuadre.** Presupuesto comprometido, asignado a contratos, reserva sin repartir y alertas por resolver.
- **Rubros.** Por cada uno, el porcentaje, el tope, lo asignado, lo facturado, lo pagado y lo disponible. El banner de arriba dice el día y la fase de la urgencia, y abierto permite ver cómo quedaría un contrato en otro día.
- **Contratos.** Los intentos recientes, con su resultado. Un contrato bloqueado queda a la vista con su regla.
- **Nuevo contrato.** El ordenador pide un contrato. Con **Probar sin guardar** ve qué pasaría sin crear nada.
- **Quién pone la plata.** Actores y compromisos vigentes. Un compromiso no suma hasta que el coordinador lo verifica.
- **Precios y fechas.** El sobreprecio según la geografía: cuánto se ajusta el precio de referencia por lo lejos que queda el municipio.

Cómo se calcula el cupo y qué regla frena cada cosa: [Reglas y alertas](../reglas.md) y [Requerimientos](../requerimientos.md#3-reglas-del-cupo-lo-que-más-pesa).

## Proveedores

Ruta [`/proveedores`](https://kupo.lumak.co/demo?rd=/proveedores).

[![Proveedores inscritos, con su estado y las alertas que los dejaron en revisión](../assets/capturas/demo-proveedores.png)](../assets/capturas/demo-proveedores.png)

Cada empresa se compara con SECOP y con el RUES al inscribirla. Queda **aprobada**, **en revisión** o **rechazada**. En revisión no recibe contratos (P1) hasta que el supervisor resuelva sus alertas. Los motivos son cosas como una empresa creada hace menos de seis meses, sin contratos previos, con la dirección de otra, o con una fecha de matrícula que no coincide con lo declarado.

La pestaña **La voz de la comunidad** muestra la reputación de cada proveedor y cuánto cupo le deja. Ver [Reputación](../reputacion.md).

## Cotizaciones

Ruta [`/colusion`](https://kupo.lumak.co/demo?rd=/colusion).

[![Comparador de cotizaciones: dos cotizaciones por ítem y el resultado de la comparación](../assets/capturas/demo-colusion.png)](../assets/capturas/demo-colusion.png)

Compara cotizaciones de empresas distintas para la misma compra. Los precios se comparan desde tres ítems en común. Un par de cotizaciones que junta dos señales o más queda en rojo y retiene el contrato. Con una sola señal queda en amarillo y solo avisa. **Cargar ejemplo** llena el formulario con un caso. Las pestañas **Red de proveedores** y **Guardadas** muestran empresas relacionadas y las comparaciones anteriores. Detalle de la respuesta en [Colusión en el front](../front-colusion.md).
