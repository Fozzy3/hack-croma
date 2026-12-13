# Guía por rol

<p class="kupo-eyebrow">Coordinador · ordenador · supervisor · tesorero</p>

En KUPO cada paso del gasto lo hace un cargo distinto. Quien contrata no confirma la entrega y no paga. La API rechaza con `sin_permiso` lo que no le toca a un cargo, y la pantalla desactiva ese botón y ofrece **Seguir como…** el cargo que sí puede.

| Cargo | Su parte del gasto | Guía |
| --- | --- | --- |
| Coordinador de la emergencia | Reparte el presupuesto verificado en rubros y mueve los topes | [Coordinador](coordinador.md) |
| Ordenador del gasto | Compromete dinero, inscribe proveedores, contrata y registra facturas | [Ordenador del gasto](ordenador.md) |
| Supervisor del contrato | Confirma el recibido, llama a las familias y resuelve alertas | [Supervisor](supervisor.md) |
| Tesorero | Registra el pago | [Tesorero](tesorero.md) |
| Ciudadanía (sin cargo) | Ve su ayuda, reporta y prepara su propio caso | [Ciudadanía](ciudadania.md) |

## Los seis pasos de un contrato

| Paso | Lo hace |
| --- | --- |
| Contrato | Ordenador |
| Factura | Ordenador |
| Recibido | Supervisor |
| Llamada a la familia | Supervisor |
| Pago | Tesorero |
| Auditoría | Se sella sola |

La página de cada contrato muestra estos pasos y cuál sigue. Es la misma tabla que usa la ayuda de la app.

## De dónde sale el cargo

| | Demo | Datos reales |
| --- | --- | --- |
| Cargo | Se elige en la página. **No autentica.** | Es el que tiene el correo de la sesión en `CARGOS_REALES` |
| Quien no tiene cargo | Elige cualquiera | Solo lee |

La tabla de permisos es la misma en los dos modos. El detalle está en [Seguridad](../seguridad.md#quién-puede-hacer-qué), y de qué norma sale cada cargo, en [Marco legal](../legal.md#los-cargos).

Los cargos no cubren a quien recibe la ayuda. Esa persona tiene su propia página: [Ciudadanía](ciudadania.md). El QR de la entrega y el bot de Telegram están en [Radar ciudadano](../radar-ciudadano.md) y [Veeduría](../veeduria.md).
