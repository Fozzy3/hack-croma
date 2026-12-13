# Coordinador

<p class="kupo-eyebrow">Coordinador de la emergencia · <code>coordinador</code></p>

El coordinador arma el cupo: decide de cuánto dinero se parte y cómo se reparte entre rubros. Todo lo demás se mide contra eso.

## Qué hace

| Acción | Pantalla | Regla que lo cuida |
| --- | --- | --- |
| Registrar actores: entidad pública, privada, ONG o cooperante | Presupuesto | – |
| Verificar el documento de respaldo de un compromiso. Desde ahí suma al total | Presupuesto | – |
| Crear rubros con su porcentaje y los códigos CIIU que le corresponden | Presupuesto | – |
| Mover puntos entre rubros o desde la reserva, siempre con motivo | Presupuesto | C3 y C7 |
| Fijar la fecha de corte y el monto máximo de quien se inscribe tarde | Proveedores | – |
| Sellar la cadena en ese momento, con un testigo externo | Auditoría | – |
| Sortear a quién llamar: publica el hash de la semilla antes de elegir | Facturas, «A quién se llama» | Es una recomendación verificable: no lanza llamadas |

También cargan zonas de ayuda el coordinador, y lanzan el agente atacante él y el supervisor. Lista completa en [Endpoints](../api.md#permisos).

## Un cupo que se mueve

El tope de cada rubro es un porcentaje de un total que cambia. El recorrido de Agua con los datos de la demo:

| Qué pasa | Total | Tope de Agua | Asignado | Resultado |
| --- | --- | --- | --- | --- |
| Punto de partida (30 %) | $1.000 M | $300 M | $280 M | Quedan $20 M |
| Piden un contrato de $60 M | $1.000 M | $300 M | $280 M | **Bloqueado:** faltan $40 M |
| Un cooperante retira $300 M | $700 M | $210 M | $280 M | **Rubro excedido por $70 M:** no admite contratos nuevos |
| El coordinador pasa a Agua los 10 puntos de reserva y 2 de Vías | $700 M | $294 M | $280 M | Vuelve a tener cupo: $14 M |

- **Lo ya asignado se respeta.** Un rubro excedido no anula contratos: frena los nuevos y muestra el excedente.
- **Todo cambio de tope lleva motivo** y queda en la auditoría.
- C7 impide quitarle a un rubro puntos que dejen su tope por debajo de lo ya asignado.

[![Presupuesto por rubro: tope, asignado, facturado, pagado y disponible](../assets/capturas/demo-cupo.png)](../assets/capturas/demo-cupo.png)

## Lo que no puede

- Contratar, retirar compromisos, inscribir proveedores ni registrar facturas: eso es del [ordenador](ordenador.md).
- Resolver alertas ni confirmar recibidos: es del [supervisor](supervisor.md).
- Pagar: es del [tesorero](tesorero.md).

## Recorrido en la demo

El tour de la demo lo empieza con este cargo: **Cupo y topes**, luego **Mover puntos para desbloquear** un contrato que C1 bloqueó, y al final **Auditoría encadenada**, **Mapa** y **Asistente**. Ver [Comprar](../funciones/comprar.md) y [Rendir cuentas](../funciones/rendir-cuentas.md).
