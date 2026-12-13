#!/usr/bin/env bash
# Genera la respuesta grabada que usan las pruebas del sello de tiempo, con una CA y una TSA de prueba de openssl.
# No toca la red. Se corre a mano, una vez: bash generar.sh  (deja ca.crt, respuesta.tsr y nonce.txt)
set -euo pipefail
cd "$(dirname "$0")"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

cat > "$tmp/tsa.cnf" <<'CNF'
[ req ]
distinguished_name = dn
prompt = no
[ dn ]
CN = Prueba
[ ca_ext ]
basicConstraints = critical, CA:true
keyUsage = critical, keyCertSign, cRLSign
subjectKeyIdentifier = hash
[ tsa_ext ]
basicConstraints = CA:false
keyUsage = critical, digitalSignature, nonRepudiation
extendedKeyUsage = critical, timeStamping
subjectKeyIdentifier = hash
authorityKeyIdentifier = keyid
[ tsa ]
default_tsa = tsa_config
[ tsa_config ]
serial = SERIAL
signer_cert = TSACRT
signer_key = TSAKEY
signer_digest = sha256
default_policy = 1.2.3.4.1
digests = sha256, sha512
accuracy = secs:1
ordering = no
tsa_name = no
ess_cert_id_chain = no
ess_cert_id_alg = sha256
CNF
sed -i "s|SERIAL|$tmp/serial|; s|TSACRT|$tmp/tsa.crt|; s|TSAKEY|$tmp/tsa.key|" "$tmp/tsa.cnf"
echo 01 > "$tmp/serial"

openssl req -x509 -newkey rsa:2048 -nodes -keyout "$tmp/ca.key" -out ca.crt -days 36500 \
  -subj "/CN=CA de prueba" -config "$tmp/tsa.cnf" -extensions ca_ext 2>/dev/null
openssl req -newkey rsa:2048 -nodes -keyout "$tmp/tsa.key" -out "$tmp/tsa.csr" \
  -subj "/CN=TSA de prueba" -config "$tmp/tsa.cnf" 2>/dev/null
openssl x509 -req -in "$tmp/tsa.csr" -CA ca.crt -CAkey "$tmp/ca.key" -CAcreateserial -CAserial "$tmp/ca.srl" \
  -out "$tmp/tsa.crt" -days 36500 -extfile "$tmp/tsa.cnf" -extensions tsa_ext 2>/dev/null

# El mismo mensaje que arma SelloService.mensaje(cabeza, huella).
cabeza=$(printf 'f%.0s' $(seq 64))
huella=0123456789abcdef0123456789abcdef
printf 'cadena %s | estado %s' "$cabeza" "$huella" > "$tmp/mensaje.txt"

openssl ts -query -data "$tmp/mensaje.txt" -sha256 -cert -out "$tmp/pedido.tsq"
openssl ts -query -in "$tmp/pedido.tsq" -text | awk '/Nonce:/ {print $2}' > nonce.txt
openssl ts -reply -queryfile "$tmp/pedido.tsq" -config "$tmp/tsa.cnf" -out respuesta.tsr 2>/dev/null
openssl ts -verify -data "$tmp/mensaje.txt" -in respuesta.tsr -CAfile ca.crt
echo "nonce $(cat nonce.txt)"
