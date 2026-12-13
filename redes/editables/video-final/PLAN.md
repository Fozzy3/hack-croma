# Plan de edición: KUPO, «Sigue el rastro»

Encargo para el agente que edita el video. Las tomas ya están grabadas: sobran, traen ruido y hay que recortarlas. Este plan va en orden; termina cada fase antes de pasar a la siguiente.

## 1. Qué entregas

| Archivo | Qué es |
|---|---|
| `redes/entregables/video-final/kupo-sigue-el-rastro.mp4` | Video principal. 1920 × 1080, 30 fps, H.264, AAC 48 kHz, **máximo 2:00** |
| `redes/entregables/video-final/kupo-sigue-el-rastro.srt` | Subtítulos aparte. También van quemados en el video |
| `redes/entregables/video-final/kupo-sigue-el-rastro-90s.mp4` | Corte de 90 segundos, solo si el principal ya está aprobado |
| `redes/editables/video-final/montaje.json` | Lista de cortes con la que se rehace el video |
| `redes/editables/video-final/INFORME.md` | Tomas usadas, lo que faltó, lo que se sustituyó y las revisiones de la fase 9 |

**Hora límite.** Hay dos cierres anotados: 9:50 a. m., que ya pasó, y 1:00 p. m. del domingo 13 de diciembre de 2026, que es el de la página oficial. Trabaja con la 1:00 p. m. y ten el video listo a las 12:15. Mira la hora al terminar cada fase.

| Fase | Tiempo máximo |
|---|---|
| 0 a 2. Recibir, medir, transcribir | 25 min |
| 3. Escoger tomas | 15 min |
| 4. Limpiar audio | 20 min |
| 5 y 6. Imagen y capturas de KUPO | 25 min |
| 7 y 8. Borrador, revisión y final | 30 min |
| 9. Comprobar y entregar | 10 min |

Si a las 11:45 no hay borrador completo, aplica el plan de emergencia de la sección 13.

### Las tres versiones que se muestran

| Versión | Qué es | Dónde |
|---|---|---|
| **1. Editable** | Primer armado completo: voz en orden, tomas elegidas y `montaje.json`. Sin color ni música | `redes/entregables/video-final/borradores/v1-editable.mp4` |
| **2. Modificación** | Con los cambios pedidos, audio limpio, capturas, rótulos, subtítulos y música | `redes/entregables/video-final/borradores/v2-modificacion.mp4` |
| **3. Final** | Aprobada y comprobada con la fase 9 | `redes/entregables/video-final/kupo-sigue-el-rastro.mp4` |

Los borradores van en 720p y pesan menos de 25 MB. Cada versión se avisa en el issue del video con el commit y lo que cambió. Mejorar tomas con Gemini es opcional y va **después** de tener una versión final completa: sin cambiar caras, voces ni lo que la persona dijo, y con permiso de quien aparece.

## 2. Reglas que no se negocian

1. **El guion no se cambia.** Las 18 frases del anexo A van literales: no se reescriben, no se resumen y no se les cortan palabras. Se pueden quitar silencios, respiraciones, muletillas y repeticiones.
2. **Los archivos originales no se tocan.** Se copian a `crudo/` y todo lo demás se hace sobre copias en `trabajo/`.
3. **No inventes voz.** No clones la voz de nadie ni completes palabras con IA. Si falta una frase, sigue la sección 12.
4. **No inventes resultados.** Toda pantalla de KUPO sale de la demo real.
5. **No publiques.** Ni en LinkedIn, ni en X, ni en YouTube. Lo hace el equipo.
6. **No subas las tomas crudas** a git ni a servicios externos: pueden traer personas, voces y ubicación GPS.
7. **No toques otros archivos del repositorio.** Otra sesión está editando `apps/`. Trabaja solo en `redes/editables/video-final/` y `redes/entregables/video-final/`.
8. **Haz commit y push de cada versión** para que la otra parte la vea. En español, formato conventional commits, sin atribución a IA, agregando únicamente tus carpetas. Nunca `git add -A` ni `--force`.
9. **No hagas preguntas menores.** Decide lo más simple, anótalo en `INFORME.md` y sigue. Pregunta solo si falta una toma que no se puede reemplazar.

### Lo que el video no puede decir ni sugerir

- «Blockchain». La auditoría es una cadena de huellas dentro de la base de datos.
- Que los contratos retenidos son fraude. Una alerta pide revisión humana.
- Que la llamada se hizo por la red telefónica. La de la demo suena en la misma aplicación.
- Que la DIAN respondió en vivo. En la demo es simulada.
- Que todas las conexiones externas funcionan en producción. Telegram, ElevenLabs y la DIAN por Croma están programados, pero no probados en condiciones reales.
- Que KUPO presenta el reclamo o reemplaza a un abogado. La persona decide.

### Textos obligatorios en pantalla

| Texto | Cuándo | Archivo en `redes/editables/video-final/insumos/rotulos/` |
|---|---|---|
| Empresas y datos ficticios | Siempre que se vea la demo | `aviso-ficticios.png` |
| SECOP II, consulta del 12 de diciembre de 2026 | Con las cifras 1.215 y 89 % | `aviso-secop.png` |
| Llamada simulada | Toda la llamada de la escena 06 | `aviso-llamada.png` |
| Verificación DIAN simulada | Solo si se ve una factura validada por la DIAN | `docs/video/rotulos/aviso-dian.png` |
| Complementa a SECOP, no lo reemplaza | Cierre | `cierre.png` |

Abre cada PNG antes de usarlo. Si trae un lema que no está en el guion, haz uno nuevo.

## 3. Lo que ya existe

| Qué | Dónde |
|---|---|
| Guion definitivo completo | Anexo A de este documento |
| Hoja con la que se grabó, por lugares | `redes/editables/rodaje/hoja-de-rodaje.pdf` |
| **Capturas 4K de KUPO, rótulos y animación de la escena 09, ya hechos** | `redes/editables/video-final/insumos/`. Empieza por su `LEEME.md` |
| 22 capturas de la aplicación | `docs/video/pantallas/*.webp`. Son de ayer: revisa que coincidan con la aplicación de hoy |
| Clips del Claustro, sin personas | `redes/editables/material/videos/1080p/` |
| Video de respaldo con voz, 88 s | `redes/entregables/plan-b/video/kupo-plan-b-con-voz.mp4` |
| Textos para publicar | `redes/entregables/textos/publicaciones.md` |
| Montador | `redes/editables/video-final/montar.py` |

