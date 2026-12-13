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

## Llamada telefónica real

Apagada por defecto: sin llaves, la demo sigue igual. Prendida, ElevenLabs marca a un teléfono de verdad con el número de Twilio importado y **la respuesta llega desde su servidor**, no desde el navegador.

| Paso | Endpoint | Rol (`X-Rol`) |
|---|---|---|
| Marcar | `POST /llamadas/reales` con `{"telefono": "+573001234567", "llamadaId": 12, "nombre": "Marta"}` | coordinador |
| Ver estado | `GET /llamadas/reales/{id}`: si sigue en curso, le pregunta a ElevenLabs | cualquiera |
| Lista y si está prendida | `GET /llamadas/reales` | cualquiera |
| Aviso de ElevenLabs | `POST /llamadas/reales/webhook`, con la firma `ElevenLabs-Signature` | nadie: lo valida el HMAC |

`llamadaId` y `nombre` son opcionales. Con `llamadaId`, la llamada contesta la llamada en vivo de esa ronda: si la respuesta es clara, queda como si el beneficiario hubiera respondido, con sus alertas. Si no es clara (`sin_confirmar`), la ronda sigue abierta y decide el revisor leyendo la transcripción.

A la cadena va: los dos últimos dígitos del teléfono, el id de la conversación, la respuesta, el SHA-256 de la transcripción, la hora de inicio y la duración. El número completo y el nombre no se guardan; la transcripción queda en la base, que sí se puede borrar.

**Por debajo:** `POST https://api.elevenlabs.io/v1/convai/twilio/outbound-call` (`agent_id`, `agent_phone_number_id`, `to_number`, variables `nombre`, `item` y `municipio`), y el resultado por `GET /v1/convai/conversations/{id}` o el webhook post-llamada. La respuesta sale del dato que recoge el agente; no la deducimos del texto, porque un «sí» puede ser «sí, soy yo».

### Configurarla, una sola vez

1. **Twilio:** crear la cuenta y comprar un número con voz. En cuenta de prueba solo llama a números verificados en *Verified Caller IDs*, y para Colombia hay que habilitar el país en *Voice → Settings → Geo permissions*.
2. **ElevenLabs → Agents → Phone Numbers → Import number → From Twilio:** número, *Account SID* y *Auth Token*. Copiar el id del número.
3. **Un agente para teléfono** (puede ser copia del de la web): sin la herramienta `registrar_respuesta`, que es del navegador. En **Analysis → Data collection** agregar el dato `respuesta`, de tipo texto: «Lo que confirmó la persona sobre si recibió la ayuda: si, no, incompleto o no_sabe. Vacío si no lo confirmó». Cambiar el paso 4 de las instrucciones por «Cuando lo confirme, agradece».
4. **Llave:** *Settings → API keys*, con permiso de ElevenLabs Agents.
5. **Webhook (opcional):** *Agents → Settings → Post-call webhook* a `https://api.<DOMINIO>/llamadas/reales/webhook` y copiar el secreto. Sin él, la API consulta la conversación cada vez que se pide el estado. Ojo: con `API_TOKEN` o el inicio de sesión de despliegue el webhook no pasa; queda la consulta.
6. En el `.env`: `LLAMADAS_REALES=true`, `ELEVENLABS_API_KEY`, `ELEVENLABS_PHONE_NUMBER_ID`, `ELEVENLABS_PHONE_AGENT_ID` (vacío = `ELEVENLABS_AGENT_ID`) y, si hay webhook, `ELEVENLABS_WEBHOOK_SECRET`. Reiniciar la API.

## A quién se llama: sorteo verificable

Ningún funcionario escoge. Se llama a **toda entrega desde `LLAMADAS_MONTO_SIEMPRE` pesos** (50 millones por defecto) **y a `LLAMADAS_PORCENTAJE` % del resto** (10 %), por sorteo con compromiso previo:

1. **Comprometer** (`POST /llamadas/sorteos`, coordinador): fija la lista de entregas que cubre (facturas sin bloqueo) y sella en la cadena el SHA-256 de una semilla al azar de 32 bytes y la huella de la lista. La semilla no sale por la API.
2. **Revelar** (`POST /llamadas/sorteos/{id}/revelar`, revisor): sella la semilla y la huella de la selección.
3. **Ver** (`GET /llamadas/sorteos`): regla, hash, semilla, selección y `verificado` (la semilla da el hash y el compromiso está en la cadena antes que la revelación).

Solo hay un sorteo pendiente a la vez y cada compromiso queda en la cadena: repetir hasta que salga lo conveniente se nota. Las entregas que llegan después del compromiso esperan al siguiente sorteo.

Cualquiera lo recalcula sin nuestro código:

```bash
S=<semilla revelada>
printf %s "$S" | sha256sum                      # debe dar el hash comprometido
h=$(printf %s 17 | openssl dgst -sha256 -hmac "$S" | awk '{print $NF}')
echo $(( 16#${h:0:8} % 10000 ))                 # la factura #17 sale si da menos de porcentaje × 100
```

Huella de la lista: SHA-256 de una línea `id:total` por entrega, en orden. Huella de la selección: SHA-256 de los ids separados por coma.

ponytail: la semilla la pone el servidor, que la guarda hasta revelarla. Para no confiar ni en él, mezclarla con un faro público de azar (drand) publicado después del compromiso.

## Límites

- **La ronda de la demo es una simulación.** Las cuatro respuestas simuladas siguen; la llamada real necesita la lista de beneficiarios de la entidad, con permiso para llamarlos.
- El repositorio es público: no poner nombres ni teléfonos reales. El nombre ficticio no se guarda ni va a la auditoría, pero en modo prod sí viaja a ElevenLabs.
- En la llamada del navegador la respuesta la envía el propio navegador y alguien podría falsificarla. En la llamada real la trae el servidor de ElevenLabs (consulta con la llave o webhook firmado).
- Chrome puede mandar el audio a Google para transcribirlo.
- Sin llamada no se paga. Si nadie contesta, el revisor decide con una justificación.
