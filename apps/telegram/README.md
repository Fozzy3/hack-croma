# Bot de Telegram

Un canal más del asistente ([contrato](../../docs/asistente.md)): pasa cada mensaje a `POST /asistente` con `canal: "telegram"` y devuelve la respuesta. Python 3.13 sin dependencias, long polling con `getUpdates`.

- **Quién ve qué.** Si el ID de Telegram está en `TELEGRAM_IDS_REALES`, pregunta a `api` con `Remote-User: telegram:<id>`; si no, a `api-demo` como `demo`. `/start` le dice a cada quien qué ve y cuál es su ID.
- **Notas de voz.** Las baja (máximo 2 MB), las transcribe con `POST /asistente/voz/texto`, muestra «🎙️ Entendí: …» y pregunta con ese texto.
- **Comandos.** `/start`, `/nueva` (otra conversación), `/rol coordinador|ordenador|supervisor|tesorero`, `/reportar`, `/resumen`, `/cancelar` y `/ayuda`.
- **Rendición de cuentas.** `/resumen Pereira, Risaralda` (o el código DIVIPOLA) pide `GET /rendicion/{municipio}` a la misma API que el asistente (real o demo según la lista) y responde el guion verificado, cuántas frases descartó el verificador y la huella sellada; si la API generó el MP3, lo manda con `sendAudio`. Ver [docs/rendicion.md](../../docs/rendicion.md).
- **Veeduría ciudadana.** `/reportar`, o compartir la ubicación, abre un reporte para todos, estén o no en la lista: pide la ubicación con el botón de Telegram (o «municipio, departamento») y qué pasó, lo manda a `POST /veeduria/reportes` de la API real y responde con el ticket y cuántos vecinos reportaron lo mismo. El ID del chat no sale del bot (va una huella) y la ubicación y el texto solo viven en memoria. Ver [docs/veeduria.md](../../docs/veeduria.md).
- **QR de una orden de entrega.** `t.me/<bot>?start=<código>` (o `/start <código>`) muestra qué se debía entregar y dónde, pregunta si llegó, no llegó o llegó incompleto, y acepta una foto (o «Sin foto»). Va a `POST /entregas/confirmar/{código}` de la API real con `X-Veeduria-Token` y la misma huella del chat de la veeduría. La foto solo vive en memoria; la API la re-codifica sin EXIF ni GPS. Ver [docs/radar-ciudadano.md](../../docs/radar-ciudadano.md).
- **Límites.** 10 mensajes por minuto por chat, 1000 caracteres por mensaje. Solo chats privados: en un grupo, los datos reales se verían por todos.
- **Estado.** Conversación y rol de cada chat en `/datos/estado.json`.
- **Logs.** Solo eventos y códigos, nunca el texto ni el token.
- **Sin `TELEGRAM_BOT_TOKEN`** escribe un aviso y queda dormido, para que `restart` no lo reinicie en bucle.

## Variables

| Variable | Por defecto |
|---|---|
| `TELEGRAM_BOT_TOKEN` | Vacío: no arranca |
| `TELEGRAM_IDS_REALES` | Vacío: todos ven la demo |
| `ASISTENTE_API_REAL` | `http://api:8080` |
| `ASISTENTE_API_DEMO` | `http://api-demo:8080` |
| `API_TOKEN` | Si la API lo pide, va en `X-Api-Token` |
| `TELEGRAM_LIMITE_MINUTO` | `10` |
| `VEEDURIA_TOKEN` | Vacío: `/reportar` dice que no está activa |
| `VEEDURIA_API` | `ASISTENTE_API_REAL` |
| `TELEGRAM_DATOS` | `/datos` |
| `TELEGRAM_API` | `https://api.telegram.org` (las pruebas lo cambian) |

## Pruebas

```bash
cd apps/telegram && python3 -I -m unittest
```

Usan un servidor HTTP falso que hace de Telegram y de la API.