**Colores:** tinta `#0E0E0E`, papel `#F5F5F2`, rojo `#B3321F`, azul `#1F3A6B`, ocre `#E0B35A`. **Letra:** IBM Plex Sans.

### Estado de las herramientas en este computador

- `ffmpeg` 8.1.2 **no trae** `drawtext`, `subtitles` ni `zscale`. Todo texto se pone como PNG.
- La cadena de limpieza de voz de la fase 4 **está probada** con una voz a la que se le agregó ruido: el fondo bajó unos 18 dB respecto a la voz. **No está probada con las tomas reales.**
- `montar.py` **está probado** con clips del Claustro, una captura, voz, ambiente, música, rótulo y subtítulos: sale a −14 LUFS y, con 40 cortes, con todos los cuadros en su lugar. **No está probado con las tomas reales.**
- `whisper.cpp` está en `~/Documents/repos/lumak-manicita-social/herramientas/whisper/` en el equipo de Fozzy3. En el Mac de Juferoga, el modelo está en `~/.cache/whisper-models/`. El comando de la fase 2 está probado con una frase: dio el tiempo de cada palabra.
- El comando `eza` se queda colgado en algunas carpetas. Usa `command ls`.
- A `ffmpeg` pásale siempre `-nostdin`.

## 4. Fase 0: recibir las tomas

1. Pide o localiza la carpeta con las tomas. **No están en este computador** (se buscó a las 10:11 a. m.).
2. Deben llegar como archivo original: por cable, Drive o enviadas como «documento». WhatsApp normal baja la calidad del video y del audio.
3. Cópialas así:

```sh
cd redes/editables/video-final
mkdir -p crudo trabajo/{voz,amb,hojas,texto,capturas}
cp -n /ruta/de/las/tomas/* crudo/
(cd crudo && sha256sum *) > trabajo/originales.sha256
```

`crudo/` y `trabajo/` ya están en el `.gitignore` de la carpeta.

**Listo cuando:** el número de archivos y los tamaños coinciden con el origen.

## 5. Fase 1: medir cada toma

```sh
for f in crudo/*; do
  echo "== $f"
  ffprobe -v error -show_entries format=duration \
    -show_entries stream=codec_type,codec_name,width,height,avg_frame_rate,color_transfer,sample_rate,channels \
    -show_entries stream_side_data=rotation -of compact "$f"
done > trabajo/inventario.txt

# Una hoja por video: un cuadro cada 2 segundos
for f in crudo/*.{mp4,MP4,mov,MOV}; do
  [ -e "$f" ] || continue
  ffmpeg -nostdin -v error -y -i "$f" -vf "fps=1/2,scale=384:-1,tile=5x6" -frames:v 1 "trabajo/hojas/$(basename "$f").png"
done
```

Mira **todas** las hojas. Para cada archivo anota en `trabajo/tomas.csv`:

`archivo, duración, escena, lugar, tipo (a cámara / recurso / voz en off / ambiente), encuadre, problemas, nota de 1 a 5`

Revisa en especial:

- **Vertical u horizontal.** Si una toma es vertical, se recorta a 16:9 solo si la cara o la acción caben bien. Nunca la estires.
- **HDR.** Si `color_transfer` es `arib-std-b67` o `smpte2084`, los colores saldrán lavados. Este `ffmpeg` no lo convierte, porque le falta `zscale`. Conviértela a SDR con otro `ffmpeg` que lo tenga, HandBrake o el celular, y compara un cuadro antes de seguir.
- **Cuadros por segundo variables.** Es normal en celulares. El montador lo pasa todo a 30.
- **Personas ajenas** reconocibles, documentos con datos personales, notificaciones en el celular, logos de campañas o escudos: esa parte no se usa, o se recorta el encuadre.

## 6. Fase 2: transcribir y encontrar las frases

```sh
W=~/Documents/repos/lumak-manicita-social/herramientas/whisper
for f in crudo/*; do
  b=$(basename "$f")
  ffmpeg -nostdin -v error -y -i "$f" -vn -ar 16000 -ac 1 "trabajo/texto/$b.wav" || continue
  "$W/whisper.cpp/build/bin/whisper-cli" -m "$W/ggml-small.bin" -l es -ml 1 -sow -osrt \
    --prompt "KUPO, SECOP, contratos, presupuesto, ciudadanía" -of "trabajo/texto/$b" "trabajo/texto/$b.wav"
done
```

Las opciones `-ml 1 -sow` dan el tiempo de cada palabra. Si el modelo pequeño se equivoca mucho, usa `ggml-large-v3-turbo.bin` (1,6 GB), de `huggingface.co/ggerganov/whisper.cpp`.

1. Busca cada una de las 18 frases en las transcripciones.
2. Whisper escribe «cupo» por «KUPO» y puede poner los números en letras: eso no es un error de la toma.
3. **Escucha el audio** antes de dar una frase por buena. La transcripción corrige errores que la persona sí cometió.
4. Crea `trabajo/frases.csv`: `escena, frase, archivo, desde, hasta, ¿literal?, ruido (1-5), actuación (1-5), elegida`.

**Listo cuando:** cada frase tiene al menos una toma, o está anotada como faltante.

## 7. Fase 3: escoger la mejor toma

Orden de prioridad:

1. Dice la frase **completa y literal**.
2. Se entiende, sin saturar ni chocar con otra voz.
3. Suena natural, sin leer ni declamar.
4. Está enfocada, estable y bien expuesta.
5. Coincide en ropa, luz y posición con las escenas vecinas.

- Si la mejor imagen y el mejor audio están en tomas distintas, usa el audio bueno **con un plano de recurso encima**. No lo pegues sobre unos labios que no coinciden.
- Puedes unir dos tomas de una misma frase si el corte cae en una pausa y queda cubierto con otro plano.
- Guarda una segunda opción por frase en `frases.csv`.

### Cómo recortar

- Deja **0,15 s** antes de la primera palabra y **0,25 s** después de la última.
- Nunca cortes en mitad de una respiración: quítala entera o déjala entera.
- Aplica fundidos de **10 ms** en cada corte de audio para que no suenen chasquidos.
- Quita claquetas, «acción», «otra vez», risas y pasos hacia la cámara.
- En planos sin voz usa de **2 a 4 s**, desde que la acción ya empezó hasta antes de que termine.

## 8. Fase 4: mejorar el audio

Trabaja frase por frase, no sobre el archivo completo.

### 8.1 Recortar la frase elegida

