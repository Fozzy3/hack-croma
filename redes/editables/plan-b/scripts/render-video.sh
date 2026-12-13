#!/usr/bin/env bash
# Renderiza el video plan B en pc143 (Docker con Node 22, Chrome y ffmpeg) y trae el MP4.
#
# Uso:
#   scripts/render-video.sh sin-voz      # video/kupo-plan-b/index.html    -> entregables/plan-b/video/kupo-plan-b-sin-voz.mp4
#   scripts/render-video.sh con-voz      # video/kupo-plan-b/con-voz.html  -> temporal mudo; luego scripts/mezclar-voz.sh
#   scripts/render-video.sh vertical     # video/kupo-plan-b/vertical.html -> entregables/plan-b/video/kupo-plan-b-vertical.mp4
#   scripts/render-video.sh check sin-voz   # solo hyperframes check
#   scripts/render-video.sh snapshot sin-voz 1,5,20   # cuadros PNG en video/_cuadros/ (no van al repo)
#
# Variables: HOST (pc143), REMOTO (~/kupo-planb), IMAGEN (kupo-planb-hf), CRF (21).
# Primero regenera las composiciones: python3 video/construir.py --todas
# Nada pesado corre en el Mac: aquí solo se copian archivos.
set -euo pipefail
AQUI="$(cd "$(dirname "$0")/.." && pwd)"
REPO="$(cd "$AQUI/../../.." && pwd)"
HOST="${HOST:-pc143}"; REMOTO="${REMOTO:-kupo-planb}"; IMAGEN="${IMAGEN:-kupo-planb-hf}"; CRF="${CRF:-21}"
SALIDA="$REPO/redes/entregables/plan-b/video"
accion="${1:-sin-voz}"

archivo() { case "$1" in sin-voz) echo index.html;; con-voz) echo con-voz.html;; vertical) echo vertical.html;; *) echo "variante desconocida: $1" >&2; exit 1;; esac; }

# Imagen de Docker (se construye una vez)
ssh "$HOST" "docker image inspect $IMAGEN >/dev/null 2>&1" || {
  ssh "$HOST" "mkdir -p ~/$REMOTO/docker"
  scp -q "$AQUI/scripts/Dockerfile" "$HOST:$REMOTO/docker/Dockerfile"
  ssh "$HOST" "cd ~/$REMOTO/docker && docker build -t $IMAGEN ."
}
# Cada variante se copia sola a su carpeta como index.html: HyperFrames no admite dos raíces en un proyecto.
preparar() {
  local v="$1" f; f=$(archivo "$v")
  rsync -a --delete --exclude '*.html' --exclude subtitulos "$AQUI/video/kupo-plan-b/" "$HOST:$REMOTO/p-$v/"
  scp -q "$AQUI/video/kupo-plan-b/$f" "$HOST:$REMOTO/p-$v/index.html"
}
docker_en() { echo "docker run --rm --shm-size=1g --user \$(id -u):\$(id -g) -v \$HOME/$REMOTO:/w -w /w/p-$1 $IMAGEN"; }

case "$accion" in
  check)
    v="${2:-sin-voz}"; preparar "$v"
    ssh "$HOST" "$(docker_en "$v") hyperframes check --json" ;;
  snapshot)
    v="${2:-sin-voz}"; t="${3:-1,5,10}"
    preparar "$v"
    ssh "$HOST" "rm -rf ~/$REMOTO/cuadros && mkdir -p ~/$REMOTO/cuadros && $(docker_en "$v") sh -c 'hyperframes snapshot --at $t -o /w/cuadros 2>&1 | tail -5 || true'"
    mkdir -p "$AQUI/video/_cuadros/$v"; scp -q "$HOST:$REMOTO/cuadros/*" "$AQUI/video/_cuadros/$v/" ;;
  sin-voz|con-voz|vertical)
    preparar "$accion"
    ssh "$HOST" "mkdir -p ~/$REMOTO/salida && $(docker_en "$accion") hyperframes render --crf $CRF --quiet -o /w/salida/$accion-crudo.mp4"
    # +faststart y una pista de audio (silencio) para que las redes lo acepten sin problemas
    ssh "$HOST" "cd ~/$REMOTO/salida && ffmpeg -loglevel error -y -i $accion-crudo.mp4 -f lavfi -i anullsrc=r=48000:cl=stereo -map 0:v -map 1:a -c:v copy -c:a aac -b:a 96k -shortest -movflags +faststart $accion.mp4"
    mkdir -p "$SALIDA"
    if [[ "$accion" == con-voz ]]; then
      echo "Listo el video mudo con los tiempos de la voz en $HOST:$REMOTO/salida/con-voz-crudo.mp4. Sigue: scripts/mezclar-voz.sh"
    else
      scp -q "$HOST:$REMOTO/salida/$accion.mp4" "$SALIDA/kupo-plan-b-$accion.mp4"
      ls -la "$SALIDA/kupo-plan-b-$accion.mp4"
    fi ;;
  *) echo "uso: $0 sin-voz|con-voz|vertical|check|snapshot <variante> <segundos>"; exit 1 ;;
esac
