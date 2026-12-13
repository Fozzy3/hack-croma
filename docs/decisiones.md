# Decisiones del diferenciador

Actualizado el 12 de diciembre de 2026. Qué se decidió, qué es probable y qué sigue abierto. Las reglas del sistema están en [requerimientos.md](requerimientos.md).

## Decidido

| Decisión | Por qué | Estado |
|---|---|---|
| **Detector de colusión** en el motor | En urgencia casi no hay licitaciones, así que compara cotizaciones. Inspirado en el ganador de la hackatón anticorrupción de Hong Kong de 2025 | API, pruebas y pantalla `/colusion`; en rojo retiene la asignación |
| **Facturas en rojo y verde** en el motor | Otro proyecto premiado en esa hackatón marcaba así los documentos. Se entiende de un vistazo | Hecho, en API y pantalla |
| **Llamar a la gente antes de pagar** | Le pregunta a quien debía recibir, no solo a los papeles | Funciona en la demo; cómo usarla en [llamada.md](llamada.md) |
| **Dos voces para la llamada** | ElevenLabs es limitado: por defecto habla el celular, y ElevenLabs solo con una bandera y con regreso al celular | Hecho; falta probar ElevenLabs con una cuenta |
| **IA en el flujo**: leer la factura en PDF y explicar alertas | Ahorra digitación y aclara por qué se frenó. Una persona confirma y la IA no decide | Hecho; falta probarla con una clave real |

Regla del semáforo: rojo si está bloqueada, rechazada o con alerta abierta; amarillo si falta el recibido o que conteste un beneficiario; verde si está lista para pagar o pagada. Siempre con texto o ícono, no solo color (R12).

## La llamada antes de pagar

**La idea:** antes de habilitar un pago, un asistente de voz llama a quienes debían recibir la ayuda y pregunta si llegó y cuánto. Si cobraron 200 y la gente dice que llegaron 120, el pago se retiene.

**La evidencia:** en Telangana (India), en 2018, un call center del gobierno llamó a unos 50.000 beneficiarios de un programa de pagos a agricultores. Se eligieron zonas al azar, y **los funcionarios de esas zonas sabían de antemano que los iban a evaluar con esas llamadas**.

| Resultado | Cifra |
|---|---|
| Recibieron su pago | 84,3 % con llamadas, 83 % sin ellas |
| Agricultores adicionales que recibieron su pago | 17.000 |
| Costo del call center | US$36.000 |
| Costo por cada dólar adicional entregado | 3,6 centavos |

Fuente: [Banco Mundial, 2019](https://blogs.worldbank.org/en/developmenttalk/testing-impact-phone-calls-service-delivery-india).

**Qué tomamos:**

1. **Avisar de antemano.** Al asignar, el proveedor y el actor quedan informados de que se llamará a los beneficiarios. No es solo detectar: saberlo puede cambiar la conducta.
2. **Elegir al azar** a quién se llama, para que nadie sepa quién va a responder.
3. **Preguntar poco:** si llegó y cuánto.

**Qué cambia frente a la India:** allá llamaron personas y después de la entrega del cheque. Aquí llamaría una IA y antes del pago al proveedor. Esa combinación **no está probada**; no se puede prometer el mismo resultado.

**Condiciones:**

- La IA pregunta y anota; una regla compara cantidades y una persona decide.
- Se identifica como asistente automático al empezar.
- No contestar no significa que la ayuda no llegó: el caso pasa a una persona.
- El teléfono es un dato personal: pide autorización y no va en la cadena (Ley 1581). En la demo, solo teléfonos del equipo.
- La plata de la demo es ficticia y se dice en pantalla.

**No decir:** "somos los primeros". No encontramos otro caso igual, pero la búsqueda fue corta.

## Abierto

- [x] ¿Un nivel rojo de colusión frena la asignación o solo avisa? Se decidió frenarla: queda en revisión hasta que decida el supervisor. Amarillo solo avisa.
- [ ] ¿«Peso con Destino» es el producto? Cada aporte tiene un destino y quien lo puso ve en qué ayuda terminó.
- [ ] ¿Entra la detección de soportes imposibles entre actores, como la misma máquina el mismo día en dos municipios? El usuario la ve como funcionalidad, no como diferenciador.

## Descartado como diferenciador

| Idea | Por qué no |
|---|---|
| Pasar los contratos reales por el motor, en orden de fecha | Hay que explicarla para entenderla. Sirve como dato del pitch |
| Recibido con código QR confirmado por la comunidad | No convenció |
| Retar al jurado a robarse la plata, tarjeta que se declina y pedido por voz | No convencieron |

## Referentes revisados

| Caso | Qué tomamos | Verificación |
|---|---|---|
| [DREAM, Ucrania](https://www.open-contracting.org/2023/08/14/the-ukrainian-dream-making-wartime-reconstruction-digital-and-accountable/) | Cualquiera ve en qué etapa va cada proyecto | Leído; cifras de 2023 |
| [Hackatón de la ICAC, Hong Kong, 2025](https://www.icac.org.hk/icac/hackathon/2025/en/grand-finale.html) | Colusión y semáforo | Leído |
| [Building Blocks, Programa Mundial de Alimentos](https://www.wfp.org/building-blocks) | Cruzar ayudas entre organizaciones. Reporta US$288 millones ahorrados desde 2022 | Solo el resumen del buscador; confirmar antes de citar |
| [Alice, Brasil](https://oecd-opsi.org/innovations/robot-alice-bid-contract-and-notice-analyser) | Alertas sobre licitaciones. R$9.700 millones suspendidos o cancelados entre 2019 y 2022 | Solo el resumen del buscador; confirmar antes de citar |

## Datos de SECOP para el pitch

Consultados el 12 de diciembre de 2026 con el filtro de la sección 6 de los requerimientos:

- 343 contratos por urgencia manifiesta suman $222.975 M: el 75 % del valor.
- Según SECOP, se han pagado $21.375 M de $297.663 M. **Cerca del 93 % no aparece como pagado**, aunque el registro de pagos puede estar atrasado.
- 21 proveedores tienen contratos con dos entidades distintas. Es un hecho, no una señal de irregularidad.