```sh
# desde = inicio de la primera palabra − 0.15   dura = (fin − inicio) + 0.40
ffmpeg -nostdin -v error -y -ss DESDE -t DURA -i crudo/TOMA.mov -vn -ar 48000 -ac 1 trabajo/voz/01-crudo.wav
```

### 8.2 Limpiar (cadena probada)

```sh
# Modelo de ruido: solo se descarga una vez (puede que ya esté en trabajo/sh.rnnn)
[ -e trabajo/sh.rnnn ] || curl -sL -o trabajo/sh.rnnn \
  https://raw.githubusercontent.com/GregorR/rnnoise-models/master/somnolent-hogwash-2018-09-01/sh.rnnn

ffmpeg -nostdin -v error -y -i trabajo/voz/01-crudo.wav -af "\
highpass=f=80,\
arnndn=m=trabajo/sh.rnnn:mix=0.85,\
afftdn=nr=8:nf=-45,\
equalizer=f=300:t=q:w=1.2:g=-2,\
equalizer=f=3500:t=q:w=1:g=2,\
deesser=i=0.3,\
acompressor=threshold=-20dB:ratio=3:attack=8:release=120:makeup=2,\
loudnorm=I=-16:TP=-2:LRA=7" -ar 48000 -ac 1 trabajo/voz/01-limpio.wav
```

| Paso | Para qué |
|---|---|
| `highpass` | Quita golpes, viento y zumbido grave |
| `arnndn` | Quita ruido de fondo. `mix=0.85` deja un poco, para que no suene artificial |
| `afftdn` | Quita el siseo que queda |
| `equalizer` 300 Hz y 3,5 kHz | Menos voz encajonada, más claridad |
| `deesser` | Suaviza las eses |
| `acompressor` y `loudnorm` | Empareja el volumen entre tomas |

### 8.3 Ajustar según lo que oigas

| Problema | Qué cambiar |
|---|---|
| La voz suena metálica o bajo el agua | `mix=0.6` y quita `afftdn` |
| Queda ruido constante | `afftdn=nr=14` |
| Zumbido eléctrico | Agrega `equalizer=f=60:t=q:w=8:g=-20,equalizer=f=120:t=q:w=8:g=-15` al comienzo |
| Viento | `highpass=f=130` |
| Mucho eco del claustro | Estos filtros no lo quitan. Prueba DeepFilterNet (`github.com/Rikorose/DeepFilterNet`, v0.5.6); si no mejora, usa otra toma o la voz en off |
| Voz saturada o recortada | No se recupera. Usa otra toma |
| Golpes o clics | Agrega `adeclick` al comienzo |

Escucha el antes y el después de **cada** frase, con audífonos. Si la limpieza quita consonantes, es peor que el ruido: bájala.

### 8.4 Que todas las frases suenen iguales

Las de cámara y las de voz en off vienen de lugares distintos. Para unirlas:

- Pon **sonido ambiente** del claustro, muy bajo (`vol` entre 0,08 y 0,15), debajo de las frases grabadas allí.
- Si una voz en off suena muy seca al lado de las otras, agrégale un eco mínimo: `aecho=0.8:0.7:25:0.08`.
- Compara las frases vecinas una detrás de otra y corrige con `vol`, de a 0,1.

### 8.5 Audio grabado aparte

Si hubo micrófono o segundo celular, alinéalo con la palmada o con una consonante fuerte. Comprueba el principio y el final de la toma: si se separan más de 40 ms, corta la toma en dos y alinea cada parte.

**Listo cuando:** existen los archivos de las 18 frases y suenan parejos de corrido.

## 9. Fase 5: imagen

1. **Encuadre:** todo a 1920 × 1080. Si la toma es 4K puedes acercar hasta 1,5 veces sin perder calidad; si es 1080p, no pases de 1,1.
2. **Color:** corrige primero exposición y blancos, y luego empareja las escenas. Tono sobrio, sin filtros. Punto de partida, en el campo `color`: `eq=brightness=0.02:contrast=1.05:saturation=0.95`. Para una toma azulada: `colorbalance=rm=0.04:bm=-0.04`.
3. **Temblor:** prefiere otro tramo. Este `ffmpeg` no trae `vidstab`.
4. **Transiciones:** cortes directos, sobre una acción: un paso, una página, un escalón, un clic. Sin efectos de glitch.
5. **Continuidad:** la persona no puede caminar a la izquierda en un plano y a la derecha en el siguiente sin un plano intermedio.

## 10. Fase 6: capturas de KUPO

Captúralas hoy, de la aplicación real: `https://kupo.lumak.co/demo`.

- Navegador en 1920 × 1080, con escala 2 para poder acercar sin perder nitidez. Sin marcadores, pestañas ni notificaciones.
- Abre `/demo` primero: deja la sesión de prueba. Para que no salgan las guías de bienvenida, define `localStorage['hack-primeros-pasos']='1'` y `sessionStorage['hack-tour-ofrecido']='1'`. Compruébalo, porque otra sesión está editando ese código.
- La demo se reinicia con cada despliegue. Haz las capturas de una escena seguidas.
- Es más seguro capturar el antes y el después de cada acción como imágenes y cortar entre ellas que grabar la pantalla.

| Escena | Ruta | Qué se debe ver |
|---|---|---|
| 02 | `/contrafactual` | Contratos reales de SECOP II |
| 03 | `/inicio` | Logo y primera pantalla |
| 04 | `/cupo` | Tope, asignado y disponible; se pide de más y aparece el bloqueo; cambia el total y cambia el tope |
| 05 | `/ataca` | Los cinco intentos con su resultado, $178,5 millones en juego y $0 girados |
| 06 | `/contratos` | Contrato, factura y recibido; el «no» de la familia; el pago frenado |
| 07 | `/ciudadania` | Las alternativas, el borrador y el seguimiento |
| 08 | `/cadena` | La cadena de movimientos y su verificación |

**Comprueba la cifra.** Los cinco intentos valen $22 M, $33 M, $27,5 M, $48 M y $48 M: suman $178,5 M. Si la pantalla muestra otra cosa, detente y avisa: la frase del guion tiene que coincidir con lo que se ve.

### Animación de la escena 09

Cinco a siete segundos, con cuatro pasos: entran Web, extensión de Chrome, Telegram y MCP; se unen en «Un solo motor de reglas»; este se conecta con la base de datos; aparecen las fuentes abiertas y los servicios externos. Marca con línea punteada y la palabra «programada» lo que no está probado: Telegram, DIAN por Croma y ElevenLabs. Si no alcanza el tiempo, graba la sección «Cómo está hecho» de `https://kupo.lumak.co`, que ya está animada.

