# Visión general

<p class="kupo-eyebrow">Control previo del gasto de la emergencia</p>

KUPO reúne el gasto de entidades, ONG y cooperantes en una emergencia. Revisa proveedores, topes y facturas **antes** de asignar y **antes** de pagar. Nace del [reto «Gasto de la emergencia»](https://hack.usecroma.com/retos/gasto-de-la-emergencia). Los datos de la demo son ficticios.

[![Un contrato de botiquines con factura y recibido en regla, pero con el pago frenado porque una familia dijo que no le llegó nada](assets/capturas/pago-frenado.png)](assets/capturas/pago-frenado.png)

Contrato, factura y recibido en regla. La familia dice que no le llegó nada y el pago se frena.

## El problema

Del sismo de agosto de 2026 hay 1.215 contratos en SECOP II por $297.663 millones, de 143 entidades. El 89 % del valor fue por contratación directa. Es la consulta del 12 de diciembre en datos.gov.co, que se detalla en [Requerimientos](requerimientos.md#6-datos-reales).

La contratación directa es legal en una urgencia. Lo que falta es control mientras el dinero se mueve: que el rubro tenga cupo, que la empresa exista y no sea de papel, que la factura no se cobre dos veces y que la ayuda llegue.

!!! info "Retenido no es fraude"
    «Retenido para revisión» no acusa a nadie. En la máquina del tiempo de la demo, 121 contratos del sismo habrían quedado retenidos, y 100 de ellos valen más de 10 veces la mediana de su categoría. Eso lo tiene que mirar una persona. Se repite en la app, en [Poner a prueba](funciones/poner-a-prueba.md).

## Cómo funciona

El dinero avanza por seis pasos. Un paso que no cumple las reglas se bloquea con su motivo.

1. **Presupuesto verificado.** Los actores comprometen dinero. Cuenta desde que el coordinador comprueba el documento.
2. **Contrato.** Debe caber en el cupo del rubro y en el saldo del actor, y el proveedor debe estar aprobado.
3. **Factura.** Se revisa el CUFE, el NIT y el valor contra el contrato y contra la DIAN.
4. **Recibido.** Lo confirma el supervisor, no quien contrató.
5. **Llamada a las familias.** Se pregunta cuántas unidades llegaron y se compara con la factura.
6. **Pago y auditoría.** Solo sin pendientes. Cada movimiento queda sellado en una cadena de hashes.

<!-- diagrama: recorrido-dinero
[![Recorrido del dinero: del presupuesto verificado a la auditoría, con los bloqueos en cada paso](diagramas/recorrido-dinero.svg)](diagramas/recorrido-dinero.svg)

Fuente editable: [`diagramas/recorrido-dinero.drawio`](diagramas/recorrido-dinero.drawio).
-->

Cada paso lo hace un cargo distinto: coordinador, ordenador del gasto, supervisor y tesorero. Quien contrata no confirma la entrega ni paga. Detalle en la [guía por rol](guias/index.md).

## Dónde hay IA

- Lee la factura en PDF y llena el formulario. Una persona confirma cada dato.
- Explica cada alerta en lenguaje claro.
- Conversa con la familia en la llamada, si se activa ElevenLabs. Si no, habla la voz del celular con un guion fijo.

**La IA nunca decide un pago.** Bloquean las reglas, y las alertas las resuelve una persona con su justificación. Los datos personales se tapan antes de llegar a la IA ([Blindaje](blindaje.md#2-datos-personales-tapados-antes-de-la-ia)).

## Por dónde se usa

Todas las entradas usan el mismo motor de reglas de la API.

| Entrada | Qué hace |
| --- | --- |
| Web | La aplicación completa, con el tour de la demo |
| Bot de Telegram | Un canal del [asistente](asistente.md), con texto y notas de voz |
| Extensión de Chrome | Sobre una página de SECOP II, muestra el análisis del contrato con un semáforo |
| Servidor MCP | Deja que un agente lea el dinero del sismo. Solo lectura |

## Adónde seguir

| Si quieres | Lee |
| --- | --- |
| Probar la demo o correrlo en local | [Empezar](empezar.md) |
| Saber qué hace cada cargo | [Guía por rol](guias/index.md) |
| Ver las pantallas | [Funciones](funciones/index.md) |
| Entender qué bloquea y qué avisa | [Reglas y alertas](reglas.md) |
| Ver las piezas y las decisiones técnicas | [Arquitectura](arquitectura.md) |
| Integrarte con la API | [Endpoints](api.md) |
| Revisar seguridad y marco legal | [Seguridad](seguridad.md) y [Marco legal](legal.md) |
| Saber qué tan probado está | [Pruebas](pruebas.md) |
| Saber qué es simulado | [Qué es simulado](simulado.md) |
