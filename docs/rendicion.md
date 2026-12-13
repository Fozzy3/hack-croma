# Rendición de cuentas en audio por municipio

Unos 30 segundos, leídos en voz alta, sobre el gasto de la emergencia en un municipio. **Ninguna cifra inventada**: el guion lo puede escribir la IA, pero cada número que dice se comprueba contra los datos antes de leerlo, y la frase que trae uno desconocido se descarta.

Se pide desde el geovisor (`/geo`, botón de altavoz en cada municipio de la lista o «Escuchar rendición de cuentas» con un municipio elegido) y desde Telegram (`/resumen Pereira, Risaralda`).

## Contrato

### `GET /rendicion/{municipio}`

`municipio`: «Pereira», «Pereira, Risaralda» o el código DIVIPOLA («66001»). Con un nombre repetido en varios departamentos hay que decir el departamento: no se adivina.

```json
{
  "municipio": "Pereira", "departamento": "Risaralda", "divipola": "66001",
  "guion": "Rendición de cuentas de Pereira, Risaralda. …",
  "pie": "Huella de verificación 3f9a1c2b.",
  "texto": "guion + pie: lo que se lee en voz alta",
  "hechos": { "…": "ver abajo" },
  "hechosJson": "los hechos tal como entraron a la huella",
  "verificacion": {
    "aprobada": true, "fuente": "deepinfra | plantilla", "plantillaPorRechazos": false, "maximoRechazos": 2,
    "cifras": [{ "texto": "20 millones de pesos", "tipo": "dinero", "canonica": "20000000" }],
    "rechazadas": [{ "frase": "Se ahorraron 500 millones de pesos.", "cifras": ["500 millones de pesos"], "motivo": "la cifra «500 millones de pesos» no está en los hechos" }]
  },
  "huella": "64 hex", "sellado": true,
  "audio": "/rendicion/audio/{huella} o null", "voz": "elevenlabs | navegador"
}
```

- `404 no_encontrado`: municipio o DIVIPOLA desconocido. `400 datos_invalidos`: vacío o de más de 120 caracteres.
- Es un GET, pero puede llamar a DeepInfra y a ElevenLabs: cuenta en el límite de IA por IP (`LIMITE_IA`), como `/ai`. No pide rol ni token.
- Con los mismos hechos se devuelve la misma rendición (memoria de la API, 64 entradas): no se vuelve a llamar al modelo ni a sellar. Los hechos incluyen la fecha del día, así que al menos cambia una vez al día.

### `GET /rendicion/audio/{huella}`

El MP3 (`audio/mpeg`) de una rendición ya pedida. Vive en memoria (32): tras reiniciar la API da 404 hasta pedir la rendición otra vez.

## Los hechos

Solo agregados del municipio. Ningún nombre de persona ni de proveedor, ninguna cédula, NIT o texto de un reporte ciudadano.

| Campo | De dónde |
|---|---|
| `plataforma.contratos`, `valor`, `valor_texto` | Asignaciones aceptadas en el municipio |
| `plataforma.en_revision`, `valor_en_revision(_texto)` | Asignaciones en revisión |
| `plataforma.dinero_frenado(_texto)`, `asignaciones_bloqueadas`, `facturas_retenidas` | Lo que el control previo bloqueó: asignaciones y facturas |
| `secop.contratos`, `valor(_texto)`, `porcentaje_directa` | Contratos del sismo en el warehouse. Sin warehouse, `disponible: false` |
| `alertas_abiertas.control_previo` | Alertas abiertas de asignaciones y facturas del municipio, por tipo |
| `alertas_abiertas.ciudadanas`, `ayuda_duplicada`, `total` | Alertas de la veeduría y del cruce de beneficiarios |
| `reportes_ciudadanos` | Reportes de la veeduría (sin verificar) |
| `cobertura_ayuda` | Hogares afectados, entregas, índice y estado, como en el mapa de cobertura. Solo si se conoce el DIVIPOLA |
| `emergencia`, `fecha_corte` | Nombre de la emergencia y fecha de hoy |