## 11. Fase 7: montaje, escena por escena

Coloca **primero la voz**, después la imagen. Los tiempos son los del guion: puedes mover los cortes internos, no el límite de 2:00.

| Escena | Tiempo | Voz | Imagen, en orden | En pantalla |
|---|---|---|---|---|
| 01 Una pregunta | 0:00–0:12 | Off. Empieza en 0:01,5; antes, solo ambiente | Persona de espaldas por el pasillo (4 s) → manos con el papel (3 s) → se detiene y mira (5 s) | Nada |
| 02 Primeras pistas | 0:12–0:25 | Primera frase a cámara; segunda en off | Salón, a cámara (7 s) → captura de contratos (3 s) → escaleras o pintura (3 s) | **1.215** al decirlo, **89 %** al decirlo, aviso de SECOP |
| 03 La herramienta | 0:25–0:34 | A cámara | Patio, a cámara (5 s) → inicio de KUPO (4 s), con la voz encima | Logo KUPO al nombrarlo; aviso de datos ficticios |
| 04 Sigamos el dinero | 0:34–0:49 | Off | Escaleras (3 s) → presupuesto (3 s) → se pide de más (2 s) → **bloqueo justo en «KUPO lo bloquea»** (3 s) → cambia el tope (4 s) | Aviso de datos ficticios |
| 05 Algo no cuadra | 0:49–1:05 | Off | Manos en el portátil (2 s) → cinco intentos, 1,5 s cada uno (7,5 s) → resultado (6,5 s) | «Cinco intentos»; **$178,5 M** y luego **$0**; aviso |
| 06 La pieza que faltaba | 1:05–1:25 | Asistente, familia y luego off | Celular (3 s) → rostro escuchando (3 s) → «No» (2 s) → **silencio de 1 a 1,5 s** → documento en regla (4 s) → pago frenado (6 s) | «Llamada simulada»; aviso |
| 07 La siguiente pista | 1:25–1:40 | Primera frase a cámara; segunda en off | Patio, caminando a cámara (5 s) → alternativas (3 s) → borrador (3 s) → seguimiento (4 s) | Aviso |
| 08 Sin borrar el rastro | 1:40–1:49 | Off | Persona ante la pintura (3 s) → cadena de auditoría (4 s) → detalle de la huella (2 s) | Aviso |
| 09 La solución | 1:49–1:54 | A cámara | Persona a cámara (2 s) → animación de conexiones (3 s) | Nombres de las conexiones |
| 10 Cierre | 1:54–2:00 | Off | Persona se aleja por el pasillo (3 s) → logo (3 s) | **KUPO**, **kupo.lumak.co** y «Complementa a SECOP, no lo reemplaza» |

Si una frase no cabe en su tiempo: primero quita silencios; luego recorta planos sin voz de esa escena; después toma segundos de la vecina. Como último recurso, acelera la voz hasta 1,05 (`atempo=1.05`). Nunca quites palabras.

### Música

- Instrumental, sobria, de pulso constante. Sin percusión épica.
- De uso libre, por ejemplo de la Biblioteca de audio de YouTube. Anota nombre, autor y licencia en `INFORME.md`.
- Entra poco a poco en la escena 01, **calla por completo durante la llamada** y vuelve en la escena 07.
- `montar.py` baja la música cuando hay voz, pero no hace ese silencio: prepara antes el archivo de música con la pausa de 1:05 a 1:25.

### Subtítulos

- Quemados y en `.srt`. Literales, iguales al guion.
- Máximo dos renglones, de 1 a 4 segundos cada uno. Se parten por sentido, no a mitad de una idea.
- No pueden tapar la cara ni quedar encima de un aviso obligatorio. Si chocan, sube el aviso.

### Cómo usar el montador

El formato de `montaje.json` está explicado al comienzo de `montar.py`.

```sh
python3 montar.py montaje.json trabajo/borrador.mp4 --borrador      # rápido, para revisar
mkdir -p ../../entregables/video-final
python3 montar.py montaje.json ../../entregables/video-final/kupo-sigue-el-rastro.mp4
```

Falla con un mensaje si hay huecos entre clips, si un clip es más corto que lo pedido o si un subtítulo no cabe. Deja el volumen final en −14 LUFS y borra los metadatos, incluida la ubicación.

## 12. Si falta algo

| Falta | Qué hacer, en orden |
|---|---|
| Una frase a cámara | 1. Otra toma de la misma frase. 2. Su audio con planos de recurso. 3. Pedir que la graben como nota de voz en un cuarto callado |
| Una frase en off | 1. El audio de una toma a cámara donde se haya dicho. 2. Pedir la nota de voz |
| La voz de la familia o del asistente | 1. El audio de la demo. 2. Pedir que otra persona del equipo la grabe. Siempre con «Llamada simulada» |
| Un plano del Claustro | Los clips de `redes/editables/material/videos/1080p/` |
| Un plano de manos o documentos | Una captura de KUPO de esa escena |
| Una escena completa | Capturas de KUPO con la voz encima, y anotarlo en el informe |

Pide **todo lo que falte en un solo mensaje**, con la frase exacta que deben grabar.

## 13. Plan de emergencia

1. **11:45 sin borrador:** deja solo frases a cámara, voz en off y capturas. Sin animación, sin corrección fina de color y sin corte de 90 segundos.
2. **12:15 sin video final:** avisa al equipo y propón entregar `redes/entregables/plan-b/video/kupo-plan-b-con-voz.mp4`, que está listo y dura 88 s.

### Corte de 90 segundos

Nuestras notas dicen que el reto pide de 1 a 1,5 minutos y que la página acepta hasta 2. Por eso conviene este corte. Quita completas las escenas 04, 08 y 09 (29 s) y aprieta pausas. No partas frases. Conserva 01, 02, 03, 05, 06, 07 y 10.

## 14. Fase 9: comprobar antes de entregar

```sh
F=../../entregables/video-final/kupo-sigue-el-rastro.mp4
ffprobe -v error -show_entries format=duration,size -show_entries stream=codec_name,width,height,avg_frame_rate,sample_rate -of compact "$F"
ffmpeg -nostdin -hide_banner -i "$F" -af ebur128=peak=true -f null - 2>&1 | tail -14      # volumen: cerca de −14 LUFS, pico bajo −1 dB
ffmpeg -nostdin -hide_banner -i "$F" -vf "blackdetect=d=0.3,freezedetect=d=5" -an -f null - 2>&1 | grep -E "black_start|freeze_start"
ffmpeg -nostdin -v error -y -i "$F" -vf "fps=1/2,scale=384:-1,tile=8x8" -frames:v 1 trabajo/final.png
```

