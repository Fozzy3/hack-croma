# Tesorero

<p class="kupo-eyebrow">Tesorero · <code>tesorero</code></p>

El tesorero registra el pago. Es el único paso que solo él puede hacer. KUPO anota el pago en la cadena de auditoría; el giro de la plata lo hace la entidad en su propio sistema.

## Qué hace

En la página del contrato, cuando todo está en regla, aparece **Registrar pago** con el valor de la factura. Con un clic queda registrado y sellado.

## Cuándo no deja pagar

El contrato muestra qué falta. Un pago se frena por cualquiera de estas causas:

| Causa | Regla |
| --- | --- |
| Falta el recibido, o está incompleto | F5 |
| Falta preguntar a la familia, o alguien no contestó | F5 |
| Hay una alerta abierta sobre la factura | F5 |
| La DIAN no responde al pagar y el supervisor no liberó esa alerta, o ya no da la factura como válida | F5 |
| La factura se endosó (RADIAN 037) o tiene un reclamo (031) después de registrada | F8 y F9 |
| Alguna entrega del proveedor tiene abierta una alerta `entrega_fantasma` | F10, frena todos los pagos de ese proveedor |

Antes de pagar, KUPO vuelve a consultar el endoso y el reclamo, porque pudieron aparecer después de registrar la factura. Si la familia dijo que no recibió, el pago se frena y decide el [supervisor](supervisor.md).

[![Facturas y lo que contestaron las familias](../assets/capturas/demo-facturas.png)](../assets/capturas/demo-facturas.png)

!!! note "Con datos reales"
    Pagan tres personas con correos distintos: el ordenador registra, el supervisor confirma y llama, y el tesorero paga. KUPO registra la aprobación; no mueve dinero. Si la DIAN no respondió y el supervisor aprobó la factura, la auditoría dice que se pagó sin verificar en la DIAN. Ver [Qué es simulado](../simulado.md).

## Lo que no puede

Todo lo demás: contratar, facturar, confirmar recibidos y resolver alertas son de otros cargos.

## Recorrido en la demo

El último paso del tour: **Pagar**. Si una familia dijo que no recibió, el tour muestra el pago frenado. Ver [Pagar](../funciones/pagar.md).
