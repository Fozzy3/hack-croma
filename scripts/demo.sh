#!/usr/bin/env bash
# Carga el punto de partida de la demo por la API, para que cada movimiento quede
# sellado en la cadena. Todo es ficticio menos los municipios.
set -euo pipefail
API=${API:-http://localhost:8080}

ROL=coordinador
enviar() {
  curl -fsS -X POST "$API$1" -H 'Content-Type: application/json' -H "X-Rol: $ROL" \
    ${API_TOKEN:+-H "X-Api-Token: $API_TOKEN"} -d "$2" > /dev/null || { echo "falló $1: $2" >&2; exit 1; }
}

# Todo esto es inventado: nunca contra una API con datos reales (MODO_DATOS=real, la de quien entra con Google).
[ "$(curl -fsS "$API/modo" 2>/dev/null | jq -r .modo 2>/dev/null)" != real ] || { echo 'La API sirve datos reales: la demo se carga en api-demo.' >&2; exit 1; }
# Si ya hay actores no se toca nada: los ids de abajo suponen una base vacía.
[ "$(curl -fsS "$API/actores")" = '[]' ] || { echo 'La base ya tiene datos; usa `make reset` para empezar de cero.' >&2; exit 1; }

enviar /actores '{"nombre":"Alcaldía Ejemplo","tipo":"publico"}'
enviar /actores '{"nombre":"Fundación Ejemplo","tipo":"ong"}'
enviar /actores '{"nombre":"Cooperante Ejemplo","tipo":"cooperante"}'
ids=($(curl -fsS "$API/actores" | jq '.[].id'))
ROL=ordenador
enviar /compromisos "{\"actorId\":${ids[0]},\"valor\":600000000,\"respaldo\":\"CDP 101 de 2026\"}"
enviar /compromisos "{\"actorId\":${ids[1]},\"valor\":100000000,\"respaldo\":\"Convenio 12 de 2026\"}"
enviar /compromisos "{\"actorId\":${ids[2]},\"valor\":300000000,\"respaldo\":\"Carta de donación 7 de 2026\"}"
# Los topes solo cuentan lo que quien coordina verificó.
ROL=coordinador
for id in $(curl -fsS "$API/compromisos" | jq '.[].id'); do enviar "/compromisos/$id/verificar" '{}'; done

enviar /rubros '{"nombre":"Agua","porcentajePb":3000,"ciiu":"36,42"}'
enviar /rubros '{"nombre":"Vivienda","porcentajePb":3500,"ciiu":"41,43"}'
enviar /rubros '{"nombre":"Salud","porcentajePb":1500,"ciiu":"21,46"}'
enviar /rubros '{"nombre":"Vías","porcentajePb":1000,"ciiu":"42,43"}'
rubros=($(curl -fsS "$API/cuadre" | jq '.rubros[].id'))

proveedor() { # nit nombre creación ciiu dirección contratos
  ROL=ordenador enviar /proveedores "$(jq -n --arg n "$1" --arg r "$2" --arg f "$3" --arg c "$4" --arg d "$5" --argjson k "$6" \
    '{nit:$n,razonSocial:$r,fechaCreacion:$f,ciiu:$c,direccion:$d,contratosPrevios:$k,beneficiarios:true,antecedentes:false}')"
}
corte() { ROL=coordinador enviar /proveedores/politica "{\"fechaCorte\":\"$1\",\"maximoTardio\":100000000}"; }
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

# Desde el día 91 de la emergencia (fase 3) la asignación directa pide justificación reforzada (150 caracteres o
# más); sin ella va al supervisor. Ver /cupo/fase.
JUSTIFICACION='Persisten familias damnificadas sin el servicio en el municipio y la modalidad ordinaria tardaría más de un mes; el estudio previo de necesidad y el censo de la UNGRD sustentan la compra.'
asignar() { # actor rubro proveedor municipio ítem cantidad precio acto
  enviar /asignaciones "$(jq -n --argjson a "$1" --argjson r "$2" --argjson p "$3" --arg m "$4" --arg i "$5" \
    --argjson c "$6" --argjson u "$7" --arg o "$8" --arg j "$JUSTIFICACION" \
    '{actorId:$a,rubroId:$r,proveedorId:$p,municipio:$m,item:$i,unidad:"unidad",cantidad:$c,precioUnitario:$u,acto:$o,justificacion:$j}')"
}
# El cooperante no contrata nada: así la demo puede retirar sus $300 M y mostrar un rubro excedido.
ROL=ordenador
asignar "${ids[0]}" "${rubros[0]}" "${proveedores[0]}" 'Pereira, Risaralda' 'Tanques de agua de 2.000 litros' 200 1100000 'Resolución 210 de 2026'
asignar "${ids[0]}" "${rubros[0]}" "${proveedores[1]}" 'Dosquebradas, Risaralda' 'Filtros de agua familiares' 500 120000 'Resolución 214 de 2026'
asignar "${ids[0]}" "${rubros[1]}" "${proveedores[2]}" 'Pereira, Risaralda' 'Kits de techo para vivienda' 150 1200000 'Resolución 221 de 2026'
asignar "${ids[1]}" "${rubros[2]}" "${proveedores[3]}" 'Armenia, Quindío' 'Botiquines comunitarios' 80 450000 'Resolución 225 de 2026'
# Sin precio de referencia, cada contrato espera al supervisor.
ROL=supervisor
for id in $(curl -fsS "$API/alertas" | jq '.[] | select(.estado == "abierta" and .tipo == "sin_referencia") | .id'); do
  enviar "/alertas/$id/liberar" '{"motivo":"justificado","justificacion":"Precio comparado con tres cotizaciones"}'
done
aceptados=$(curl -fsS "$API/asignaciones" | jq '[.[] | select(.estado == "aceptada")] | length')
[ "$aceptados" = 4 ] || echo "Ojo: quedaron $aceptados de 4 contratos aceptados; revisa las alertas." >&2

# Cada etapa lista para probarla de una vez (el tour de la demo pasa por todas). El contrato de
# tanques queda libre para cargarle docs/demo/factura-tanques.xml.
asignaciones=$(curl -fsS "$API/asignaciones")
contrato() { jq --arg i "$1" '.[] | select(.item == $i and .estado == "aceptada") | .id' <<< "$asignaciones"; }

# A Agua le quedan $20 M: este pide $60 M y lo bloquea C1. El intento queda en la auditoría.
bloqueo=$(curl -sS -X POST "$API/asignaciones" -H 'Content-Type: application/json' -H 'X-Rol: ordenador' \
  ${API_TOKEN:+-H "X-Api-Token: $API_TOKEN"} -d "$(jq -n --argjson a "${ids[0]}" --argjson r "${rubros[0]}" --argjson p "${proveedores[0]}" --arg j "$JUSTIFICACION" \
  '{actorId:$a,rubroId:$r,proveedorId:$p,municipio:"Santa Rosa de Cabal, Risaralda",item:"Bolsas de agua potable",unidad:"unidad",cantidad:30000,precioUnitario:2000,acto:"Resolución 233 de 2026",justificacion:$j}')")
[ "$(jq -r .regla <<< "$bloqueo")" = C1 ] || { echo "el contrato de Agua debía bloquearse por C1: $bloqueo" >&2; exit 1; }

factura() { # contrato nit número cufe cantidad precio
  ROL=ordenador enviar /facturas "$(jq -n --argjson a "$1" --arg n "$2" --arg k "$3" --arg c "$4" --argjson q "$5" --argjson u "$6" \
    '{asignacionId:$a,nit:$n,numero:$k,cufe:$c,fecha:"2026-12-01",cantidad:$q,precioUnitario:$u}')"
  curl -fsS "$API/facturas" | jq --arg k "$3" '.[] | select(.numero == $k) | .id'
}
# CUFE inventados: ninguno termina en 0000 (no existe) ni en ffff (anulada).
factura "$(contrato 'Kits de techo para vivienda')" 999000003 TE-310 "$(printf '7ec405a1%.0s' {1..12})" 100 1200000 > /dev/null
lista=$(factura "$(contrato 'Botiquines comunitarios')" 999000004 IN-412 "$(printf 'b0719e5a%.0s' {1..12})" 80 450000)
# El contrato lo pidió el ordenador: el recibido lo confirma el supervisor.
ROL=supervisor enviar "/facturas/$lista/recibido" '{"recibe":"Secretaría de Salud de Armenia","fecha":"2026-12-03","cantidad":80,"soporte":"Acta de entrega 31 de 2026"}'
pendientes=$(curl -fsS "$API/facturas" | jq -c --argjson f "$lista" '[.[] | select(.id == $f) | .pendientes[].motivo]')
[ "$pendientes" = '["Falta llamar a los beneficiarios"]' ] || echo "Ojo: la factura IN-412 no quedó lista para llamar: $pendientes" >&2

# Entregas de ayuda SINTÉTICAS (veredas, hogares y cédulas inventados) con duplicados entre actores.
# Si el módulo beneficiarios está apagado, la demo sigue sin ellas.
curl -fsS -X POST "$API/beneficiarios/demo" -H 'X-Rol: coordinador' ${API_TOKEN:+-H "X-Api-Token: $API_TOKEN"} > /dev/null \
  || echo 'Ojo: no se cargaron las entregas sintéticas (¿MODULE_BENEFICIARIOS=false?).' >&2

echo 'Listo: $1.000 M comprometidos, cuatro rubros, seis proveedores, cuatro contratos y uno bloqueado por C1.'
echo 'Facturas: TE-310 espera el recibido e IN-412 está lista para llamar a los beneficiarios.'
echo 'Las facturas de ejemplo para cargar en la página están en docs/demo/.'