- [ ] Dura 2:00 o menos y abre en un celular.
- [ ] Transcribí el video final y las 18 frases están completas y literales.
- [ ] Lo vi entero una vez con audífonos, una vez por el parlante del celular y una vez sin sonido.
- [ ] Labios y voz coinciden en las escenas 02, 03, 07 y 09.
- [ ] No hay saltos de volumen, chasquidos ni palabras cortadas.
- [ ] Todos los avisos obligatorios salen y se leen en un celular.
- [ ] Las cifras dicen 1.215, 89 %, $178,5 millones y $0.
- [ ] No aparecen datos personales, terceros reconocibles ni notificaciones.
- [ ] No hay cuadros negros ni congelados que no sean intencionales.
- [ ] El archivo pesa menos de 100 MB, que es el límite de GitHub.
- [ ] Los originales siguen intactos: `(cd crudo && sha256sum -c ../trabajo/originales.sha256)`.

No digas que está terminado si no lo viste completo. Si algo no se comprobó, escríbelo.

## 15. Qué le informas al equipo

Máximo diez líneas: ruta del video, duración, qué tomas faltaron y con qué se reemplazaron, qué no pudiste arreglar del audio y en qué segundo está, licencia de la música y qué deben revisar antes de publicar.

Para publicar usan `redes/entregables/textos/publicaciones.md`, etiquetando a Croma y Colombia Tech.

# Anexo A. Guion y guía de rodaje definitivos, completos

Copia íntegra de `KUPO_Guia_Completa_Rodaje_Sigue_el_Rastro.docx`. Manda sobre el plan si algo no coincide.

**KUPO**

SIGUE EL RASTRO

Guion audiovisual y plan de rodaje

**Video de presentación · Duración objetivo: 2:00**

Locación principal\
Claustro de la Universidad del Rosario · Bogotá

## 1. Objetivo creativo

Contar KUPO como una investigación: alguien encuentra una pregunta, sigue las pistas, prueba una herramienta y descubre cómo se puede detener un pago cuando algo no cuadra. El Claustro aporta historia, profundidad y carácter. La tecnología aparece como la respuesta contemporánea.

La referencia combina el ritmo directo y ligeramente irónico de un video explicativo como Dollar Shave Club con una atmósfera de investigación visual inspirada en El código Da Vinci. La intención no es hacer un tráiler ni un video institucional solemne.

### Reglas de tono

- Misterio sobrio: intriga por medio de encuadres, silencios, documentos y recorridos; no usar efectos dramáticos exagerados.

- La persona es el hilo conductor, no un presentador que habla a cámara durante dos minutos.

- Alternar voz en off, intervenciones breves a cámara, planos de manos, recorridos por el claustro y capturas reales de KUPO.

- Mantener las frases del guion aprobado exactamente como están. Este documento no las reescribe.

- La interfaz debe demostrar acciones reales. Evitar pantallas genéricas que no correspondan a la plataforma.

## 2. Lenguaje visual del Claustro

| **Espacio** | **Qué comunica** | **Cómo grabar a la persona** | **Uso recomendado** |
|----|----|----|----|
| Patio central | Escala, contexto institucional, pausa. | Plano general caminando; detenerse y mirar a cámara; plano medio con arquitectura detrás. | Apertura, presentación de KUPO, ciudadanía y cierre. |
| Escaleras antiguas | Transición, avance, búsqueda de una pista. | Cámara acompaña desde abajo o desde arriba; pasos, manos en baranda, plano de espalda. | Cifras, cambios de capítulo y paso de problema a solución. |
| Pasillos | Investigación, continuidad, profundidad. | Travelling lento de frente o detrás; perfil caminando; detenerse junto a una puerta o pintura. | Hilo conductor durante todo el video. |
| Pinturas antiguas | Memoria, autoridad, historia. | Plano de la persona observando la pintura; corte a detalle de ojos/manos y luego a documento o interfaz. | Pistas, contradicciones, auditoría. |
| Estatua | Símbolo, observación, escala. | Plano detalle de la estatua y contraplano de la persona mirándola; no posar como foto turística. | Apertura o transición visual breve. |
| Salón con fondos institucionales | Decisión pública y responsabilidad. | Plano fijo, encuadre limpio, persona ligeramente fuera del centro. | Cifras, controles, decisión humana. |

Fondos políticos o institucionales: se pueden usar para contextualizar la gestión pública, pero evita banderas partidistas, propaganda electoral, logotipos de campañas o encuadres que parezcan respaldar a una persona o corriente política. Si aparece un símbolo reconocible, revisa el plano antes de grabar.

### Composición y movimiento

- Priorizar profundidad: usar puertas, arcos, columnas y pasillos para crear capas entre cámara, persona y fondo.

- No grabar todo frontal. Alternar frente, perfil, espalda, manos y planos detalle.

- Movimientos lentos y controlados. Evitar paneos rápidos y zoom digital.

- Dejar aire en el encuadre para insertar cifras, rótulos o elementos gráficos.

- Grabar cada intervención completa al menos dos veces: una toma natural y otra más contenida.

## 3. Guion aprobado — conservar literalmente

Título: KUPO — SIGUE EL RASTRO

### 01. UNA PREGUNTA \| 0:00–0:12

> Voz: «Hay algo curioso en las emergencias: el dinero puede estar perfectamente justificado en los documentos... y aun así no llegar a quienes lo necesitan».

### 02. LAS PRIMERAS PISTAS \| 0:12–0:25

> Voz: «Después del sismo se firmaron 1.215 contratos. El 89 % del valor se contrató sin concurso».\
> «Y cuando hay tanto dinero en movimiento, una pregunta resulta inevitable: ¿cómo seguimos su rastro?»

### 03. LA HERRAMIENTA \| 0:25–0:34

> Voz: «Creamos KUPO para responder esa pregunta. Una plataforma que permite controlar los recursos antes de contratar y antes de pagar».

### 04. SIGAMOS EL DINERO \| 0:34–0:49

> Voz: «Empecemos por el presupuesto. ¿Qué pasa si alguien intenta comprometer más dinero del disponible? KUPO lo bloquea».\
> «¿Y si los recursos cambian? El presupuesto se actualiza».

### 05. ALGO NO CUADRA \| 0:49–1:05

