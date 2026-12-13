# Plan B: video y publicaciones de KUPO hechos en código

Por si el video con actores no alcanza. Todo sale de capturas reales de la aplicación (`docs/video/pantallas/`), dos clips del Claustro sin personas y los textos del guion. Lo que se publica tal cual está en [`../../entregables/plan-b/`](../../entregables/plan-b/).

| Pieza | Fuente | Salida |
|---|---|---|
| Video horizontal sin voz, 1920 × 1080, 85 s | `video/kupo-plan-b/index.html` | `video/kupo-plan-b-sin-voz.mp4` |
| Video horizontal con voz, 1920 × 1080, 88 s | `video/kupo-plan-b/con-voz.html` + `voz/wav/` | `video/kupo-plan-b-con-voz.mp4` |
| Corte vertical sin voz, 1080 × 1920, 57 s | `video/kupo-plan-b/vertical.html` | `video/kupo-plan-b-vertical.mp4` |
| Subtítulos de la versión con voz | `video/kupo-plan-b/subtitulos/` | `video/kupo-plan-b.srt` |
| LinkedIn 1080 × 1350, carrusel de 6, X 1200 × 675, portada 1920 × 1080 | `publicaciones/*.html` | `imagenes/*.png` |
| Portadas por plataforma | `publicaciones/portadas/portada.html` | `portadas/<plataforma>/*.jpg` |
| Textos | — | `textos/publicaciones-plan-b.md` |

## Requisitos y dónde corre

- **Render en pc143**, dentro de Docker (`scripts/Dockerfile`: Node 22, Chromium, ffmpeg y `hyperframes@0.10.40`, sin telemetría). Los scripts copian los archivos con `rsync`/`scp`, construyen la imagen si no existe y traen el resultado. En el Mac solo se editan archivos y corre `construir.py` (Python sin dependencias, más `ffprobe` para medir los WAV).
- **Voz en Colab**, solo a través de `~/mi-voz-omnivoice/generar.py` (tope de 3 unidades y 40 minutos).
- Variables comunes: `HOST` (pc143), `REMOTO` (carpeta en pc143, `kupo-planb`), `IMAGEN` (`kupo-planb-hf`).

## Rehacer cada pieza

```sh
cd redes/editables/plan-b

# 1. Composiciones (index.html, con-voz.html, vertical.html) desde video/escenas.json
python3 video/construir.py --todas

# 2. Videos
scripts/render-video.sh check sin-voz              # hyperframes check
scripts/render-video.sh snapshot sin-voz 2,20,60    # cuadros PNG en video/_cuadros/ (no van al repo)
scripts/render-video.sh sin-voz                     # -> entregables/plan-b/video/kupo-plan-b-sin-voz.mp4
scripts/render-video.sh vertical                    # -> kupo-plan-b-vertical.mp4

# 3. Voz y versión con voz
scripts/generar-voz.sh --prueba                     # simula, no gasta
scripts/generar-voz.sh                              # voz/frases.txt -> voz/wav/001.wav …
python3 video/construir.py --variante con-voz       # tiempos según la duración real de cada WAV
scripts/render-video.sh con-voz                     # video mudo con esos tiempos (queda en pc143)
scripts/mezclar-voz.sh                              # pone cada frase en su segundo -> kupo-plan-b-con-voz.mp4
cp video/kupo-plan-b/subtitulos/con-voz.srt ../../entregables/plan-b/video/kupo-plan-b.srt

# 4. Imágenes y portadas
scripts/render-imagenes.sh                          # todo
scripts/render-imagenes.sh carrusel                 # solo las que contienen «carrusel»
```

Los MP4 salen en H.264, CRF 21 (`CRF=23 scripts/render-video.sh …` para pesar menos), 30 fps, `+faststart` y con pista de audio AAC (silencio en las versiones sin voz).

## Cambiar textos, tiempos y tomas

Todo el video sale de **`video/escenas.json`**. No se editan a mano los HTML de `video/kupo-plan-b/`: se regeneran.

- `texto`: lo que se lee en pantalla. Los subtítulos lo parten solos en trozos de 3 o 4 palabras.
- `voz`: número de línea de `voz/frases.txt` que la dice. Si cambias un texto, cambia también esa línea (escrita como se pronuncia) y rehaz solo esa frase: `FRASES=una.txt DESDE=<n> scripts/generar-voz.sh`.
- `dur`: segundos de la línea en la versión sin voz. Con voz, cada línea dura lo que dura su WAV más 0,65 s.
- `"v": false`: la línea no entra en el corte vertical. `escala_vertical` acelera el vertical.
- `tomas`: capturas con coordenadas en píxeles de la imagen original (2880 × 2500): `inicio` es el encuadre del que parte, `foco` adonde llega, `marca` el recuadro rojo y `foco_v` el encuadre en vertical. `tel: true` muestra la captura dentro de un teléfono, con `burbujas`.
- `aviso`: rótulos obligatorios. «Empresas y datos ficticios» se pone solo en toda escena con capturas; «Complementa a SECOP, no lo reemplaza» en el cierre.
- Clips del Claustro: `video/kupo-plan-b/assets/clips/` (patio al atardecer y arco, recortados a CRF 24 desde `material/videos/1080p/`). Son copias reales: el render no sigue enlaces simbólicos.
- Medidas y tamaños de letra por formato: diccionario `FORMATOS` en `video/construir.py`.

