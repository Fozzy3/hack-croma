#!/bin/sh
# Resume el CSV de JaCoCo en una tabla de Markdown: ./scripts/cobertura.sh [ruta]
set -eu
awk -F, '
  NR > 1 { split($2, p, "."); m = p[3] == "" ? "arranque" : p[3]; mal[m] += $8; bien[m] += $9; tm += $8; tb += $9 }
  END {
    if (tm + tb == 0) { print "el reporte de cobertura está vacío" > "/dev/stderr"; exit 1 }
    print "### Cobertura del back\n\n| Módulo | Líneas cubiertas |\n|---|---:|"
    for (m in bien) printf "| %s | %.0f %% |\n", m, 100 * bien[m] / (bien[m] + mal[m]) | "sort"
    close("sort")
    printf "| **Total** | **%.0f %%** |\n", 100 * tb / (tb + tm)
  }' "${1:-apps/api/target/site/jacoco/jacoco.csv}"