> Voz: «Después vienen las pruebas. Cinco formas de intentar desviar los recursos».\
> «Cinco intentos detectados».\
> «178 millones y medio en juego. Cero pesos girados».

### 06. LA PIEZA QUE FALTABA \| 1:05–1:25

> Asistente: «¿Usted recibió la ayuda?»\
> Familia: «No. No me ha llegado nada».\
> Voz: «Entonces aparece una contradicción. Los documentos dicen que la entrega se hizo. La familia dice que nunca recibió nada».\
> «El pago se detiene. Una persona debe revisar y decidir».

### 07. LA SIGUIENTE PISTA \| 1:25–1:40

> Voz: «Pero la investigación no termina ahí. La ciudadanía también puede actuar».\
> «KUPO explica las alternativas, prepara un borrador y permite hacer seguimiento al caso. La decisión siempre es de la persona».

### 08. SIN BORRAR EL RASTRO \| 1:40–1:49

> Voz: «Y si alguien intenta alterar la información, queda registrado. Cada movimiento deja una huella».

### 09. LA SOLUCIÓN \| 1:49–1:54

> Voz: «Software libre. Código documentado. Una solución que ya funciona».

### 10. CIERRE \| 1:54–2:00

> Voz: «Porque seguir el dinero no debería ser un misterio».\
> Logo KUPO — kupo.lumak.co

## 4. Storyboard y plan de grabación por escena

<table>
<colgroup>
<col style="width: 20%" />
<col style="width: 20%" />
<col style="width: 20%" />
<col style="width: 20%" />
<col style="width: 20%" />
</colgroup>
<thead>
<tr>
<th><strong>Tiempo / bloque</strong></th>
<th><strong>Lugar</strong></th>
<th><strong>Acción de la persona</strong></th>
<th><strong>Montaje / pantalla</strong></th>
<th><strong>Planos que no deben faltar</strong></th>
</tr>
</thead>
<tbody>
<tr>
<td>01 · 0:00–0:12<br />
Una pregunta</td>
<td>Pasillo o patio, con arquitectura en profundidad.</td>
<td>Persona camina de espaldas. Se detiene. Mira un documento o una pantalla pequeña; no habla directamente a cámara. Insertos: manos, papel, detalle de pintura.</td>
<td>Voz en off. Abrir con 1–2 segundos de ambiente antes de la frase. Música contenida.</td>
<td>Planos generales del claustro; pasos; mano pasando una página; detalle de documento sin datos personales.</td>
</tr>
<tr>
<td>02 · 0:12–0:25<br />
Primeras pistas</td>
<td>Salón con pintura antigua o fondo institucional neutro. Escaleras para transición.</td>
<td>Persona quieta, en plano medio, mirando a cámara al decir la primera cifra si se decide hacerla en directo; alternativa: voz en off y persona cruzando el encuadre.</td>
<td>Insertar cifras 1.215 y 89 % como rótulos limpios. No llenar la pantalla de texto.</td>
<td>Toma de la persona; plano de la pintura; escalones; contratos/datos en pantalla.</td>
</tr>
<tr>
<td>03 · 0:25–0:34<br />
La herramienta</td>
<td>Pasillo amplio o patio, fondo arquitectónico reconocible.</td>
<td>Persona se detiene y mira a cámara por primera vez de forma clara. Presenta KUPO con calma. Después corte a pantalla de inicio.</td>
<td>La frase se mantiene tal cual. Mostrar el logo y luego la interfaz real.</td>
<td>Plano medio directo a cámara; pantalla de inicio; navegación breve.</td>
</tr>
<tr>
<td>04 · 0:34–0:49<br />
Sigamos el dinero</td>
<td>Escaleras y mesa/salón para los insertos de pantalla.</td>
<td>Persona sube o baja las escaleras mientras la voz continúa. No necesita hablar en cámara.</td>
<td>Demo: presupuesto por rubro, intento de exceder el cupo y actualización de recursos. Mostrar el bloqueo y el nuevo cálculo.</td>
<td>Grabación de pantalla limpia; manos usando portátil; plano de escalera con persona.</td>
</tr>
<tr>
<td>05 · 0:49–1:05<br />
Algo no cuadra</td>
<td>Pasillo oscuro o salón con mesa y documentos; también funciona solo con interfaz.</td>
<td>No es necesario mostrar a la persona. Si aparece, que sea observando una pantalla o revisando una hoja.</td>
<td>Mostrar las cinco pruebas de fraude. Después, cifra de $178,5 millones y $0 girados, según el guion aprobado. La visual debe corresponder a la prueba real que se muestra.</td>
<td>Captura de Poner a prueba; resultados; rótulo de monto; detalle de manos/documentos.</td>
</tr>
<tr>
<td>06 · 1:05–1:25<br />
La pieza que faltaba</td>
<td>Salón tranquilo o rincón de pasillo sin tránsito. Fondo sobrio.</td>
<td>Grabar manos sosteniendo el celular, rostro escuchando y reacción contenida. La voz de familia puede ser audio de la demo o recreación claramente tratada como dramatización.</td>
<td>Mostrar contrato/factura/recibido y luego la respuesta de la familia. El pago cambia a detenido/en revisión. La decisión queda en manos humanas.</td>
<td>Primeros planos de celular; interfaz del contrato; estado del pago; plano de reacción.</td>
</tr>
<tr>
<td>07 · 1:25–1:40<br />
La siguiente pista</td>
<td>Patio central y pasillo.</td>
<td>Persona camina hacia cámara o cruza lateralmente. Puede mirar a cámara en la primera frase y luego continuar en voz en off.</td>
<td>Mostrar el recorrido ciudadano: alternativas, borrador y seguimiento. Evitar presentar la herramienta como asesoría jurídica automática.</td>
<td>Plano medio caminando; pantallas de ciudadanía; borrador y seguimiento.</td>
</tr>
<tr>
<td>08 · 1:40–1:49<br />
Sin borrar el rastro</td>
<td>Pinturas, pasillo y plano detalle de pantalla.</td>
<td>Persona observa la pantalla o un documento. No necesita hablar a cámara.</td>
<td>Mostrar la cadena de auditoría y una huella verificable. No llamarla blockchain ni red distribuida.</td>
<td>Detalle de hash/cadena; evento de auditoría; mano sobre teclado.</td>
</tr>
<tr>
<td>09 · 1:49–1:54<br />
La solución</td>
<td>Pasillo con fondo limpio o frente a una pintura sin símbolos partidistas.</td>
<td>Persona en plano medio, mirando a cámara. Es una intervención corta y segura.</td>
<td>Mientras se escucha la frase, introducir el gráfico de conexiones de KUPO. No presentar como activas integraciones que están programadas o sin prueba real.</td>
<td>Persona; animación de arquitectura; logo de software libre.</td>
</tr>
<tr>
<td>10 · 1:54–2:00<br />
Cierre</td>
<td>Patio central o pasillo largo con profundidad.</td>
<td>Persona se aleja de cámara por el pasillo. Alternativa: se queda quieta y mira hacia el fondo; no hace falta cerrar hablando a cámara.</td>
<td>Frase final en voz en off. Logo KUPO y kupo.lumak.co en pantalla.</td>
<td>Plano general de salida; logo final; sonido ambiente breve.</td>
</tr>
</tbody>
</table>

