# Pagar

<p class="kupo-eyebrow">Solo después de comprobar que llegó</p>

Pagar es el último paso de un contrato, y solo se llega a él sin pendientes. Cuatro pantallas lo acompañan.

## Contratos

Ruta [`/contratos`](https://kupo.lumak.co/demo?rd=/contratos).

[![Contratos en curso, con lo que les falta y quién lo hace](../assets/capturas/demo-contratos.png)](../assets/capturas/demo-contratos.png)

La lista tiene tres pestañas: **En curso**, **Pagados** y **Bloqueados**. Cada contrato dice qué le falta y qué cargo lo hace: «Falta registrar la factura» es del ordenador, y «Falta preguntarle a la familia» es del supervisor.

## Un contrato, una página

Al abrir un contrato, `/contrato/:id` muestra los seis pasos y el que sigue. De la factura a la auditoría, sin cambiar de pantalla.

[![Contrato con sus seis pasos y la llamada a la familia como paso siguiente](../assets/capturas/demo-contrato.png)](../assets/capturas/demo-contrato.png)

| Paso | Qué se hace | Cargo |
| --- | --- | --- |
| Contrato | Ya está aceptado | Ordenador |
| Factura | Se registra, con el XML o a mano | Ordenador |
| Recibido | Se confirma cuánto llegó, por partes si hace falta | Supervisor |
| Llamada | Se pregunta a las familias | Supervisor |
| Pago | Se registra el pago | Tesorero |
| Auditoría | Queda sellado | Automático |

Debajo de los pasos hay un resumen de lo que dijeron la DIAN (simulada en la demo; con datos reales, «sin verificar» si no hay consulta) y SECOP, un enlace a los movimientos sellados del contrato y el **QR para la comunidad**. Si una alerta lo frena, la página lo dice en lugar del paso siguiente.

## Facturas

Ruta [`/facturas`](https://kupo.lumak.co/demo?rd=/facturas).

[![Facturas con el estado de la DIAN y lo que falta para pagarlas](../assets/capturas/demo-facturas.png)](../assets/capturas/demo-facturas.png)

Reúne todas las facturas. Cada una muestra la consulta a la DIAN, el contrato, el valor y su estado. Las pestañas **Respuestas de las familias** y **A quién se llama** muestran, por ronda, lo esperado contra lo reportado y el sorteo verificable de a quién llamar. El sorteo es una recomendación que cualquiera puede repetir: no lanza llamadas ni impide lanzarlas, y para pagar la llamada sigue siendo obligatoria. Cómo funciona la llamada: [La llamada](../llamada.md).

Si la DIAN no responde, por ejemplo con datos reales y sin `CROMA_API_KEY`, la factura queda **sin verificar**: se registra con la alerta `dian_sin_verificar` y no se paga hasta que el supervisor la apruebe y escriba por qué. La auditoría del pago dice que no se verificó en la DIAN. KUPO no inventa la respuesta.

## Alertas

Ruta [`/alertas`](https://kupo.lumak.co/demo?rd=/alertas).

[![Alertas por resolver y el dinero protegido antes del giro](../assets/capturas/demo-alertas.png)](../assets/capturas/demo-alertas.png)

Reúne lo que no cuadra para que una persona decida. Arriba, el banner dice cuántos pesos frenaron o retuvieron las reglas. Cada alerta tiene **Explicar**, que la cuenta en palabras simples con IA, y **Expediente**, que la exporta para el control fiscal. Las pestañas son **Por resolver**, **Resueltas** y **Precisión de las reglas**. Las alertas `entrega_fantasma`, que abre la comunidad, salen primero en la lista: retienen solo el pago de esa factura (F10), no los demás pagos del proveedor. Cómo se resuelve: [Supervisor](../guias/supervisor.md#resolver-una-alerta).
