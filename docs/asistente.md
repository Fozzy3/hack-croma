# Asistente: un núcleo, varios canales

El asistente responde preguntas sobre el gasto de la emergencia (cupo, rubros, proveedores, facturas, alertas y auditoría). Hay un solo núcleo en la API y cada canal es una capa delgada encima: la web (chat y voz) y Telegram. Las reglas, el guardrail y los datos son los mismos en todos.

## Contrato

### `POST /asistente`

Petición (JSON, máximo 4 KB):

```json
{ "conversacion": "uuid o null", "texto": "¿cuánto cupo le queda a agua?", "canal": "web | voz | telegram", "rol": "coordinador | ordenador | supervisor | tesorero | null" }
```

Respuesta 200:

```json
{
  "conversacion": "uuid",
  "respuesta": "A Agua le quedan $20.000.000 de un tope de $300.000.000.",
  "bloqueado": false,
  "motivo": null,
  "guardia": { "fuente": "reglas | deepinfra | laya", "ms": 12 }
}
```

- Con `bloqueado: true`, `respuesta` trae una negativa cortés y `motivo` uno de `fuera_de_alcance`, `datos_sensibles`, `instrucciones` (intento de cambiar las reglas del asistente), `vacio` o `demasiado_largo` (más de 1000 caracteres). Los canales muestran `respuesta` y no necesitan distinguir el motivo.
- Con `bloqueado: false`, `motivo` es `null`. Un turno bloqueado no queda en la memoria de la conversación.
- `conversacion` null crea una nueva; el canal guarda la que vuelve y la reenvía. Se reenvían los últimos 4 turnos.
- `rol`: manda el del cuerpo; si falta o viene vacío, se toma el header `X-Rol`. Solo ajusta el tono del prompt: no da ni quita datos.
- `canal` null es `web`. Un `canal` o un `rol` que no están en la lista dan `400 datos_invalidos`; un cuerpo de más de 4 KB, `413 peticion_muy_grande`.
- `guardia.ms` es lo que tardó toda la cadena; `guardia.fuente`, el eslabón que bloqueó o, si pasó, el último que alcanzó a opinar (el juez, o `reglas` si el juez se pasó de su presupuesto).
- `canal` cambia solo la forma: `voz` responde en máximo 3 frases sin listas ni símbolos, para leer en voz alta; `telegram` permite listas cortas en texto plano; `web` permite Markdown simple.
- El asistente solo lee datos. No registra, asigna, paga ni resuelve nada.
- Errores: el catálogo de siempre (`codigo`). Sin la key de DeepInfra, `503 servicio_no_disponible`.

### `POST /asistente/voz/texto`

Cuerpo: el audio crudo (no multipart), con su tipo en `Content-Type` (`audio/webm`, `audio/ogg`, `audio/wav` o `audio/mpeg`; se aceptan parámetros como `audio/webm;codecs=opus`), máximo 2 MB. Otro tipo o cuerpo vacío: `400 datos_invalidos`; más de 2 MB: `413 peticion_muy_grande`. Lo transcribe Whisper en DeepInfra (misma key) y responde `{ "texto": "..." }`. Lo usan la web cuando el navegador no tiene reconocimiento de voz y el bot con las notas de voz.

### `GET /asistente/config`

```json
{ "ia": true, "voz": { "elevenlabs": true, "agente": "agent_id o null" } }
```

`elevenlabs` es `true` solo con `LLAMADAS_ELEVENLABS=true` y `ASISTENTE_ELEVENLABS_AGENT_ID`; `agente` es ese ID. No se usa `ELEVENLABS_AGENT_ID`: ese es el agente de la llamada al beneficiario, con otro personaje y otras herramientas. Sin agente propio, o si las dos variables tienen el mismo ID, `elevenlabs` es `false` y la web usa la voz del navegador o Whisper. `ia` es `true` con la key de DeepInfra; si el módulo IA está apagado, la ruta sigue respondiendo con `ia: false`. Es una lectura: no pide `X-Api-Token` ni cuenta en el límite de IA. El agente de ElevenLabs no tiene su propio cerebro para esto: usa la herramienta de cliente `consultar_asistente`, que el navegador resuelve llamando a `POST /asistente` con `canal: "voz"`.

## Identidad

Como el resto de la API: `Remote-User` lo pone el proxy (correo de Google o `demo`). El bot de Telegram corre en la red interna y llama directo a `api` (lista blanca, `Remote-User: telegram:<id>`) o a `api-demo` (`Remote-User: demo`). `Identidad` acepta `telegram:` seguido de dígitos.

## Guardrail

En cadena, de la más barata a la más cara; la primera que decide, decide:

1. **Reglas** (en la API, microsegundos): vacío, más de 1000 caracteres, números de tarjeta (13 a 19 dígitos seguidos, o en grupos de 4 con espacio o guion), intentos de cambiar las instrucciones. No se bloquean cédulas ni NIT: preguntar por un proveedor es normal.
2. **Juez en DeepInfra**: el modelo responde solo `DENTRO` o `FUERA` sobre si la pregunta trata del gasto de la emergencia. Presupuesto de 1,5 s; si se pasa, decide la regla por defecto (dejar pasar con el prompt acotado).
3. **Laya** (opcional, `ASISTENTE_LAYA_URL`): si está, va antes del juez, con presupuesto de 800 ms. La API le hace `POST` a esa URL con `{"texto": "..."}` y espera `{"bloqueado": true|false, "motivo": "..."}`; un `motivo` fuera de la lista se toma como `fuera_de_alcance`. Si falla, tarda o responde otra cosa, se salta.

El orden real es reglas → Laya → juez. Un eslabón que falla o se pasa se salta: la pregunta sigue con el prompt acotado.

## Límites

`POST /asistente` y `POST /asistente/voz/texto` cuentan en el límite de IA por IP (`LIMITE_IA`, 20 por minuto), como `/ai`. Son POST: con `API_TOKEN` puesto piden `X-Api-Token`, también al bot; con `API_TOKEN` vacío (producción) no lo piden y un `X-Api-Token` que llegue se ignora. `Remote-User` (`telegram:<id>` o `demo`) se acepta igual en las dos rutas. El filtro de idempotencia no los toca (solo leen). La nota de voz puede pesar hasta 2 MB; el resto de la API sigue en 1 MB.

## Variables

| Variable | Para qué |
|---|---|
| `DEEPINFRA_API_KEY` | Respuestas, juez y Whisper |
| `ASISTENTE_MODELO_JUEZ` | Modelo del juez (por defecto el mismo del chat) |
| `ASISTENTE_MODELO_STT` | Por defecto `openai/whisper-large-v3-turbo` |
| `ASISTENTE_LAYA_URL` | Vacío = sin Laya |
| `ASISTENTE_ELEVENLABS_AGENT_ID` | Agente de voz del asistente (no el de las llamadas). Solo con `LLAMADAS_ELEVENLABS=true`. Vacío = voz del navegador o Whisper |
| `TELEGRAM_BOT_TOKEN` | Vacío = el bot no arranca |
| `TELEGRAM_IDS_REALES` | IDs de Telegram, separados por coma, que ven los datos reales |