## 5. Cómo mostrar las conexiones de KUPO

La arquitectura debe aparecer como una secuencia clara: varios puntos de entrada llegan a un solo motor de reglas. Desde ese motor se consultan fuentes y servicios externos. La animación se recomienda durante el bloque 09, sin agregar ni modificar ninguna frase del guion.

### Composición sugerida del gráfico

| **Nivel visual** | **Elementos que aparecen** | **Rótulo sugerido** |
|----|----|----|
| Entradas | Web Angular 22 · Extensión de Chrome sobre SECOP II · Bot de Telegram · Servidor MCP (solo lectura) | Diferentes formas de consultar KUPO |
| Centro | API Spring Boot 4 / Java 25 · reglas · alertas · permisos | Un solo motor de reglas |
| Datos | Postgres + PostGIS · estados · movimientos · auditoría | Registro y trazabilidad |
| Fuentes abiertas | SECOP I y II · RUES · SIIF · Tienda Virtual · UNGRD · APC | Fuentes de información |
| Validación externa | Croma: DIAN · RUES · Procuraduría | Validaciones externas |
| Servicios de IA | DeepInfra · ElevenLabs | Servicios de IA |

Animación en 5–7 segundos: (1) aparecen Web, Chrome, Telegram y MCP; (2) líneas convergen en KUPO/API; (3) el motor se conecta con base de datos; (4) aparecen las fuentes abiertas, Croma y servicios de IA. Mantener el gráfico legible, con pocas palabras y sin exceso de nodos.

### Precisión al representar el estado de las conexiones

- La arquitectura documentada incluye Web, extensión de Chrome, bot de Telegram y servidor MCP de solo lectura conectados a la API.

- El README indica que Telegram está programado, pero falta probarlo en condiciones reales.

- La consulta DIAN en vivo por Croma está programada, pero no se ha probado con una factura real. En la demo, DIAN es simulada.

- ElevenLabs está programado, pero falta probarlo en condiciones reales. La llamada de la demo suena en el celular de demostración, no por la red telefónica.

- Por tanto, el gráfico debe distinguir visualmente lo implementado y probado de lo programado o pendiente de validación. Se puede usar una leyenda discreta: «integración disponible en demo», «programada» o «por validar», según corresponda al estado real al momento de grabar.

- No afirmar que KUPO está conectado en producción a todos los sistemas nombrados. El README presenta algunas conexiones como fuentes consultadas o integraciones previstas, no como una conexión productiva universal.

Nota de producción: el README documenta la arquitectura y también explicita las limitaciones de la demo. Antes de grabar la animación final, el equipo debe confirmar el estado actual de cada conector. La animación es una representación de arquitectura, no una certificación de que cada servicio externo ya esté operativo.

## 6. Demostraciones de pantalla que conviene preparar

| **Momento** | **Pantalla / ruta de demo** | **Qué debe verse** |
|----|----|----|
| Presupuesto (04) | Presupuesto / ruta /cupo | Tope, asignado, disponible y bloqueo del nuevo compromiso que excede el cupo. Luego mostrar cómo se recalcula al cambiar el total. |
| Pruebas (05) | Poner a prueba / ruta /ataca | Cinco intentos de fraude, respuesta de KUPO y resultado. Evitar cortes que oculten el resultado de cada prueba. |
| Contratos y familias (06) | Contratos / ruta /contratos; factura y llamada | Contrato, factura y recibido en regla; respuesta de la familia; pago frenado y decisión del supervisor. |
| Ciudadanía (07) | Ruta /observacion o módulo de ciudadanía según demo | Alternativas explicadas, borrador generado y seguimiento. Mostrar que la persona conserva la decisión. |
| Auditoría (08) | Auditoría / ruta /cadena | Secuencia de movimientos y verificación de la cadena de hashes. |
| Contexto de datos (02) | Máquina del tiempo / ruta /contrafactual | Análisis de contratos reales de SECOP II. Aclarar en edición que «retenido para revisión» no significa fraude. |

La demo pública indicada en el README es https://kupo.lumak.co/demo. Los datos de actores, proveedores, contratos y facturas de la demo son ficticios; los contratos de SECOP del mapa y de la máquina del tiempo sí son reales. Preparar la demo con anticipación y ocultar cualquier dato personal.

## 7. Dirección de la persona en cámara

### Vestuario

- Blazer oscuro o chaqueta sobria y camisa sencilla.

- Sin corbata y sin apariencia de presentador de noticiero.

- Evitar estampados pequeños, logos grandes y accesorios que reflejen luz.

- Mantener el mismo vestuario en todas las escenas para que el montaje parezca una sola investigación.

### Interpretación

- Hablar con seguridad, sin declamar. La cámara debe sentirse como alguien a quien se le está explicando un hallazgo.

- En las frases a cámara, mirar al lente y dejar una pausa corta antes y después.

- Al caminar, hacerlo a ritmo natural. No mirar constantemente a cámara.

- En escenas de observación, mirar el documento o la pantalla de verdad; no fingir sorpresa.

- Grabar silencios y reacciones de 5–8 segundos. Son útiles para cubrir cortes y transiciones.

## 8. Plan de rodaje práctico en el Claustro

Grabar por locación, no siguiendo el orden del montaje. Así se aprovecha cada espacio y se reducen traslados.

| **Orden** | **Locación** | **Grabar en bloque** |
|----|----|----|
| 1 | Pasillos | Apertura caminando, planos de espalda, perfiles, pasos, persona observando documentos, tomas de transición y cierre alejándose. |
| 2 | Patio central | Presentación de KUPO, ciudadanía, planos generales y cierre alternativo. |
| 3 | Escaleras | Subir y bajar, manos en baranda, pasos, tomas desde arriba y abajo, transiciones. |
| 4 | Pinturas y estatua | Persona observando, detalles de obras, contraplano, planos de ambiente y recursos visuales. |
| 5 | Salón institucional | Cifras, tomas fijas a cámara, manos con celular, documentos y escenas de la llamada. |

