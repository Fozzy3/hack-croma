# Supervisor

<p class="kupo-eyebrow">Supervisor del contrato · <code>supervisor</code></p>

El supervisor comprueba que la ayuda llegó. Confirma el recibido, pregunta a las familias y decide las alertas. Su firma es lo que separa un contrato en regla de uno pagable.

## Qué hace

| Acción | Pantalla | Detalle |
| --- | --- | --- |
| Confirmar el recibido, por partes si hace falta | Contrato | Quien pidió el contrato no puede (F4) |
| Lanzar la llamada a las familias y cerrar la ronda con **No contestan** | Contrato | Solo con el recibido completo y sin alertas abiertas |
| Revelar la semilla del sorteo de a quién llamar | Facturas, «A quién se llama» | El coordinador publica el hash antes. Es una recomendación verificable: no lanza llamadas |
| Liberar o confirmar una alerta | Alertas | Siempre con motivo y justificación |
| Rehabilitar un proveedor con menos de 50 puntos de reputación | Proveedores | Vuelve a 50 |
| Aceptar o descartar los huecos que encontró el agente atacante | Poner a prueba | Cada uno trae una regla propuesta |
| Exportar el expediente de una alerta para el control fiscal | Alertas | JSON o Markdown, con su hash |
| Ver las fotos de entregas que mandan los vecinos | Solo por la API | Sin metadatos |

## Resolver una alerta

Una alerta señala un riesgo, no un fraude. El supervisor la resuelve así:

| | Motivos que acepta | Qué pasa |
| --- | --- | --- |
| **Liberar** | `falso_positivo`, `justificado`, `dato_erroneo`, `otro` | Se cierra esa alerta. Si era la última, el proveedor queda aprobado o el contrato aceptado, si todavía pasa las reglas |
| **Confirmar** | `riesgo_confirmado`, `sin_soporte`, `otro` | Se cierran todas las alertas abiertas de esa misma entidad y queda rechazada |

Si al liberar la última alerta el contrato ya no cabe, la API responde 409 con la regla y la alerta sigue abierta. Con esos motivos se calcula cuántas veces acertó cada regla: pestaña **Precisión de las reglas**.

[![Alertas abiertas con el dinero protegido antes del giro](../assets/capturas/demo-alertas.png)](../assets/capturas/demo-alertas.png)

El botón **Explicar** de cada alerta pide a la IA que la cuente en palabras simples. La IA solo explica: no decide.

## La llamada

La llamada no pregunta «¿recibió la ayuda?», que se contesta con un sí. Pide un hecho que se compara con la factura: cuántas unidades llegaron y, si la factura lo trae, una marca o un tamaño. Cómo se compara y qué pasa con el pago está en [La llamada](../llamada.md).

## Lo que no puede

- Pedir contratos, inscribir proveedores ni registrar facturas: es del [ordenador](ordenador.md).
- Pagar: es del [tesorero](tesorero.md).

## Recorrido en la demo

En el tour: **Alertas**, **Recibido por el supervisor** y **Llamar a los beneficiarios**. Ver [Entregar](../funciones/entregar.md) y [Pagar](../funciones/pagar.md).
