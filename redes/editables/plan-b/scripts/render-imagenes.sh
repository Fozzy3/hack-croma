#!/usr/bin/env bash
# Renderiza las publicaciones y portadas del plan B con Chrome headless en pc143 (misma imagen Docker del video).
#
# Uso:
#   scripts/render-imagenes.sh              # todo
#   scripts/render-imagenes.sh linkedin     # solo las piezas cuyo nombre de salida contiene «linkedin»
#
# Cada línea de PIEZAS: <plantilla?parámetros> <ancho> <alto> <salida relativa a redes/entregables/plan-b/>
# Las .jpg se convierten desde PNG con calidad alta (YouTube pide JPG de menos de 2 MB).
# Variables: HOST (pc143), REMOTO (kupo-planb), IMAGEN (kupo-planb-hf).
set -euo pipefail
AQUI="$(cd "$(dirname "$0")/.." && pwd)"
REPO="$(cd "$AQUI/../../.." && pwd)"
HOST="${HOST:-pc143}"; REMOTO="${REMOTO:-kupo-planb}"; IMAGEN="${IMAGEN:-kupo-planb-hf}"
SALIDA="$REPO/redes/entregables/plan-b"
filtro="${1:-}"

PIEZAS=$(cat <<'LISTA'
linkedin.html 1080 1350 imagenes/kupo-plan-b-linkedin.png
x.html 1200 675 imagenes/kupo-plan-b-x.png
portada-video.html 1920 1080 imagenes/kupo-plan-b-portada.png
carrusel.html?n=1 1080 1350 imagenes/kupo-plan-b-carrusel-1.png
carrusel.html?n=2 1080 1350 imagenes/kupo-plan-b-carrusel-2.png
carrusel.html?n=3 1080 1350 imagenes/kupo-plan-b-carrusel-3.png
carrusel.html?n=4 1080 1350 imagenes/kupo-plan-b-carrusel-4.png
carrusel.html?n=5 1080 1350 imagenes/kupo-plan-b-carrusel-5.png
carrusel.html?n=6 1080 1350 imagenes/kupo-plan-b-carrusel-6.png
portadas/portada.html?v=plan-b 1280 720 portadas/youtube/kupo-plan-b-youtube.jpg
portadas/portada.html?v=plan-b 1920 1080 portadas/linkedin/kupo-plan-b-linkedin.jpg
portadas/portada.html?v=plan-b 1200 627 portadas/linkedin/kupo-plan-b-linkedin-enlace.jpg
portadas/portada.html?v=plan-b 1280 720 portadas/x/kupo-plan-b-x.jpg
portadas/portada.html?v=plan-b&f=vertical 1080 1350 portadas/instagram-feed/kupo-plan-b-instagram-feed.jpg
LISTA
)
for v in plan-b-vertical mantel familia gioconda; do
  for p in youtube-shorts instagram-reels tiktok; do
    PIEZAS+=$'\n'"portadas/portada.html?v=$v&f=vertical 1080 1920 portadas/$p/kupo-$v-$p.jpg"
  done
  PIEZAS+=$'\n'"portadas/portada.html?v=$v&f=vertical 1080 1350 portadas/instagram-feed/kupo-$v-instagram-feed.jpg"
done
[[ -n "$filtro" ]] && PIEZAS=$(grep -- "$filtro" <<<"$PIEZAS" || true)

ssh "$HOST" "rm -rf ~/$REMOTO/pub ~/$REMOTO/pub-salida && mkdir -p ~/$REMOTO/pub ~/$REMOTO/pub-salida"
rsync -a "$AQUI/publicaciones/" "$HOST:$REMOTO/pub/"
{
  echo 'set -e'
  while read -r url w h out; do
    [[ -z "$url" ]] && continue
    png="/w/pub-salida/${out%.*}.png"
    echo "mkdir -p \$(dirname $png)"
    echo "chromium --headless=new --no-sandbox --disable-gpu --hide-scrollbars --force-device-scale-factor=1 --allow-file-access-from-files --window-size=$w,$h --virtual-time-budget=5000 --screenshot=$png 'file:///w/pub/$url' >/dev/null 2>&1"
    if [[ "$out" == *.jpg ]]; then
      echo "ffmpeg -loglevel error -y -i $png -q:v 2 /w/pub-salida/$out && rm $png"
    fi
    echo "echo $out"
  done <<<"$PIEZAS"
} > /tmp/kupo-render-imagenes.sh
scp -q /tmp/kupo-render-imagenes.sh "$HOST:$REMOTO/pub/_render.sh"; rm /tmp/kupo-render-imagenes.sh
ssh "$HOST" "docker run --rm --shm-size=1g --user \$(id -u):\$(id -g) -v \$HOME/$REMOTO:/w $IMAGEN bash /w/pub/_render.sh"
mkdir -p "$SALIDA"
rsync -a "$HOST:$REMOTO/pub-salida/" "$SALIDA/"
echo "Listo en $SALIDA"