### Lista de tomas imprescindibles

- [ ] Plano general vacío del patio central (10 segundos).

- [ ] Persona caminando de espaldas por el pasillo (tres pasadas).

- [ ] Persona caminando de frente por el pasillo (dos pasadas).

- [ ] Persona en perfil observando una pintura (dos encuadres).

- [ ] Plano detalle de manos revisando un documento sin datos sensibles.

- [ ] Plano detalle de manos usando el portátil.

- [ ] Persona subiendo y bajando las escaleras.

- [ ] Persona mirando a cámara para la frase de presentación de KUPO.

- [ ] Persona mirando a cámara para el bloque de la solución.

- [ ] Persona sosteniendo el celular y escuchando la llamada.

- [ ] Plano general final de la persona alejándose.

- [ ] Recursos limpios de la estatua, pinturas, puertas, arcos, escalones y pasillos.

## 9. Equipo y ajustes de grabación

| **Elemento** | **Recomendación práctica** |
|----|----|
| Formato | Horizontal 16:9, idealmente 4K si el equipo lo permite. Entrega final 1080p o 4K según plataforma. |
| Cuadros por segundo | 25 o 30 fps para las tomas normales. Mantener la misma tasa durante el rodaje. |
| Obturación | Aproximadamente el doble de los fps (1/50 para 25 fps; 1/60 para 30 fps), si se puede controlar. |
| Luz | Aprovechar luz natural lateral. Evitar ventanas quemadas detrás de la persona. Si hay LED, comprobar parpadeo. |
| Audio | Micrófono de solapa o boom. Grabar voz en off aparte en un lugar silencioso. Hacer 10 segundos de sonido ambiente por locación. |
| Estabilidad | Trípode para intervenciones a cámara; gimbal o movimiento suave para recorridos. Si es cámara en mano, moverse despacio. |
| Enfoque | Ojos enfocados en planos de persona. Bloquear exposición y balance de blancos cuando sea posible. |
| Continuidad | No cambiar reloj, chaqueta, peinado, posición del celular o documentos entre tomas de una misma escena. |

## 10. Montaje, música y sonido

- Abrir con sonido ambiente del claustro y una imagen que genere pregunta. La música entra de forma gradual.

- Usar una base instrumental sobria, de tensión ligera y pulso constante. Evitar percusión épica, golpes de tráiler y música demasiado emocional.

- Las transiciones deben nacer de acciones: pasar una página, girar una esquina, subir un escalón, encender una pantalla o hacer clic.

- Los rótulos deben ser breves: cifras, nombres de módulos y estados. No repetir literalmente toda la locución en pantalla.

- Usar cortes directos y algunos fundidos muy cortos. Evitar efectos de glitch o interfaces futuristas que no pertenecen al diseño real de KUPO.

- Mantener las capturas de pantalla legibles. Grabar la pantalla a resolución nativa y no filmar el monitor si se puede capturar directamente.

- Cerrar con el logo y kupo.lumak.co en pantalla, dejando tiempo suficiente para leerlo.

## 11. Verificaciones antes de grabar y publicar

- [ ] Confirmar permiso de grabación en los espacios del Claustro y horarios de menor circulación.

- [ ] Verificar que no aparezcan estudiantes, visitantes o trabajadores identificables sin autorización.

- [ ] Retirar o desenfocar nombres, documentos, teléfonos, correos y cualquier dato personal.

- [ ] Revisar las cifras que aparecerán en pantalla y que coincidan con la fuente y la versión de demo usadas.

- [ ] La cifra «178 millones y medio en juego. Cero pesos girados» se conserva porque pertenece al guion aprobado. Antes de publicar, confirmar que la prueba que se muestra en pantalla corresponde exactamente a esa cifra y a ese resultado.

- [ ] No presentar los 121 contratos retenidos para revisión como fraude probado. La documentación aclara que una retención implica revisión humana, no una conclusión de fraude.

- [ ] No llamar blockchain a la auditoría. La documentación la describe como una cadena de hashes en la base de datos.

- [ ] Distinguir las funciones disponibles en la demo de las integraciones externas programadas o aún no validadas.

- [ ] Confirmar que el audio de la familia y la llamada se presentan como demostración; la llamada de demo no usa red telefónica.

## 12. Checklist para el día de rodaje

☐ Permiso y acceso a los espacios confirmados.

☐ Guion aprobado disponible en celular o impreso.

☐ Persona con vestuario completo y continuidad revisada.

☐ Cámara/celular con batería y espacio suficiente.

☐ Micrófono probado con audífonos; audio de respaldo listo.

☐ Trípode, estabilizador y luces (si se requieren).

☐ Portátil con demo preparada y sesión revisada.

☐ Capturas de pantalla planificadas y datos sensibles ocultos.

☐ Grabación de sonido ambiente en cada locación.

☐ Dos tomas de cada intervención directa a cámara.

☐ Planos recurso de patio, pasillos, escaleras, pinturas y estatua.

☐ Revisión rápida de foco, exposición y audio antes de abandonar cada espacio.

## 13. Orden sugerido de edición

1.  Montar primero la voz y respetar los tiempos del guion.

2.  Insertar las intervenciones directas a cámara en los bloques 03 y 09, y opcionalmente 02 y 07.

3.  Cubrir el resto con tomas del Claustro y capturas reales de KUPO.

4.  Añadir cifras y rótulos únicamente después de verificar los datos.

5.  Incorporar el gráfico de conexiones en el bloque 09, con leyenda de estado para los conectores que aún no están validados.

6.  Ajustar música, ambientes y silencios; luego hacer corrección de color y mezcla de audio.

7.  Ver el video completo sin interrupciones y comprobar duración, legibilidad, precisión de las afirmaciones y continuidad.

## Referencias de producto utilizadas

La descripción técnica de conexiones, arquitectura, demo, módulos, pruebas y limitaciones se tomó del README de KUPO compartido para este trabajo. Las decisiones de encuadre, actuación, iluminación y montaje son propuestas de dirección audiovisual para el rodaje en el Claustro.

**Demo:** https://kupo.lumak.co/demo

**Sitio:** https://kupo.lumak.co

**Duración objetivo:** 2 minutos. El guion aprobado se mantiene sin modificaciones.
