#!/usr/bin/env bash
# uso: one.sh nombre id  -> descarga CSV de datos.gov.co, convierte a parquet (zstd), borra CSV
# Los CSV nuevos van a /var/tmp/govtech_csv (disco raíz, más espacio); los que ya estaban en data/csv se quedan ahí.
set -euo pipefail
n=$1; id=$2; D=$HOME/govtech/data
[ -s "$D/parquet/$n.parquet" ] && { echo "$n ya existe"; exit 0; }
exec 9>"$D/logs/$n.lock"; flock -n 9 || { echo "$n en curso por otro proceso"; exit 0; }
C=$D/csv; [ -e "$C/$n.csv" ] || [ -e "$C/$n.csv.part" ] || C=/var/tmp/govtech_csv
[ -s "$C/$n.csv" ] || { curl -sSfL --retry 8 --retry-delay 20 --retry-all-errors -o "$C/$n.csv.part" "https://www.datos.gov.co/api/views/$id/rows.csv?accessType=DOWNLOAD" && mv "$C/$n.csv.part" "$C/$n.csv"; }
python3 - "$C/$n.csv" "$D/parquet/$n.parquet" <<'PY'
import duckdb,sys
c=duckdb.connect(); c.execute("SET memory_limit='6GB'; SET preserve_insertion_order=false; SET temp_directory='/var/tmp/govtech_csv/duck_tmp'")
c.execute(f"COPY (SELECT * FROM read_csv('{sys.argv[1]}', all_varchar=true, header=true, normalize_names=true, ignore_errors=true, parallel=true, max_line_size=20000000)) TO '{sys.argv[2]}.tmp' (FORMAT parquet, COMPRESSION zstd)")
import os; os.rename(sys.argv[2]+'.tmp', sys.argv[2])
print(sys.argv[2], c.execute(f"select count(*) from '{sys.argv[2]}'").fetchone()[0])
PY
rm -f "$C/$n.csv"
