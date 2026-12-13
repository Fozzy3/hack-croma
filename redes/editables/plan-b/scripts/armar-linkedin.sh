#!/usr/bin/env bash
# Arma las imágenes de redes/entregables/linkedin/ con el Chrome local. Los copy.txt se editan a mano.
set -euo pipefail
cd "$(dirname "$0")/../../../.."
PUB="$PWD/redes/editables/plan-b/publicaciones"; IMG=redes/entregables/plan-b/imagenes; OUT="$PWD/redes/entregables/linkedin"
mkdir -p "$OUT"/{1-entrega,2-datos,3-piloto}
foto() { google-chrome --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=1 --allow-file-access-from-files \
  --window-size=1080,1350 --virtual-time-budget=5000 --screenshot="$2" "file://$PUB/linkedin-posts.html?n=$1" 2>/dev/null; }
cp "$IMG/kupo-plan-b-linkedin.png" "$OUT/1-entrega/imagen.png"
cp redes/entregables/plan-b/portadas/linkedin/kupo-plan-b-linkedin.jpg "$OUT/1-entrega/portada-video.jpg"
foto 1 "$OUT/2-datos/imagen.png"
foto 2 "$OUT/3-piloto/lamina-1.png"
for n in 2 3 4 5; do cp "$IMG/kupo-plan-b-carrusel-$n.png" "$OUT/3-piloto/lamina-$n.png"; done
foto 3 "$OUT/3-piloto/lamina-6.png"
img2pdf "$OUT"/3-piloto/lamina-[1-6].png -o "$OUT/3-piloto/carrusel.pdf"
