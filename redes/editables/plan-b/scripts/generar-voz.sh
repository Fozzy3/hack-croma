#!/usr/bin/env bash
# Genera la locución del plan B con la voz clonada de Juan Felipe (OmniVoice en Colab).
#
# Uso:
#   scripts/generar-voz.sh --prueba          # simula todo, no gasta unidades de Colab
#   scripts/generar-voz.sh                   # genera voz/frases.txt con la referencia empática
#   VOZ=amable scripts/generar-voz.sh        # otra referencia
#   FRASES=otra.txt scripts/generar-voz.sh   # otro archivo (una frase por línea)
#   FRASES=redo.txt DESDE=15 scripts/generar-voz.sh  # rehace solo algunas: la 1.ª línea de redo.txt se guarda como 015.wav
#
# Copia los WAV a voz/wav/NNN.wav (uno por línea de frases.txt, en orden).
# Topes del envoltorio: 3 unidades de Colab y 40 minutos. Al final revisa `colab sessions`.
# OmniVoice: pesos CC-BY-NC, solo uso no comercial.
set -euo pipefail
AQUI="$(cd "$(dirname "$0")/.." && pwd)"
HERRAMIENTA="${HERRAMIENTA:-$HOME/mi-voz-omnivoice}"
FRASES="${FRASES:-$AQUI/voz/frases.txt}"
VOZ="${VOZ:-empatica}"
DESDE="${DESDE:-1}"

antes=$(ls -1 "$HERRAMIENTA/salida" 2>/dev/null | sort | tail -1 || true)
set +e
python3 "$HERRAMIENTA/generar.py" --voz "$VOZ" --frases "$FRASES" "$@"
codigo=$?
set -e
ultima=$(ls -1 "$HERRAMIENTA/salida" | sort | tail -1)
if [[ "$*" != *--prueba* && -n "$ultima" && "$ultima" != "$antes" ]]; then
  mkdir -p "$AQUI/voz/wav"
  n=0
  for f in "$HERRAMIENTA/salida/$ultima"/ref_*__*.wav; do
    [[ -f "$f" ]] || continue
    id="${f##*__}"; num=$((10#${id%.wav} + DESDE - 1)); cp "$f" "$AQUI/voz/wav/$(printf %03d $num).wav"; n=$((n+1))
  done
  echo "Copiados $n WAV a $AQUI/voz/wav (corrida $ultima)"
fi
colab sessions 2>&1 | grep -v '^\[colab\] \(A new\|Run\|To silence\)' || true
exit $codigo
