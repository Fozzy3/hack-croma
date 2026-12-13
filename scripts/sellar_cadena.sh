#!/usr/bin/env bash
# Sello de tiempo RFC 3161 de la cadena, sin confiar en la API para verificarlo. Solo necesita curl, jq y openssl.
#
#   scripts/sellar_cadena.sh verificar [id]   descarga el sello (el último si no hay id) y lo verifica con openssl
#   scripts/sellar_cadena.sh sellar           pide un sello nuevo directo a la TSA, con openssl, para la cabeza de ahora
#
# Qué se sella: SHA-256 del texto «cadena <hash del último bloque> | estado <huella>», igual que SelloService.mensaje.
# Solo ese hash sale hacia la TSA. La raíz de DigiCert se descarga de digicert.com (o pasar TSA_CA=archivo.pem).
#
# Variables: API (http://localhost:8080), TSA_URL (http://timestamp.digicert.com), TSA_CA, API_TOKEN.
set -euo pipefail
API=${API:-http://localhost:8080}
TSA_URL=${TSA_URL:-http://timestamp.digicert.com}
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT

raiz() {
  if [ -n "${TSA_CA:-}" ]; then echo "$TSA_CA"; return; fi
  curl -fsS -o "$dir/cacert.pem" https://cacerts.digicert.com/DigiCertTrustedRootG4.crt.pem
  echo "$dir/cacert.pem"
}

get() { curl -fsS ${API_TOKEN:+-H "X-Api-Token: $API_TOKEN"} "$API$1"; }

case "${1:-verificar}" in
  verificar)
    sellos=$(get /cadena/sellos)
    if [ -n "${2:-}" ]; then sello=$(jq --argjson id "$2" '.[] | select(.id == $id)' <<<"$sellos"); else sello=$(jq '.[0]' <<<"$sellos"); fi
    [ -n "$sello" ] && [ "$sello" != null ] || { echo "No hay ese sello. Sellar con: curl -X POST -H 'X-Rol: coordinador' $API/cadena/sellos" >&2; exit 1; }
    id=$(jq -r .id <<<"$sello")
    # El mensaje se rearma aquí, no se toma el hash de la API: así se comprueba que corresponde a esa cabeza y huella.
    printf 'cadena %s | estado %s' "$(jq -r .hashCadena <<<"$sello")" "$(jq -r .huellaEstado <<<"$sello")" > "$dir/mensaje.txt"
    get "/cadena/sellos/$id/tsr" > "$dir/sello.tsr"
    echo "Sello #$id · bloque #$(jq -r '.bloqueId // "—"' <<<"$sello") · TSA $(jq -r .tsaUrl <<<"$sello")"
    openssl ts -reply -in "$dir/sello.tsr" -text 2>/dev/null | grep -E 'Time stamp:|Serial number:|Message data' -A0
    openssl ts -verify -data "$dir/mensaje.txt" -in "$dir/sello.tsr" -CAfile "$(raiz)"
    echo "Compruébalo contra la cadena: el bloque #$(jq -r '.bloqueId // "—"' <<<"$sello") de $API/ledger debe tener el hash $(jq -r .hashCadena <<<"$sello")."
    ;;
  sellar)
    # La huella del estado viaja dentro del contenido del último bloque (« | estado <huella>»).
    ultimo=$(get /ledger | jq '.[-1]')
    [ "$ultimo" != null ] || { echo "La cadena está vacía." >&2; exit 1; }
    hash=$(jq -r .hash <<<"$ultimo")
    huella=$(jq -r '.content | capture(" \\| estado (?<h>[0-9a-f]{32})$").h // empty' <<<"$ultimo")
    [ -n "$huella" ] || { echo "El último bloque no trae la huella del estado." >&2; exit 1; }
    printf 'cadena %s | estado %s' "$hash" "$huella" > "$dir/mensaje.txt"
    openssl ts -query -data "$dir/mensaje.txt" -sha256 -cert -out "$dir/pedido.tsq" 2>/dev/null
    curl -fsS -H 'Content-Type: application/timestamp-query' --data-binary "@$dir/pedido.tsq" -o "$dir/sello.tsr" "$TSA_URL"
    openssl ts -verify -data "$dir/mensaje.txt" -in "$dir/sello.tsr" -CAfile "$(raiz)"
    salida="sello-$(date -u +%Y%m%dT%H%M%SZ).tsr"
    cp "$dir/sello.tsr" "$salida"
    cp "$dir/mensaje.txt" "${salida%.tsr}.txt"
    echo "Guardados $salida y ${salida%.tsr}.txt (bloque #$(jq -r .id <<<"$ultimo"))."
    ;;
  *)
    sed -n '2,9p' "$0"; exit 1 ;;
esac
