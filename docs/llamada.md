# Llamada al beneficiario antes de pagar

Con el recibido completo y sin alertas, **Facturas → Llamar a beneficiarios** lanza una ronda de cinco: cuatro respuestas simuladas y una en vivo, que suena en `/llamada`. El asistente pregunta y anota; una regla decide y, si algo no cuadra, lo mira el revisor.

| Responde | Qué pasa con el pago |
|---|---|
| Sí | Se puede pagar |
| No, o recibió menos | Alerta y pago frenado hasta que decida el revisor |
| No sabe | Queda anotado; no lo frena |
| No contesta | Sigue sonando. Con **No contestan** se cierra la ronda y decide el revisor |

## Los dos modos

| Modo | `LLAMADAS_ELEVENLABS` | Quién habla |
|---|---|---|
| **Demo** (por defecto) | `false` | La voz del propio celular, gratis y con guion fijo |
| **Prod** | `true` | ElevenLabs, con conversación libre. Gasta los minutos del plan |

En prod, si ElevenLabs no conecta en 8 segundos, falla o corta apenas empieza, **sigue la voz del celular**. Si tampoco se entiende la respuesta, quedan los botones en pantalla. La bandera cambia la voz, no los datos: las cuatro respuestas simuladas siguen en ambos modos.

## Usarla desde un celular

1. Android con Chrome, conectado por USB y con la depuración USB activa.
2. En el Chrome del computador: `chrome://inspect/#devices` → **Port forwarding** → `4200` a `localhost:4200` y `8080` a `localhost:8080`.
3. En el celular: `http://localhost:4200/llamada` → **Esperar llamada** → permitir el micrófono.

El micrófono solo funciona en `localhost` o con `https`. Si la API tiene `API_TOKEN`, el celular también lo necesita (ver `core/api.ts`).

## Configurar ElevenLabs

1. Crear un agente en español, elegir la voz y dejarlo **público** (sin autenticación). En su lista de dominios permitidos, poner solo los nuestros.
2. Primer mensaje: `Buenas, ¿hablo con {{nombre}}? Le habla Lucía, asistente virtual de verificación de ayudas. ¿Tiene un minuto?`
3. Crear una herramienta de tipo **Client** llamada `registrar_respuesta`, con un parámetro de texto obligatorio `respuesta` (`si`, `no`, `incompleto` o `no_sabe`), y marcar **Wait for response**.
4. Activar la herramienta para terminar la llamada y limitar su duración a dos minutos, si el panel lo permite.
5. En el `.env`: `LLAMADAS_ELEVENLABS=true` y `ELEVENLABS_AGENT_ID=<id del agente>`. Reiniciar la API.

Instrucciones del agente:

```text
Eres Lucía, asistente virtual de verificación de ayudas de emergencia en Colombia. Hablas con
{{nombre}}, con calidez, respeto y frases cortas, de usted. Si te preguntan, dices que eres un
asistente virtual, no una persona.

Tu única tarea es saber si {{nombre}} recibió esta ayuda: {{item}}, en {{municipio}}.

1. Si puede hablar, di que nos informan que ya la entregaron y pregunta si recibió lo suyo.
2. Si la respuesta no es clara, pregunta de otra forma una sola vez.
3. Repite lo que entendiste y pide que lo confirme.
4. Solo cuando lo confirme, usa registrar_respuesta con si, no, incompleto o no_sabe.
5. Agradece, di que queda registrado, despídete y termina la llamada.

Si no puede hablar o no es la persona, discúlpate y termina sin registrar nada.
Nunca pidas cédula, claves, dirección ni datos bancarios. Nunca prometas ayudas, pagos ni
fechas, ni acuses a nadie. Si cuenta un problema o una emergencia, lamenta la situación y di
que debe comunicarse con su alcaldía. No hables de otros temas.
```

## Límites

- **Es una simulación.** No marca a un teléfono real: para eso hace falta telefonía y la lista de beneficiarios de la entidad, con permiso para llamarlos.
- El repositorio es público: no poner nombres ni teléfonos reales. El nombre ficticio no se guarda ni va a la auditoría, pero en modo prod sí viaja a ElevenLabs.
- La respuesta la envía el navegador, así que alguien podría falsificarla. Con beneficiarios reales la debe enviar el proveedor de voz desde su servidor, con firma.
- Chrome puede mandar el audio a Google para transcribirlo.
- Sin llamada no se paga. Si nadie contesta, el revisor decide con una justificación.
