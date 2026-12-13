#!/usr/bin/env bash
# Espera descargas -> convierte -> verifica -> core (anonimizado) -> mart. raw queda SOLO local (Parquet), por Ley 1581.
cd $HOME/govtech
while pgrep -f 'scripts/one.sh' >/dev/null; do sleep 60; done
echo "descargas terminadas $(date)"
while IFS=$'\t' read n id; do scripts/one.sh "$n" "$id" > data/logs/$n.final.log 2>&1 || echo "FAIL final $n"; done < scripts/datasets.tsv
python3 scripts/verificar.py
# reintento para los que quedaron incompletos (truncados o fallidos)
for n in $(cat data/logs/_malos); do id=$(awk -v n=$n '$1==n{print $2}' scripts/datasets.tsv); rm -f data/parquet/$n.parquet data/csv/$n.csv data/csv/$n.csv.part /var/tmp/govtech_csv/$n.csv /var/tmp/govtech_csv/$n.csv.part; scripts/one.sh $n $id > data/logs/$n.retry.log 2>&1 || echo "FAIL retry $n"; done
python3 scripts/verificar.py
python3 scripts/construir_core.py 2>&1 | sed -E 's/password=[^ ]+/password=***/g'
python3 scripts/sql.py sql/20_mart.sql 2>&1 | sed -E 's/password=[^ ]+/password=***/g'
python3 scripts/sql.py sql/22_direccion.sql 2>&1 | sed -E 's/password=[^ ]+/password=***/g'
echo "fin $(date)"
