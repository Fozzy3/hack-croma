# Ciudadanía

<p class="kupo-eyebrow">Quien recibe la ayuda · sin cargo de la entidad</p>

La persona que recibe la ayuda es la única que sabe si llegó. No tiene cargo en KUPO. Entra a `/ciudadania`, ve lo suyo y, si algo falló, prepara su propio caso. **KUPO nunca presenta nada por ella.**

La página tiene el botón **Ciudadanía** en el menú de la app. Ningún cargo de la entidad sirve ahí: cada persona ve solo lo suyo.

## Entrar

| Modo | Cómo se entra |
| --- | --- |
| Demo | **Entrar como persona de ejemplo**. Es una persona inventada, con dos ayudas a su nombre. Los datos se borran cada pocas horas |
| Datos reales | Con la sesión de Google. Se guarda una huella del correo, no el correo |

En la demo, la página da una clave. Con ella se vuelve a entrar desde otro celular, en **Ya tengo una clave**. Quien tenga la clave ve lo de esa persona.

## Qué hace

| Acción | Dónde |
| --- | --- |
| Ver sus ayudas y en qué etapa van | **Ayudas a su nombre** |
| Agregar una ayuda | Pegar el código del QR de la entrega, o el enlace completo |
| Decir que no le llegó completa | Botón de cada ayuda |
| Reportar una novedad | **Reportar una novedad**: qué pasa y el municipio. Recibe un ticket |
| Abrir un caso | Desde una ayuda, o **Abrir un caso** si no hay ayuda de por medio |
| Seguir un caso | **Sus casos** |
| Borrar sus datos | **Su cuenta**, **Borrar mis casos y mis datos** |

Una ayuda dice la entidad, el municipio y la etapa: contratada, facturada, recibida por la entidad o pagada. Si la persona ya respondió, también lo que dijo.

## Si la ayuda no llegó

Con **No me llegó completa** la página pregunta, en este orden:

1. **¿Hay un riesgo urgente ahora?** Si lo hay, dice que llame primero al 123.
2. **Elija un camino.** Muestra el derecho de petición, la veeduría y la tutela, cada uno con sus requisitos, plazo y fuentes. Marca uno como recomendado, y la persona puede elegir otro. La tutela nunca es el primer paso automático.
3. **Hable con una persona.** En cualquier momento puede pedirlo. La página da el teléfono de la Defensoría y, si la persona llegó por la llamada, el supervisor de la entrega queda enterado.

Las tres rutas y por qué se recomienda cada una están en [Ciudadanía](../ciudadania.md#las-tres-rutas).

## El caso

Al elegir el camino se abre un caso con número y un borrador del documento.

1. **Revisar el borrador.** Trae los hechos y lo que se pide. Se puede corregir o cambiar de camino mientras no se haya presentado.
2. **Autorizar.** **Lo leí y lo autorizo**: sin ese paso no queda nada guardado como autorizado.
3. **Descargar el PDF.** Los datos personales, como nombre, documento y firma, se llenan a mano en el papel. KUPO no los pide.
4. **Presentarlo.** Lo hace la persona, ante la entidad. Después anota la fecha, el lugar y, si hay, el radicado.
5. **Seguirlo.** Para una petición, la página muestra hasta qué día debe responder la entidad. Si vence sin respuesta, ofrece **Preparar la tutela** como un caso nuevo. Con **Ya me respondieron** o **Cerrar el caso** se termina.

La **Historia** del caso lista lo que se ha hecho, con fecha. Los estados y el detalle técnico están en [Ciudadanía](../ciudadania.md#el-caso).

## La llamada

Si el supervisor lanza la ronda de llamadas y la persona contesta que no recibió o recibió menos, la misma llamada ofrece explicar las opciones. Se puede hablar o tocar los botones: la voz y la pantalla mueven el mismo estado. Al final, la llamada abre el caso y deja un enlace al borrador en `/ciudadania`.

La llamada suena en el navegador y no se ha probado con un teléfono real ([Qué es simulado](../simulado.md)).

## Borrar los datos

**Su cuenta**, **Borrar mis casos y mis datos**, y confirmar con **Sí, borrar todo**. Se borran la persona, sus casos y sus vínculos. Los reportes de novedad quedan sin relación con ella.

## Lo que no hace

- No presenta peticiones, tutelas ni denuncias.
- No dice que la entidad vaya a responder, ni que la tutela consiga la ayuda.
- No reemplaza a un abogado: es orientación general.
- No pide cédula, teléfono ni correo.

Para las reglas de acceso, las fuentes legales y las pruebas, ver [Ciudadanía](../ciudadania.md). El QR de la entrega y el bot de Telegram están en [Radar ciudadano](../radar-ciudadano.md).
