# Ordenador del gasto

<p class="kupo-eyebrow">Ordenador del gasto · <code>ordenador</code></p>

El ordenador es quien gasta: compromete el dinero de su actor, inscribe a las empresas, pide los contratos y registra las facturas. Por eso no puede confirmar que la ayuda llegó ni pagar.

## Qué hace

| Acción | Pantalla | Reglas que lo frenan |
| --- | --- | --- |
| Registrar un compromiso con su documento de respaldo. No suma hasta que el coordinador lo verifica | Presupuesto | – |
| Retirar un compromiso, completo o por partes, con motivo | Presupuesto | C10: solo se retira el saldo libre |
| Inscribir un proveedor | Proveedores | Queda en revisión si salta una alerta |
| Pedir un contrato, con cotizaciones opcionales | Presupuesto | U1 a U3, P1 a P3, C2 y C1, en ese orden |
| Anular un contrato aceptado y sin facturas | Presupuesto | – |
| Registrar una factura de un contrato aceptado | Contrato | F1, F6 a F9, F3 y F2, en ese orden |
| Registrar entregas de ayuda a hogares, junto con el coordinador | Entregas | – |

## Pedir un contrato

El formulario **Nuevo contrato** pide actor, rubro, proveedor, municipio, ítem, unidad, cantidad y precio unitario, y el acto que lo justifica (por ejemplo, «Resolución 123 de 2026»). Desde la fase 2 de la urgencia pide además una justificación.

Hay tres resultados:

| Resultado | Qué significa |
| --- | --- |
| Aceptado | Pasó todo. Usa cupo |
| En revisión | Una alerta, como `sobreprecio` o `sin_referencia`, lo detiene sin usar cupo hasta que el supervisor decida |
| Bloqueado | Una regla lo frenó. El intento queda guardado y sellado con su motivo y lo que faltó |

[![Presupuesto por rubro y formulario para pedir un contrato](../assets/capturas/demo-cupo.png)](../assets/capturas/demo-cupo.png)

Con **Probar sin guardar** el formulario muestra qué pasaría sin crear nada. La lista completa de reglas, con su código, está en [Reglas y alertas](../reglas.md#reglas-que-bloquean).

## Registrar la factura

Hay dos formas de llenar el formulario: a mano, o cargando el XML de la factura electrónica. El CUFE tiene 96 caracteres hexadecimales. La API consulta la DIAN (simulada si no hay clave de Croma). Cada factura bloqueada también queda guardada como evidencia.

Después de registrada, la factura espera tres cosas antes de poder pagarse: el recibido del [supervisor](supervisor.md), la llamada a las familias y que no tenga alertas abiertas.

## Lo que no puede

- Confirmar el recibido de un contrato que él pidió. La regla F4 lo rechaza, aunque el rol lo tuviera.
- Mover puntos, crear rubros o verificar compromisos: es del [coordinador](coordinador.md).
- Resolver alertas ni lanzar llamadas: es del [supervisor](supervisor.md).
- Pagar: es del [tesorero](tesorero.md).

## Recorrido en la demo

El tour de la demo lo pone a pedir un contrato que **C1 bloquea** porque Agua casi no tiene cupo, a ver los **proveedores en revisión** y a **registrar una factura** cargando un XML de tanques. Ver [Comprar](../funciones/comprar.md) y [Pagar](../funciones/pagar.md).
