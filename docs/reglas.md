# Reglas y alertas

Qué frena una operación, en qué orden se revisa y qué solo pide que alguien mire. El porqué de cada una está en [requerimientos.md](requerimientos.md).

- **Una regla bloquea.** La API responde 409 y nadie la puede saltar.
- **Una alerta señala un riesgo, no un fraude.** La decide el supervisor, con motivo y justificación.

En el código, la lógica pura vive en el `domain` de cada módulo, y los códigos de error en `shared/web/CodigoError.java`.

## Reglas que bloquean

### Al pedir un contrato (`POST /asignaciones`)

Se aplica la primera que falle, en este orden. El intento queda guardado como `bloqueada` y sellado.

| Orden | Regla | Frena cuando | `codigo` |
|---|---|---|---|
| 1 | U1 | La fecha está fuera de la vigencia de la urgencia | `urgencia_vencida` |
| 2 | U2 | El contrato supera el tope de su fase | `tope_de_la_fase` |
| 3 | U3 | Falta la justificación, desde la fase 2 | `falta_justificacion` |
| 4 | P1 | El proveedor no está aprobado | `proveedor_no_validado` |
| 5 | P2 | Supera el monto máximo del proveedor | `maximo_del_proveedor` |
| 6 | P3 | Supera el cupo que le deja su reputación | `reputacion_del_proveedor` |
| 7 | C2 | El actor no tiene saldo en lo que comprometió | `saldo_insuficiente` |
| 8 | C1 | El rubro no tiene cupo | `tope_excedido` |

P1, P2, P3, C2 y C1 se revisan otra vez cuando el supervisor libera la última alerta de un contrato en revisión, porque el cupo pudo cambiar.

**Fases de la urgencia**, con los valores por defecto (`FASES_*`), desde la declaratoria:

| Fase | Días | Máximo por contrato directo | Justificación |
|---|---|---|---|
| 1 | 1 a 15 | $1.500 M | No |
| 2 | 16 a 90 | $750 M | Obligatoria |
| 3 | 91 a 365 | $300 M | Obligatoria; con menos de 150 caracteres va a revisión (U4) |

**Cupo según la reputación** (P3): sin recorte desde 80 puntos; de 79 a 50 baja en línea hasta la mitad; con menos de 50 no contrata hasta que el supervisor lo rehabilite. Los puntos de cada evento están en [reputacion.md](reputacion.md).

### Al mover el presupuesto

| Regla | Frena cuando | `codigo` |
|---|---|---|
| C3 | No hay puntos suficientes en la reserva o en el rubro de origen | `puntos_insuficientes` |
| C7 | El rubro quedaría por debajo de lo ya asignado | `tope_bajo_lo_asignado` |
| C10 | El actor quiere retirar dinero que ya contrató | `compromiso_contratado` |

