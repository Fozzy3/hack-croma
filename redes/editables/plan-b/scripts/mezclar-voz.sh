#!/usr/bin/env bash
# Pone cada frase de voz/wav/ en su segundo (voz/tiempos-con-voz.json) sobre el video mudo con-voz y deja el MP4 final.
# La mezcla corre en pc143 con ffmpeg; el Mac solo copia archivos.
#
# Uso (después de python3 video/construir.py --variante con-voz y scripts/render-video.sh con-voz):
#   scripts/mezclar-voz.sh
#   MUSICA=/ruta/musica.mp3 VOL_MUSICA=0.12 scripts/mezclar-voz.sh   # opcional: música libre por debajo de la voz
#
# Variables: HOST (pc143), REMOTO (kupo-planb), LUFS (-16, volumen final integrado).
set -euo pipefail
AQUI="$(cd "$(dirname "$0")/.." && pwd)"
REPO="$(cd "$AQUI/../../.." && pwd)"
HOST="${HOST:-pc143}"; REMOTO="${REMOTO:-kupo-planb}"; LUFS="${LUFS:--16}"
SALIDA="$REPO/redes/entregables/plan-b/video/kupo-plan-b-con-voz.mp4"
TIEMPOS="$AQUI/voz/tiempos-con-voz.json"

ssh "$HOST" "mkdir -p ~/$REMOTO/voz && test -f ~/$REMOTO/salida/con-voz-crudo.mp4" || { echo "Falta el video mudo: corre scripts/render-video.sh con-voz"; exit 1; }
rsync -a "$AQUI/voz/wav/" "$HOST:$REMOTO/voz/"
[[ -n "${MUSICA:-}" ]] && scp -q "$MUSICA" "$HOST:$REMOTO/voz/musica"

# Arma el comando de ffmpeg a partir de los tiempos
CMD=$(python3 - "$TIEMPOS" "${MUSICA:+1}" "${VOL_MUSICA:-0.12}" "$LUFS" <<'PY'
import json, sys
t = json.load(open(sys.argv[1])); musica = sys.argv[2] == "1"; vol = sys.argv[3]; lufs = sys.argv[4]
ent = ["-i con-voz-crudo.mp4"] + [f"-i ../voz/{f['wav']}" for f in t["frases"]]
fil = []
for i, f in enumerate(t["frases"], 1):
    ms = int(round(f["inicio"] * 1000))
    fil.append(f"[{i}:a]aresample=48000,aformat=channel_layouts=stereo,adelay={ms}|{ms}[a{i}]")
n = len(t["frases"])
mezcla = "".join(f"[a{i}]" for i in range(1, n + 1))
fil.append(f"{mezcla}amix=inputs={n}:normalize=0,apad,atrim=0:{t['duracion']}[voz]")
if musica:
    ent.append("-stream_loop -1 -i ../voz/musica")
    fil.append(f"[{n+1}:a]aresample=48000,aformat=channel_layouts=stereo,volume={vol},atrim=0:{t['duracion']},afade=t=out:st={t['duracion']-2}:d=2[mus]")
    fil.append("[voz][mus]amix=inputs=2:normalize=0[pre]")
else:
    fil.append("[voz]anull[pre]")
fil.append(f"[pre]loudnorm=I={lufs}:TP=-1.5:LRA=11[aout]")
print("ffmpeg -loglevel error -y " + " ".join(ent) + " -filter_complex '" + ";".join(fil) + "' -map 0:v -map '[aout]' -c:v copy -c:a aac -b:a 160k -ar 48000 -movflags +faststart con-voz.mp4")
PY
)
ssh "$HOST" "cd ~/$REMOTO/salida && $CMD"
scp -q "$HOST:$REMOTO/salida/con-voz.mp4" "$SALIDA"
ls -la "$SALIDA"
