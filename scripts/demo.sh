#!/usr/bin/env bash
# Carga el punto de partida de la demo por la API, para que cada movimiento quede
# sellado en la cadena. Todo es ficticio menos los municipios.
set -euo pipefail
API=${API:-http://localhost:8080}

enviar() {
  curl -fsS -X POST "$API$1" -H 'Content-Type: application/json' -H 'X-Rol: coordinador' \
    ${API_TOKEN:+-H "X-Api-Token: $API_TOKEN"} -d "$2" > /dev/null || { echo "falló $1: $2" >&2; exit 1; }
}

# Si ya hay actores no se toca nada: los ids de abajo suponen una base vacía.
[ "$(curl -fsS "$API/actores")" = '[]' ] || { echo 'La base ya tiene datos; usa `make reset` para empezar de cero.' >&2; exit 1; }

enviar /actores '{"nombre":"Alcaldía Ejemplo","tipo":"publico"}'
enviar /actores '{"nombre":"Fundación Ejemplo","tipo":"ong"}'
enviar /actores '{"nombre":"Cooperante Ejemplo","tipo":"cooperante"}'
ids=($(curl -fsS "$API/actores" | jq '.[].id'))
enviar /compromisos "{\"actorId\":${ids[0]},\"valor\":600000000,\"respaldo\":\"CDP 101 de 2026\"}"
enviar /compromisos "{\"actorId\":${ids[1]},\"valor\":100000000,\"respaldo\":\"Convenio 12 de 2026\"}"
enviar /compromisos "{\"actorId\":${ids[2]},\"valor\":300000000,\"respaldo\":\"Carta de donación 7 de 2026\"}"

enviar /rubros '{"nombre":"Agua","porcentajePb":3000}'
enviar /rubros '{"nombre":"Vivienda","porcentajePb":3500}'
enviar /rubros '{"nombre":"Salud","porcentajePb":1500}'
enviar /rubros '{"nombre":"Vías","porcentajePb":1000}'
rubros=($(curl -fsS "$API/cuadre" | jq '.rubros[].id'))

asignar() { # actor rubro proveedor municipio ítem cantidad precio acto
  enviar /asignaciones "$(jq -n --argjson a "$1" --argjson r "$2" --arg p "$3" --arg m "$4" --arg i "$5" \
    --argjson c "$6" --argjson u "$7" --arg o "$8" \
    '{actorId:$a,rubroId:$r,proveedor:$p,municipio:$m,item:$i,cantidad:$c,precioUnitario:$u,acto:$o}')"
}
asignar "${ids[0]}" "${rubros[0]}" 'Acueductos Ejemplo S.A.S.' Pereira 'Tanques de agua de 2.000 litros' 200 1100000 'Resolución 210 de 2026'
asignar "${ids[2]}" "${rubros[0]}" 'Filtros Ejemplo S.A.S.' Dosquebradas 'Filtros de agua familiares' 500 120000 'Resolución 214 de 2026'
asignar "${ids[0]}" "${rubros[1]}" 'Techos Ejemplo S.A.S.' Pereira 'Kits de techo para vivienda' 150 1200000 'Resolución 221 de 2026'
asignar "${ids[1]}" "${rubros[2]}" 'Insumos Ejemplo S.A.S.' Armenia 'Botiquines comunitarios' 80 450000 'Resolución 225 de 2026'
echo 'Listo: $1.000 M comprometidos, cuatro rubros y cuatro contratos.'
