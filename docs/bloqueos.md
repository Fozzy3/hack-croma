# Cuando una regla bloquea

<p class="kupo-eyebrow">Bloquear, retener y avisar son cosas distintas</p>

KUPO responde de tres maneras a un intento que no cumple. Cada una tiene su efecto sobre el dinero y quién la resuelve.

| Respuesta | Qué pasa | Quién destraba |
| --- | --- | --- |
| **Bloqueo** | La API responde 409 con la regla y nadie lo puede saltar | Cambia la situación: más cupo, otro proveedor, otra factura |
| **Retención** | El contrato o la factura queda en revisión, sin usar cupo y sin poder pagarse | El supervisor, con motivo y justificación |
| **Aviso** | `colusion_amarillo` avisa y el contrato queda aceptado | Nadie: solo informa |

La lista de reglas y alertas, con su código, está en [Reglas y alertas](reglas.md).

## Un ejemplo: el contrato que no cabe

Agua tiene $20 M disponibles y el ordenador pide un contrato de $60 M.

```json
{
  "error": "El rubro no tiene cupo suficiente",
  "codigo": "tope_excedido",
  "details": { "regla": "C1", "faltante": 40000000 },
  "regla": "C1",
  "faltante": 40000000
}
```

La página muestra el motivo y cuánto falta. El cliente decide por `codigo`, no por el texto, que puede cambiar.

El intento no desaparece:

- Queda guardado con estado `bloqueada` y sellado en la cadena, con su regla y su faltante.
- Aparece en la pestaña **Bloqueados** de [Contratos](funciones/pagar.md#contratos).
- Suma al banner de [Alertas](funciones/pagar.md#alertas): «$X millones protegidos antes del giro en Y intentos frenados».

Un bloqueo se guarda a propósito. Si el servicio lanzara la excepción antes de guardar, se perdería la evidencia: por eso el servicio devuelve el intento bloqueado y el 409 sale después del commit.

## Cómo se destraba

| Si frena | Qué sirve |
| --- | --- |
| C1, tope del rubro | El coordinador mueve puntos de la reserva o de otro rubro, o entra más presupuesto. Con el cupo nuevo, el mismo contrato pasa |
| C2, saldo del actor | El actor compromete más dinero y el coordinador lo verifica |
| P1, proveedor no aprobado | El supervisor resuelve sus alertas, o se elige otro proveedor |
| P2 o P3, monto máximo o reputación | Otro proveedor, o esperar que la comunidad mejore su puntaje. Con menos de 50 puntos solo lo rehabilita el supervisor |
| U1 a U3, fase de la urgencia | Reducir el valor al tope de la fase o agregar la justificación |
| F1 a F3 y F6 a F9, al registrar la factura | La factura bloqueada queda guardada como evidencia. Se registra otra corregida o se corrige el contrato |
| F4, recibido | Lo confirma otro cargo, el supervisor |
| F5, pago con pendientes | Se resuelve cada pendiente que el contrato muestra |
| F10, entrega fantasma | El supervisor resuelve la alerta. Mientras esté abierta, se retiene solo el pago de esa factura; los demás pagos del proveedor siguen |

Cuando el supervisor libera la última alerta de un contrato en revisión, las reglas P1, P2, P3, C2 y C1 se revisan otra vez, porque el cupo pudo cambiar. Si ya no cabe, la API responde 409 y la alerta sigue abierta.

## Qué se revierte y qué se guarda

| Regla | Efecto |
| --- | --- |
| Asignaciones y facturas que incumplen una regla | Se guardan como `bloqueada`, selladas |
| C3, C7, C10, F4, F5, F8 a F10 al pagar | Revierten la operación: no queda registro del cambio |
| Cualquier bloqueo | Cuenta en el radar de intentos frenados, que corre aparte y no mueve dinero |

## Sin respuesta no se aprueba a ciegas

Cuando falta un dato, el contrato o la factura no pasa por defecto. Sin precio de referencia, el contrato queda en revisión (`sin_referencia`). Si falla la consulta del precio, queda `precio_sin_verificar`. Si la DIAN no responde al registrar, la factura queda con `dian_sin_verificar` y no se paga hasta que el supervisor la libere con un motivo. Con datos reales y sin Croma pasa siempre: la API no simula la respuesta de la DIAN. La excepción es la Procuraduría: si no responde, hoy no detiene la aprobación. Si responde con antecedentes, abre `antecedentes_procuraduria` y el proveedor queda en revisión.

## Probarlo

En [Poner a prueba](funciones/poner-a-prueba.md), **Ataca el sistema** corre cinco fraudes contra las reglas reales y deshace todo al terminar. El [agente atacante](red-team.md) lanza cientos de intentos distintos y deja en una cola los que pasaron.
