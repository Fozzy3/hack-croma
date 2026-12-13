# Qué es simulado

<p class="kupo-eyebrow">Lo que la demo finge y lo que todavía falta</p>

La [demo en línea](https://kupo.lumak.co/demo) muestra los datos reales, en solo lectura. «Demo», en esta página, son los datos de ejemplo del entorno local y del bot de Telegram. Muestran el ciclo completo, pero varias piezas son de mentira o están programadas sin probar. Esta página las separa para que no se lea más de lo que hay.

## En la demo

| Qué | Cómo es en la demo | Con datos reales |
| --- | --- | --- |
| Actores, proveedores, contratos y facturas | Ficticios. Los NIT empiezan por 999… | Salen de SECOP II y del RUES, cargados por el servicio `real` |
| Contratos de SECOP del mapa y de la máquina del tiempo | **Reales** | Los mismos |
| Consulta a la DIAN | Simulada, y las facturas se marcan «DIAN (simulada)» | En vivo por Croma si hay `CROMA_API_KEY`. Sin ella, o con un NIT 999…, no se inventa nada: la factura queda **sin verificar** (alerta `dian_sin_verificar`) y solo se paga si la DIAN responde o si el supervisor la aprueba y escribe por qué |
| Registro oficial del proveedor (RUES, SECOP) | Simulado, y las alertas lo dicen: «registro simulado» | En vivo si hay bodega y Croma |
| Llamada a las familias | Por ronda, cuatro respuestas simuladas y una en vivo, en el celular de la misma página | Una sola llamada en vivo, por toda la factura. Contesta una persona en el equipo del supervisor y KUPO no comprueba quién es |
| Cargo | Se elige en pantalla y **no autentica** | Sale del correo de la sesión |
| Persona de ejemplo en Ciudadanía | Una persona inventada, con dos ayudas, que entra con un botón | No existe: entra quien tenga sesión de Google, con sus propias ayudas |
| Entregas a hogares y reportes | Datos sintéticos, con una zona de cédulas inventadas | Empiezan vacías |
| Reinicio | La base de la demo se restaura cada cierto número de horas | – |

Lo que se hace en la demo no toca los datos reales: son dos APIs sobre dos bases distintas ([Despliegue](despliegue.md#inicio-de-sesión)).

## Lo que falta

- **Llamar a familias reales.** Con datos reales se puede aprobar y registrar el pago, pero contesta quien esté frente al equipo. Falta la lista de beneficiarios de la entidad y llamar a su teléfono. KUPO registra el pago; el giro lo hace la entidad en su sistema.
- **La DIAN en vivo.** La consulta por Croma está programada, pero no se probó con una factura real. Sin `CROMA_API_KEY`, cada factura real necesita que el supervisor la apruebe por escrito.
- **Telegram y ElevenLabs.** Están programados y falta probarlos en condiciones reales. Sin ElevenLabs, la llamada habla con la voz del celular y un guion fijo.
- **Calibrar los umbrales.** Los topes de cada fase, el 30 % de sobreprecio, el ajuste por distancia y los demás son propuestas del equipo, por acordar con la entidad. Con las decisiones que sí están tomadas: [Decisiones del diferenciador](decisiones.md).
- **Cubrir todo con la auditoría.** La huella que sella la cadena cubre once tablas. Las entregas a hogares y las cantidades que reportan las familias quedan por fuera ([Modelo de datos](modelo-datos.md#qué-protege-la-cadena)).
- **Qué no es la cadena.** Es una cadena de hashes en nuestra base, con un sello de tiempo externo (RFC 3161, DigiCert por defecto) programado cada hora. No es una red distribuida. La llamada real a la autoridad de sellado se prueba a mano y se comprobó en producción ([Pruebas](pruebas.md)).
- **Datos personales.** Faltan cosas que pide el Decreto 1377, como la prueba de cada autorización y el plazo de borrado del asistente. La lista completa está en [Marco legal](legal.md#datos-personales).
- **Huecos de las reglas.** El agente atacante encontró intentos que pasan. Quedan en una cola con una regla propuesta ([Agente atacante](red-team.md)).
- **El sorteo no manda.** El sorteo de a quién llamar es una recomendación que cualquiera puede repetir: no lanza llamadas ni impide lanzarlas. Con cualquier factura la llamada sigue siendo obligatoria para pagar ([La llamada](llamada.md#a-quién-se-llama-sorteo-verificable)).
- **Ciudadanía sin presentar.** KUPO prepara el borrador de la petición, la veeduría o la tutela. No presenta nada y no se ha probado con una entidad ni con una persona real. Las fuentes legales y lo que no se afirma están en [Ciudadanía](ciudadania.md#fuentes).
- **Proveedores y vecinos reales.** Las reglas de reputación y el radar ciudadano dependen de familias que contesten. En los datos reales empiezan vacías.

## Lo que KUPO no es

- No es un concepto jurídico. Dice de qué norma sale cada regla y qué es lectura nuestra ([Marco legal](legal.md)).
- No reemplaza a SECOP: lo complementa. Publicar en KUPO no reemplaza publicar allá.
- No acusa a nadie. Una alerta o una retención es una razón para que una persona mire.
- La IA nunca decide un pago.
