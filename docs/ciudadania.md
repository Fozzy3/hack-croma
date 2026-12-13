# Ciudadanía: qué puede hacer quien no recibió su ayuda

Cuando una familia contesta que la ayuda no llegó o llegó incompleta, KUPO no se queda en la alerta. Le explica sus opciones, le deja elegir y le prepara un borrador. La persona lo revisa, lo autoriza y lo presenta. **KUPO nunca presenta nada por ella.**

## Las tres rutas

| Ruta | Para qué | Cuándo se recomienda |
|---|---|---|
| Derecho de petición | Pedirle a la entidad información o una respuesta | Por defecto: es gratis y deja prueba |
| Veeduría ciudadana | Vigilar entre varias personas la entrega y el gasto | Cuando les pasó a varias familias |
| Acción de tutela | Pedirle a un juez que proteja un derecho fundamental | Solo con un riesgo urgente o con una petición vencida |

[![Página de Ciudadanía en un celular: las tres rutas, con la recomendada para el caso, y el botón para pedir hablar con una persona](assets/capturas/demo-ciudadania.png){ width="300" }](assets/capturas/demo-ciudadania.png)

La recomendación la calcula `Ruta.aconsejar`. La persona puede elegir otra. La tutela nunca es el primer paso automático.

## En la llamada

Con la voz del navegador, la conversación y la pantalla mueven el mismo estado (`core/rutas.ts`): se puede empezar hablando y terminar con los botones. Si contestó ElevenLabs, al colgar sigue la voz del navegador con las rutas. Si la persona respondió con los botones, las rutas salen solo en la pantalla.

1. Ofrece explicar las opciones.
2. Pregunta si hay un riesgo urgente. Si lo hay, primero dice que llame al 123.
3. Si no lo hay, pregunta si les pasó lo mismo a otras familias.
4. Explica las tres rutas, recomienda una y deja elegir.
5. Pide autorización. Sin un sí, no se guarda nada.
6. Abre el caso y dice el número.

| Si pasa esto | Qué hace |
|---|---|
| Silencio o no se entiende | Repite una vez. A la segunda deja los botones en la pantalla, en esa misma pregunta: la de urgencia no se salta. Nunca elige por la persona |
| Cambia de opinión | Puede nombrar otra ruta antes de autorizar; después puede cambiarla en el caso mientras no lo haya presentado |
| Se corta la llamada | Las opciones quedan en la pantalla de ese navegador y se retoman donde iban |
| Pide hablar con una persona | Queda anotado para el supervisor y se le da el teléfono de la Defensoría |

La ronda de llamadas usa la voz del navegador: en la demo, con cuatro respuestas simuladas; con datos reales, una sola llamada en vivo. **No se ha probado con un teléfono real.**

## El caso

Estados: borrador → autorizado → presentado → respondido → cerrado.

- **Borrador.** Trae los hechos, lo que se pide y los espacios para nombre, documento y firma. Esos datos se llenan a mano en el papel: KUPO no los pide.
- **Autorizado.** La persona autoriza el texto exacto que ve: se manda su huella SHA-256 y, si el texto cambió, el servidor responde 409.
- **Presentado.** Lo anota la persona, con fecha, lugar y radicado. Para una petición se calculan 15 días hábiles, con los festivos de Colombia.
- **Vencido.** Si pasó la fecha y no se anotó la respuesta, se ofrece preparar la tutela.

La autorización queda sellada en la cadena con la ruta y la huella del documento, sin el texto ni el número del caso.

## Quién ve qué

La página es `/ciudadania`. No usa `X-Rol`: ningún cargo de la entidad sirve para entrar ni para ver un caso.

- **Con datos reales** manda el correo de la sesión de Google. Se guarda su HMAC, no el correo.
- **En la demo** el servidor da una clave al azar, que viaja en `X-Ciudadano` solo a estas rutas. En la base queda su SHA-256.
- **Cada persona ve solo lo suyo.** El caso de otra responde 404, igual que uno que no existe. Lo prueban `CiudadaniaTest` y `CiudadaniaRealTest`.
- **Lo público** (`GET /ciudadania/resumen`) son conteos, y uno de 1 a 4 sale como «<5».
- **Borrar.** `DELETE /ciudadania/yo` borra a la persona, sus casos y sus vínculos. Los reportes de novedad quedan sin relación con ella.

Una ayuda se agrega con el pase de un solo uso que deja la llamada o con el código del QR de la entrega.

## Fuentes

Consultadas el 13 de diciembre de 2026.

| Qué se dice | Fuente |
|---|---|
| La petición es gratis, no necesita abogado y puede ser verbal | [Ley 1755 de 2015](https://normograma.mintic.gov.co/mintic/compilacion/docs/ley_1755_2015.htm), arts. 13 a 16 |
| Plazo de 15 días hábiles, hasta el doble con aviso | Ley 1755 de 2015, art. 14 |
| Si la entidad no es competente, traslada la petición | Ley 1755 de 2015, art. 21 |
| Por el sismo, una entidad puede suspender plazos hasta el 31 de diciembre de 2026 | [Decreto 1384 de 2026](https://cancilleria.gov.co/normograma/compilacion/docs/decreto_1384_2026.htm), art. 2 |
| Cómo se forma e inscribe una veeduría, y quién no puede ser veedor | [Ley 850 de 2003](https://normograma.mintic.gov.co/mintic/compilacion/docs/ley_0850_2003.htm) |
| La tutela no necesita abogado y se decide en máximo 10 días | [Constitución, art. 86](https://normograma.mintic.gov.co/mintic/compilacion/docs/constitucion_politica_1991.htm) y [Decreto 2591 de 1991](https://normograma.mintic.gov.co/mintic/compilacion/docs/decreto_2591_1991.htm) |
| A qué juez le corresponde | [Decreto 333 de 2021](https://normograma.mintic.gov.co/mintic/compilacion/docs/decreto_0333_2021.htm), art. 1 |

**Lo que no se afirma**, porque no es cierto en todos los casos o no se pudo verificar: que la entidad responderá en 15 días, que la tutela consigue la ayuda, que hay que presentar antes una petición, que una veeduría exige un número mínimo de personas o que inscribirla es gratis en todo el país.

Es orientación general y no reemplaza a un abogado.
