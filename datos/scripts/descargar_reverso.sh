#!/usr/bin/env bash
cd $HOME/govtech
tac scripts/datasets.tsv | grep -v -e secop2_contratos -e secop2_procesos -e siif_dnp_dnh | xargs -P4 -L1 bash -c 'scripts/one.sh "$0" "$1" > data/logs/$0.r.log 2>&1 && echo "OK $0" || echo "FAIL $0"'