C4, C5, C6, C8 y C9 son comportamientos del cálculo, no errores: están en [requerimientos.md](requerimientos.md#3-reglas-del-cupo-lo-que-más-pesa).

### Al registrar una factura (`POST /facturas`)

También en orden, y el intento queda guardado como `bloqueada`.

| Orden | Regla | Frena cuando | `codigo` |
|---|---|---|---|
| 1 | F1 | El CUFE ya está registrado | `factura_duplicada` |
| 2 | F6 | La DIAN no tiene esa factura | `factura_no_existe` |
| 3 | F7 | La factura está anulada | `factura_anulada` |
| 4 | F8 | Está endosada en RADIAN (evento 037) | `factura_endosada` |
| 5 | F9 | Tiene un reclamo en RADIAN (evento 031) | `factura_con_reclamo` |
| 6 | F3 | El NIT no es el del proveedor del contrato | `nit_no_coincide` |
| 7 | F2 | Supera lo que queda del contrato | `factura_supera_contrato` |

### Al recibir y al pagar

| Regla | Frena cuando | `codigo` |
|---|---|---|
| F4 | Confirma el recibido el mismo cargo que pidió el contrato | `recibido_sin_separacion` |
| F8, F9 | El endoso o el reclamo apareció después de registrar: se consulta de nuevo antes de pagar | `factura_endosada`, `factura_con_reclamo` |
| F5 | La DIAN no responde al pagar o ya no da la factura como válida | `pago_con_pendientes` |
| F10 | La entrega de esta factura tiene abierta una alerta `entrega_fantasma` | `entrega_fantasma` |
| F5 | Queda algún pendiente: alerta abierta, recibido incompleto o llamada sin hacer o sin contestar | `pago_con_pendientes` |

La llamada es el último paso: solo se puede hacer con el recibido completo y sin alertas abiertas.

> **Con `MODO_DATOS=real` hoy no se puede pagar.** El pago exige que se haya hecho la ronda de llamadas, y `POST /facturas/{id}/llamadas` responde 409 `solo_en_demo` en ese modo, porque cuatro de las cinco respuestas son simuladas. Falta la ronda con familias reales.

## Alertas

### Sobre el proveedor

Con cualquiera de ellas queda en `revision` y no contrata (P1). Con `antecedentes` queda rechazado de una vez.

| Tipo | Aparece cuando |
|---|---|
| `antecedentes` | Declaró sanciones o inhabilidades vigentes |
| `antecedentes_procuraduria` | No las declaró, pero la Procuraduría las reporta |
| `empresa_reciente` | Se creó hace menos de seis meses |
| `sin_contratos` | No registra contratos previos |
| `sin_beneficiarios` | No entregó la declaración de beneficiarios finales |
| `direccion_repetida` | Comparte dirección con otro proveedor inscrito |
| `direccion_en_secop` | Comparte dirección con otras empresas en SECOP |
| `sin_verificar` | Ninguna fuente oficial respondió |
| `matricula_no_coincide` | La matrícula es más de 30 días posterior a la fecha declarada |
| `contratos_no_coinciden` | Declaró más del doble de los contratos que tiene en SECOP |
| `multas_secop` | No declaró sanciones y tiene multas en SECOP |
| `reputacion_critica` | Su puntaje cayó por debajo de 50. No cambia su estado: lo frena P3 |

Quien se inscribe después de la fecha de corte recibe además un monto máximo (`/proveedores/politica`).

Liberar `reputacion_critica` no lo habilita para contratar. Eso se hace con `POST /proveedores/{nit}/reputacion/rehabilitar`.

### Sobre el contrato

Lo dejan en `revision`, sin usar cupo, hasta que el supervisor decida.

| Tipo | Aparece cuando |
|---|---|
| `sobreprecio` | El precio pasa en más de 30 % la mediana de la Tienda Virtual, ajustada por lo lejos que queda el municipio (factor de 1,00 a 1,60) |
| `sin_referencia` | No hay precio con qué comparar |
| `precio_sin_verificar` | La consulta del precio falló |
| `actividad_distinta` | La actividad CIIU del proveedor no corresponde al rubro |
| `compra_duplicada_actores` | Otro actor compró algo parecido para el mismo municipio en los últimos 30 días |
| `urgencia_sin_justificacion_reforzada` | U4: la justificación es corta para la fase 3 |
| `colusion_rojo` | Un mismo par de cotizaciones junta dos señales o más |
| `colusion_amarillo` | Hay alguna señal, pero ningún par junta dos. **Solo avisa:** el contrato queda aceptado |

Si el contrato se bloqueó por una regla, no se abren estas alertas.

### Sobre la factura

Cualquiera abierta la pone en rojo y frena el pago (F5).

| Tipo | Aparece cuando |
|---|---|
| `posible_duplicada` | Mismo proveedor y número, o mismo valor con siete días o menos de diferencia |
| `sobreprecio` | Cobra más por unidad que el contrato, o pasa la banda de referencia |
| `fecha_anterior` | Es anterior al inicio de la emergencia |
| `cantidad_imposible` | Cobra más horas de maquinaria que las que caben en esos días |
| `cobrada_en_secop` | Ese CUFE ya se cobró en un contrato de SECOP |
| `cobro_sin_verificar` | No se pudo consultar SECOP |
| `dian_sin_verificar` | La DIAN no respondió al registrar |
| `beneficiario_no_recibio` | Una familia dice que no le llegó |
| `entrega_incompleta` | Recibió menos de lo facturado, con 10 % de tolerancia |
| `atributo_distinto` | Recibió otra marca, tamaño o presentación |
| `telefono_compartido` | El mismo teléfono es el contacto de tres familias o más |
| `sin_respuesta` | Se cerró la ronda con familias sin contestar |
| `entrega_fantasma` | Tres personas o más dicen que no llegó y la factura ya tiene recibido. Retiene el pago de esa factura (F10) y es prioritaria en la bandeja del supervisor |

### De la comunidad

No pasan por `/alertas` ni frenan nada por sí solas: `ayuda_duplicada` ([beneficiarios](beneficiarios.md)) y los reportes agrupados por municipio ([veeduría](veeduria.md)). Los reportes «no llegó» sí cuentan para `entrega_fantasma`.

## Cómo se resuelve una alerta

Solo el supervisor, y siempre con `motivo` y `justificacion`:

| | Motivos que acepta | Qué pasa |
|---|---|---|
| **Liberar** | `falso_positivo`, `justificado`, `dato_erroneo`, `otro` | Se cierra esa alerta. Si era la última, el proveedor queda aprobado o el contrato aceptado, si todavía pasa las reglas |
| **Confirmar** | `riesgo_confirmado`, `sin_soporte`, `otro` | Se cierran todas las alertas abiertas de esa misma entidad y queda rechazada. Una factura ya pagada conserva su estado |

Con esos motivos se calcula la precisión de cada regla (`GET /alertas/precision`): confirmadas sobre confirmadas más descartadas.

Si al liberar la última alerta el contrato ya no cabe, la API responde 409 con la regla y la alerta sigue abierta.

## Umbrales

Todos son propuestas del equipo, sin calibrar con datos reales. Se cambian por variable de entorno las fases (`FASES_*`), la ventana de compras repetidas (`TRES_W_VENTANA_DIAS`), la tolerancia y las familias por teléfono (`LLAMADAS_*`), y las personas que abren `entrega_fantasma` (`RADAR_UMBRAL`). Los demás están en el código.
