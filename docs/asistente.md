# Asistente: un núcleo, varios canales

El asistente responde preguntas sobre el gasto de la emergencia (cupo, rubros, proveedores, facturas, alertas y auditoría). Hay un solo núcleo en la API y cada canal es una capa delgada encima: la web (chat y voz) y Telegram. Las reglas, el guardrail y los datos son los mismos en todos.

## Contrato

### `POST /asistente`

Petición (JSON, máximo 4 KB):

```json
{ "conversacion": "uuid o null", "texto": "¿cuánto cupo le queda a agua?", "canal": "web | voz | telegram", "rol": "coordinador | actor | revisor | null" }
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

- Con `bloqueado: true`, `respuesta` trae una negativa cortés y `motivo` uno de `fuera_de_alcance`, `datos_sensibles`, `instrucciones` (intento de cambiar las reglas del asistente) o `vacio`.
- `canal` cambia solo la forma: `voz` responde en máximo 3 frases sin listas ni símbolos, para leer en voz alta; `telegram` permite listas cortas en texto plano; `web` permite Markdown simple.
- El asistente solo lee datos. No registra, asigna, paga ni resuelve nada.
- Errores: el catálogo de siempre (`codigo`). Sin la key de DeepInfra, `503 servicio_no_disponible`.

### `POST /asistente/voz/texto`

Cuerpo: audio (`audio/webm`, `audio/ogg`, `audio/wav` o `audio/mpeg`), máximo 2 MB. Lo transcribe Whisper en DeepInfra (misma key) y responde `{ "texto": "..." }`. Lo usan la web cuando el navegador no tiene reconocimiento de voz y el bot con las notas de voz.

### `GET /asistente/config`

```json
{ "ia": true, "voz": { "elevenlabs": true, "agente": "agent_id o null" } }
```

`elevenlabs` es `true` solo con `LLAMADAS_ELEVENLABS=true` y `ELEVENLABS_AGENT_ID`. El agente de ElevenLabs no tiene su propio cerebro para esto: usa la herramienta de cliente `consultar_asistente`, que el navegador resuelve llamando a `POST /asistente` con `canal: "voz"`.

## Identidad

Como el resto de la API: `Remote-User` lo pone el proxy (correo de Google o `demo`). El bot de Telegram corre en la red interna y llama directo a `api` (lista blanca, `Remote-User: telegram:<id>`) o a `api-demo` (`Remote-User: demo`). `Identidad` acepta `telegram:` seguido de dígitos.

## Guardrail

En cadena, de la más barata a la más cara; la primera que decide, decide:

1. **Reglas** (en la API, microsegundos): vacío, demasiado largo, números de tarjeta o documentos completos, intentos de cambiar las instrucciones.
2. **Juez en DeepInfra**: el modelo responde solo `DENTRO` o `FUERA` sobre si la pregunta trata del gasto de la emergencia. Presupuesto de 1,5 s; si se pasa, decide la regla por defecto (dejar pasar con el prompt acotado).
3. **Laya** (opcional, `ASISTENTE_LAYA_URL`): si está, va antes del juez, con presupuesto de 800 ms.

## Variables

| Variable | Para qué |
|---|---|
| `DEEPINFRA_API_KEY` | Respuestas, juez y Whisper |
| `ASISTENTE_MODELO_JUEZ` | Modelo del juez (por defecto el mismo del chat) |
| `ASISTENTE_MODELO_STT` | Por defecto `openai/whisper-large-v3-turbo` |
| `ASISTENTE_LAYA_URL` | Vacío = sin Laya |
| `TELEGRAM_BOT_TOKEN` | Vacío = el bot no arranca |
| `TELEGRAM_IDS_REALES` | IDs de Telegram, separados por coma, que ven los datos reales |