El municipio se compara sin tildes ni mayúsculas, y el departamento solo si los dos lados lo dicen (igual que la veeduría).

## El guion

1. **Con `DEEPINFRA_API_KEY`**, el modelo del chat escribe 75 a 90 palabras con los hechos (los datos pasan por el mismo `RedactorPii` de siempre, aunque son agregados). Instrucción: solo cifras de los hechos, copiadas tal cual; el dinero, copiando los campos `_texto`.
2. Se corta a 110 palabras por frases y pasa por el verificador.
3. Si se descartan más de `RENDICION_MAXIMO_RECHAZOS` frases (2 por defecto) o no queda ninguna, se lee la **plantilla**. Sin key o si el modelo falla, también.
4. La plantilla es determinista y solo usa cifras de los hechos; igual se verifica.

## El verificador (`VerificadorTexto`)

Java puro, sin red. Extrae del guion:

- Números con dígitos, con o sin `$`, puntos de miles y coma decimal; `%` y «por ciento»; escalas «mil», «millones», «mil millones», «billones», «M»; «pesos». También pegados a letras: «V24» cuenta como 24.
- Números en palabras de «cero» a «noventa y nueve» y «cien», con escala («doce millones»). «Un» y «una» no cuentan: son artículos.
- NIT («NIT 900.123.456-7», «900123456-7») y fechas («10 de agosto de 2026», «10/08/2026», «2026-08-10»).

Cada cifra pasa a una forma canónica (1.234 millones = 1234000000) y se busca en las cifras de los hechos: sus números y lo que el mismo extractor encuentra en sus textos. Las claves del JSON no cuentan.

**Regla estricta, sin tolerancia de redondeo**: «35 %» pasa solo si los hechos dicen 35. Por eso los hechos traen ya la forma redondeada para decir en voz alta (`valor_texto: "2.346 millones de pesos"`, `porcentaje_directa: 35`). La unidad no se compara: un 35 en los hechos deja pasar «35 contratos». Separadores: punto seguido de grupos de tres = miles; un punto en otra posición = decimal («2.5»). Una fecha sin año pasa si algún hecho tiene ese día y mes; el año de una fecha de los hechos vale como número suelto.

## Huella y cadena

`huella = sha256(guion + "\n" + hechosJson)`. Se sella una vez por huella con `rendicion de cuentas | Pereira, Risaralda | huella … | estado …` (la misma marca de estado que los demás bloques). El pie hablado y escrito dice los primeros 8 caracteres; la respuesta trae la huella completa y `hechosJson` para recalcularla.

## Voz

- **ElevenLabs** (`POST /v1/text-to-speech/{voz}`, `mp3_44100_128`, modelo `eleven_multilingual_v2`) si `RENDICION_ELEVENLABS=true` (por defecto, el valor de `LLAMADAS_ELEVENLABS`), `ELEVENLABS_API_KEY` y `RENDICION_ELEVENLABS_VOZ`. Solo sale el texto ya verificado.
- Si no, o si ElevenLabs falla: `audio: null` y la web lee `texto` con `speechSynthesis` del navegador (voz en español si hay). Telegram manda solo el texto.

## Variables

| Variable | Para qué |
|---|---|
| `DEEPINFRA_API_KEY` | Guion con IA. Vacío = plantilla |
| `RENDICION_MAXIMO_RECHAZOS` | Frases descartadas antes de pasar a la plantilla (2) |
| `RENDICION_ELEVENLABS` | Prende la voz de ElevenLabs. Por defecto, `LLAMADAS_ELEVENLABS` |
| `ELEVENLABS_API_KEY` | La misma de las llamadas; necesita permiso de texto a voz |
| `RENDICION_ELEVENLABS_VOZ` | Voice ID. Vacío = voz del navegador |
| `RENDICION_ELEVENLABS_MODELO` | Por defecto `eleven_multilingual_v2` |
