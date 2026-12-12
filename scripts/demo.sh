#!/usr/bin/env bash
# Carga el punto de partida de la demo por la API, para que cada movimiento quede
# sellado en la cadena. Todo es ficticio menos los municipios.
set -euo pipefail
API=${API:-http://localhost:8080}

enviar() { # rol ruta cuerpo
  curl -fsS -X POST "$API$2" -H 'Content-Type: application/json' -H "X-Rol: $1" \
    ${API_TOKEN:+-H "X-Api-Token: $API_TOKEN"} -d "$3" > /dev/null || { echo "falló $2: $3" >&2; exit 1; }
}

# Si ya hay actores no se toca nada: los ids de abajo suponen una base vacía.
[ "$(curl -fsS "$API/actores")" = '[]' ] || { echo 'La base ya tiene datos; usa `make reset` para empezar de cero.' >&2; exit 1; }

enviar coordinador /actores '{"nombre":"Alcaldía Ejemplo","tipo":"publico"}'
enviar coordinador /actores '{"nombre":"Fundación Ejemplo","tipo":"ong"}'
enviar coordinador /actores '{"nombre":"Cooperante Ejemplo","tipo":"cooperante"}'
ids=($(curl -fsS "$API/actores" | jq '.[].id'))
enviar actor /compromisos "{\"actorId\":${ids[0]},\"valor\":600000000,\"respaldo\":\"CDP 101 de 2026\"}"
enviar actor /compromisos "{\"actorId\":${ids[1]},\"valor\":100000000,\"respaldo\":\"Convenio 12 de 2026\"}"
enviar actor /compromisos "{\"actorId\":${ids[2]},\"valor\":300000000,\"respaldo\":\"Carta de donación 7 de 2026\"}"

enviar coordinador /rubros '{"nombre":"Agua","porcentajePb":3000,"ciiu":"36,42"}'
enviar coordinador /rubros '{"nombre":"Vivienda","porcentajePb":3500,"ciiu":"41,43"}'
enviar coordinador /rubros '{"nombre":"Salud","porcentajePb":1500,"ciiu":"21,46"}'
enviar coordinador /rubros '{"nombre":"Vías","porcentajePb":1000,"ciiu":"42,43"}'
rubros=($(curl -fsS "$API/cuadre" | jq '.rubros[].id'))

proveedor() { # nit nombre creación ciiu dirección contratos
  enviar actor /proveedores "$(jq -n --arg n "$1" --arg r "$2" --arg f "$3" --arg c "$4" --arg d "$5" --argjson k "$6" \
    '{nit:$n,razonSocial:$r,fechaCreacion:$f,ciiu:$c,direccion:$d,contratosPrevios:$k,beneficiarios:true,antecedentes:false}')"
}
corte() { enviar coordinador /proveedores/politica "{\"fechaCorte\":\"$1\",\"maximoTardio\":100000000}"; }
corte 2026-12-31
proveedor 999000001 'Acueductos Ejemplo S.A.S.' 2012-03-01 3600 'Calle Ejemplo 1' 14
proveedor 999000002 'Filtros Ejemplo S.A.S.' 2017-06-15 3600 'Calle Ejemplo 2' 5
proveedor 999000003 'Techos Ejemplo S.A.S.' 2009-09-09 4390 'Calle Ejemplo 3' 21
proveedor 999000004 'Insumos Ejemplo S.A.S.' 2015-01-20 4645 'Calle Ejemplo 4' 9
# Con el corte ya pasado, la última llega tarde, recién creada y con una dirección repetida.
corte 2026-12-01
proveedor 999000005 'Obras Nuevas Ejemplo S.A.S.' 2026-09-20 4210 'Calle Ejemplo 3' 0
# Esta miente: declara diez contratos y en el registro simulado no aparece ninguno.
proveedor 999000006 'Suministros Veloces Ejemplo S.A.S.' 2018-04-02 4645 'Calle Ejemplo 6' 10
proveedores=($(curl -fsS "$API/proveedores" | jq 'sort_by(.id)[].id'))

asignar() { # actor rubro proveedor municipio ítem cantidad precio acto
  enviar actor /asignaciones "$(jq -n --argjson a "$1" --argjson r "$2" --argjson p "$3" --arg m "$4" --arg i "$5" \
    --argjson c "$6" --argjson u "$7" --arg o "$8" \
    '{actorId:$a,rubroId:$r,proveedorId:$p,municipio:$m,item:$i,unidad:"unidad",cantidad:$c,precioUnitario:$u,acto:$o}')"
}
asignar "${ids[0]}" "${rubros[0]}" "${proveedores[0]}" 'Pereira, Risaralda' 'Tanques de agua de 2.000 litros' 200 1100000 'Resolución 210 de 2026'
asignar "${ids[2]}" "${rubros[0]}" "${proveedores[1]}" 'Dosquebradas, Risaralda' 'Filtros de agua familiares' 500 120000 'Resolución 214 de 2026'
asignar "${ids[0]}" "${rubros[1]}" "${proveedores[2]}" 'Pereira, Risaralda' 'Kits de techo para vivienda' 150 1200000 'Resolución 221 de 2026'
asignar "${ids[1]}" "${rubros[2]}" "${proveedores[3]}" 'Armenia, Quindío' 'Botiquines comunitarios' 80 450000 'Resolución 225 de 2026'
echo 'Listo: $1.000 M comprometidos, cuatro rubros, seis proveedores y cuatro contratos.'
echo 'Las facturas de ejemplo para cargar en la página están en docs/demo/.'