**Colores.** El video toma los cinco de `colores` en `escenas.json`. Las publicaciones, de `:root` en `publicaciones/estilo.css`. Tinta `#0E0E0E`, papel `#F5F5F2`, cinabrio `#B3321F`, ultramar `#1F3A6B`, ocre `#E0B35A`; IBM Plex Sans y Serif, JetBrains Mono para etiquetas.

**Música (versión sin voz).** El video sin voz lleva una pista de silencio para que las redes lo acepten. Para ponerle música libre (por ejemplo de la Biblioteca de audio de YouTube) en pc143 o en cualquier editor: `ffmpeg -i kupo-plan-b-sin-voz.mp4 -i musica.mp3 -map 0:v -map 1:a -c:v copy -c:a aac -shortest -movflags +faststart salida.mp4`. A la versión con voz se le pone por debajo con `MUSICA=musica.mp3 VOL_MUSICA=0.12 scripts/mezclar-voz.sh`.

## Publicaciones y portadas

- `publicaciones/linkedin.html`, `x.html`, `portada-video.html` y `carrusel.html` (lámina con `?n=1` … `?n=6`). Los recortes de capturas son `<div class="recorte" data-region="x,y,ancho,alto" data-marco="…">`, con coordenadas de la captura original (`comun.js`).
- `publicaciones/portadas/portada.html?v=<video>&f=<horizontal|vertical>` sirve para las cinco piezas (`plan-b`, `plan-b-vertical`, `mantel`, `familia`, `gioconda`). Título (máximo 6 palabras), etiqueta, fondo e imagen de cada una están en `VIDEOS`, dentro del mismo archivo. Solo se usan capturas reales, el Claustro sin personas y, para la Gioconda, el retrato que ya usa ese corto.
- La lista de piezas, tamaños y nombres de salida está al comienzo de `scripts/render-imagenes.sh`.

### Tamaños de portada por plataforma

| Plataforma | Tamaño | Formato | Carpeta | Para qué videos | Nota |
|---|---|---|---|---|---|
| YouTube | 1280 × 720 | JPG < 2 MB | `portadas/youtube/` | plan B horizontal | |
| YouTube Shorts | 1080 × 1920 | JPG | `portadas/youtube-shorts/` | vertical, mantel, familia, Gioconda | Texto clave dentro del recuadro central de 1080 × 1350 |
| Instagram Reels | 1080 × 1920 | JPG | `portadas/instagram-reels/` | vertical, mantel, familia, Gioconda | El perfil recorta a 4:5 y la interfaz tapa la franja de abajo |
| TikTok | 1080 × 1920 | JPG | `portadas/tiktok/` | vertical, mantel, familia, Gioconda | Igual que Reels |
| Instagram feed | 1080 × 1350 | JPG | `portadas/instagram-feed/` | los cinco | |
| LinkedIn video | 1920 × 1080 | JPG | `portadas/linkedin/` | plan B horizontal | |
| LinkedIn vista previa del enlace | 1200 × 627 | JPG | `portadas/linkedin/` | plan B horizontal | `kupo-plan-b-linkedin-enlace.jpg` |
| X | 1280 × 720 | JPG | `portadas/x/` | plan B horizontal | |

Revisa cada portada reducida al 25 %, que es como se ve en el feed.

## Reglas que se cumplen (y hay que mantener)

- «Empresas y datos ficticios» en cada captura; «Llamada simulada» en la llamada; «Verificación DIAN simulada» en la factura; «SECOP II, consulta del 12 de diciembre de 2026» con las cifras; «Complementa a SECOP, no lo reemplaza» en el cierre.
- Cifras solo del repo: 1.215 contratos y 89 % del valor sin concurso (`docs/requerimientos.md`, sección 6); piloto, costo, GPL, OCDS e interoperabilidad de `docs/viabilidad.md`.
- Sin personas reconocibles, sin logos de PNUD ni SIGOB (no los tenemos) y el logo de ClickHouse solo, sin modificar ni combinar.
- La voz es de OmniVoice (pesos CC-BY-NC): solo uso no comercial.
