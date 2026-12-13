# Poner a prueba

<p class="kupo-eyebrow">Fuera del proceso: simulacros y datos reales</p>

Tres pantallas sirven para comprobar que las reglas funcionan, sin tocar el gasto de la emergencia.

## Ataca el sistema

Ruta [`/ataca`](https://kupo.lumak.co/demo?rd=/ataca).

[![Ataca el sistema: cinco fraudes de ejemplo y el contador de intentos frenados](../assets/capturas/demo-ataca.png)](../assets/capturas/demo-ataca.png)

**Cinco fraudes** corre un fraude contra las reglas reales y lo deshace al terminar: una factura repetida, una empresa de papel, cotizaciones calcadas, un beneficiario fantasma y una entrega que nunca llegó. Con **Correr los 5** se lanzan todos. El contador de arriba suma intentos, frenados, lo que intentaron sacar y lo girado.

La pestaña **Agente atacante** lanza una ráfaga de intentos generados al azar. Tiene 44 variantes de 11 tipos, y lo que pasa sin que una regla lo detenga queda en una cola con una regla propuesta. Ver [Agente atacante](../red-team.md).

## Máquina del tiempo

Ruta [`/contrafactual`](https://kupo.lumak.co/demo?rd=/contrafactual).

[![Máquina del tiempo del sismo: contratos retenidos, monto retenido y causas](../assets/capturas/demo-contrafactual.png)](../assets/capturas/demo-contrafactual.png)

Aplica las reglas de KUPO a los contratos reales de SECOP II del sismo, con lo que se sabía hasta una fecha. El 13 de diciembre de 2026 dio 121 contratos retenidos para revisión, de 1.320, por $253.614 millones. De esos, 12 ya tenían pagos por $17.579 millones. **Una retención no es una acusación**: la mayoría, 100 contratos, es por precio fuera de la banda de referencia, y eso lo tiene que mirar una persona. La pestaña **Método** explica cómo se detecta cada causa.

## Observación SECOP

Ruta [`/observacion`](https://kupo.lumak.co/demo?rd=/observacion).

[![Observación SECOP: compras repetidas por entidad y proveedor](../assets/capturas/demo-observacion.png)](../assets/capturas/demo-observacion.png)

Señales de riesgo en contratos de todo el país, filtrables por departamento: **Compras repetidas**, **Entidades concentradas** y **Municipios concentrados**. Una señal no es una acusación.
