#!/usr/bin/env bash
cd $HOME/govtech
# pequeños primero, 3 en paralelo
cat scripts/datasets.tsv | xargs -P3 -L1 bash -c 'scripts/one.sh "$0" "$1" > data/logs/$0.log 2>&1 && echo "OK $0" || echo "FAIL $0"'
