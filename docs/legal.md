# Marco legal y qué le exige al sistema

Consultado el 12 de diciembre de 2026. Es investigación para el prototipo, no un concepto jurídico. Lo marcado **(lectura nuestra)** hay que validarlo con un abogado o mentor.

## Lo esencial

En esta emergencia se puede contratar directo y rápido, pero **hay que justificar cada contrato y se mantienen el control fiscal y los principios de la contratación**. El sistema no cambia esas reglas: ayuda a comprobar que se cumplieron antes de asignar y de pagar.

## Normas

| Norma | Qué dice | Estado |
|---|---|---|
| [Decreto 1171 de 2026](https://cancilleria.gov.co/normograma/compilacion/docs/decreto_1171_2026.htm) | Declara la situación de desastre (11 de agosto) | Citado en el Decreto 1420; no leímos su texto |
| [Decreto 1261 de 2026](https://cancilleria.gov.co/normograma/compilacion/docs/decreto_1261_2026.htm) | Declara la emergencia económica, social y ecológica (19 de agosto) | Avalado con condiciones, Sentencia C-366 de 2026 |
| [Decreto 1379 de 2026](https://cancilleria.gov.co/normograma/compilacion/docs/decreto_1379_2026.htm) | Crea el Fondo Milagro, bajo derecho privado | No encontramos fallo de la Corte |
| [Decreto 1420 de 2026](https://cancilleria.gov.co/normograma/compilacion/docs/decreto_1420_2026.htm) | Contratación directa para atender el sismo | Avalado con condiciones, Sentencia C-394 de 2026 |
| [Ley 1523 de 2012](https://cancilleria.gov.co/normograma/compilacion/docs/ley_1523_2012.htm), art. 66 | Contratos del desastre bajo reglas entre particulares; los territoriales, con el control fiscal de la urgencia manifiesta | Vigente |
| [Ley 80 de 1993](https://cancilleria.gov.co/normograma/compilacion/docs/ley_0080_1993.htm), arts. 40 y 43 | Tope de 50 % en adiciones; envío inmediato del expediente al control fiscal | Vigente |
| [Ley 1581 de 2012](https://cancilleria.gov.co/normograma/compilacion/docs/ley_1581_2012.htm) | Datos personales | Vigente |
| Resolución 0075 de 2026, Contraloría | Plan especial de vigilancia, con analítica y alertas | Solo vimos prensa, no el texto |

La Sentencia C-394 es del 26 de noviembre. La leímos en las notas de la compilación de la Cancillería, que citan el comunicado de prensa, no la sentencia completa.

## De la norma a la regla

| # | Regla del sistema | De dónde sale |
|---|---|---|
| L1 | El municipio debe estar en el Reporte Situacional 054 de la UNGRD. Si no, pide el soporte técnico de la UNGRD. | C-394 y C-366 |
| L2 | Un contrato por urgencia manifiesta necesita un acto administrativo que justifique por qué es necesario para esta crisis. | C-394, sobre el art. 2 |
| L3 | La contratación directa del Decreto 1420 vale hasta 12 meses después de la declaratoria de desastre: agosto de 2027. | C-394, sobre el art. 2 |
| L4 | Una adición mayor al 50 % exige acto motivado con soporte técnico y financiero. En interventoría no se permite. | C-394, sobre el art. 3; Ley 80, art. 40 |
| L5 | Al firmar por urgencia manifiesta, el sistema arma el expediente para el control fiscal, que tiene dos meses para pronunciarse. | Ley 80, art. 43 |
| L6 | No se habilita el pago sin recibido o prueba de que la obligación es exigible. | Considerandos y art. 9, num. 6 del Decreto 1379, para el Fondo Milagro. Lo aplicamos a todos **(propuesto)** |
| L7 | Las alertas señalan riesgos y una persona decide, con justificación registrada. | **(lectura nuestra)** |

Para el mínimo bastan **L2, L4 y L6**: son campos obligatorios y una comparación. Las demás van después.

Duda para el abogado: la Corte tumbó el inciso que extendía las adiciones sin tope a los contratos nuevos. Parece que el beneficio solo cubre contratos anteriores al decreto **(lectura nuestra)**.

## Datos personales

- Cargar solo datos de empresas. Nada de cédulas, cuentas bancarias, teléfonos ni correos.
- Ser público no elimina las obligaciones: quien usa datos sin autorización previa igual debe cumplir la ley (art. 10).
- Los bloques de la cadena no llevan datos personales, porque no se pueden borrar.
- A ClickHouse Cloud, Croma y el modelo de IA no se envían datos personales: la ley limita transferirlos a otros países (art. 26).
- La consulta de la Contraloría en Croma no recibe NIT, solo documentos de personas. Queda por fuera del mínimo.

## Riesgos de lo que decimos

- Una alerta no es una acusación. En la demo salta sobre proveedores ficticios.
- El monto menor para proveedores tardíos viene del reto, no de una norma. Debe ser una política que fija quien coordina, con criterios públicos **(lectura nuestra)**.
- Decir "complementa a SECOP". Publicar en nuestra plataforma no reemplaza publicar allá.

## Para el pitch

El Decreto 1379 le asigna al gerente del Fondo Milagro tres tareas que este sistema apoya: **garantizar la trazabilidad** (art. 9, num. 10), **pedir el pago cuando se acrediten los requisitos** (num. 6) y **proponer medidas para corregir sobrecostos** (num. 9).
