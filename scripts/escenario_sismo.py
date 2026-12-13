"""Escenario del sismo con datos reales, cargado por la API para que cada paso quede sellado en la auditoría.

Lee los contratos del sismo y los proveedores desde la bodega (módulo analisis, datos abiertos de SECOP y
RUES, solo empresas) y arma: actores (las entidades que más contrataron), sus compromisos (lo que de verdad
contrataron), rubros por tipo de gasto (UNSPSC), proveedores (NIT, matrícula, CIIU y dirección del RUES),
una asignación por contrato y, en los contratos aceptados, las facturas que SECOP II publica en su plan de
pagos, con su número, fecha, valor y CUFE reales. Las reglas del control previo deciden qué pasa y qué queda
en revisión. No inventa nada: ni beneficiarios, ni llamadas, ni reportes ciudadanos, ni recibidos.

En el despliegue lo corre solo el servicio `real` (docker/real) sobre la base principal vacía.

Corre dentro de la red de la API, con la base vacía:
    docker run --rm --network hack_default -v "$PWD/scripts:/s:ro" \
        -v "$PWD/apps/web/public/municipios.json:/m/municipios.json:ro" python:3.13-alpine \
        python -I /s/escenario_sismo.py --api http://api:8080
"""
import argparse
import json
import math
import os
import sys
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
from collections import Counter, defaultdict
from datetime import date

QUIEN = "escenario-sismo@kupo.lumak.co"
ENTIDADES = 5
# Desde el día 91 de la emergencia (fase 3) la asignación directa pide justificación reforzada; ver /cupo/fase.
# Los contratos de más del tope de la fase (U2) quedan bloqueados: es lo que muestra el control por fases.
JUSTIFICACION = ("Contrato de atención del sismo registrado en SECOP II bajo urgencia manifiesta; la entidad lo "
                 "justificó en su acto administrativo y se carga para el control previo del Fondo con datos abiertos.")

RUBROS = [
    ("Obras y reconstrucción", {"72", "30", "22", "95", "40", "31"}),
    ("Gestión y servicios profesionales", {"80", "81", "83", "84", "86", "82"}),
    ("Atención humanitaria", {"93", "50", "90", "53", "52", "56", "48"}),
    ("Transporte, aseo y logística", {"78", "76", "25", "24"}),
    ("Equipos, salud y tecnología", {"43", "42", "41", "51", "85", "44"}),
]
OTROS = "Otros gastos"


def sin_tildes(t):
    return "".join(c for c in unicodedata.normalize("NFD", t or "") if unicodedata.category(c) != "Mn").upper().strip()


class Api:
    def __init__(self, base):
        self.base = base.rstrip("/")

    def _pedir(self, metodo, ruta, cuerpo=None, rol=None, intentos=8):
        datos = None if cuerpo is None else json.dumps(cuerpo).encode()
        cab = {"Remote-User": QUIEN, "Content-Type": "application/json"}
        if rol:
            cab["X-Rol"] = rol
        if os.environ.get("API_TOKEN"):
            cab["X-Api-Token"] = os.environ["API_TOKEN"]
        req = urllib.request.Request(self.base + ruta, data=datos, method=metodo, headers=cab)
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                texto = r.read().decode()
                return r.status, json.loads(texto) if texto else None
        except urllib.error.HTTPError as e:
            # La API limita las escrituras por minuto e IP (LimitesFilter): se espera lo que pide y se repite.
            if e.code == 429 and intentos > 0:
                time.sleep(int(e.headers.get("Retry-After") or 10) + 1)
                return self._pedir(metodo, ruta, cuerpo, rol, intentos - 1)
            texto = e.read().decode()
            try:
                return e.code, json.loads(texto)
            except ValueError:
                return e.code, {"error": texto[:200]}

    def get(self, ruta):
        codigo, cuerpo = self._pedir("GET", ruta)
        if codigo != 200:
            sys.exit(f"GET {ruta} respondió {codigo}: {cuerpo}")
        return cuerpo

    def post(self, ruta, cuerpo, rol):
        return self._pedir("POST", ruta, cuerpo, rol)


def municipios(ruta):
    try:
        with open(ruta, encoding="utf-8") as f:
            filas = json.load(f)
    except (OSError, ValueError):
        return {}
    return {(sin_tildes(m), sin_tildes(d)): f"{m}, {d}" for m, d, *_ in filas}


def rubro_de(unspsc):
    segmento = (unspsc or "")[:2]
    for nombre, segmentos in RUBROS:
        if segmento in segmentos:
            return nombre
    return OTROS


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--api", default="http://api:8080")
    p.add_argument("--municipios", default="/m/municipios.json")
    p.add_argument("--simular", action="store_true", help="arma el plan y lo imprime sin escribir nada")
    p.add_argument("--faltantes", action="store_true", help="reintenta los contratos del plan que no quedaron registrados")
    p.add_argument("--sin-facturas", action="store_true", help="no carga las facturas del plan de pagos de SECOP II")
    p.add_argument("--solo-facturas", action="store_true",
                   help="sobre una base ya cargada: las facturas de SECOP II de los contratos aceptados que aún no las tienen")
    p.add_argument("--nuevos", action="store_true",
                   help="sobre una base ya cargada: solo lo nuevo de la bodega (contratos del sismo de las entidades ya "
                        "cargadas, sus proveedores y las facturas con CUFE de los contratos aceptados). Imprime una línea")
    a = p.parse_args()
    api = Api(a.api)

    if a.nuevos:
        nuevos(api, municipios(a.municipios))
        return

    if a.solo_facturas:
        resumen = defaultdict(int)
        facturas(api, lambda e, c, cuerpo: resumen.__setitem__(f"{e} {c}", resumen[f"{e} {c}"] + 1))
        for clave, n in sorted(resumen.items()):
            print(f"  {clave}: {n}")
        totales(api)
        return

    if api.get("/actores") and not (a.simular or a.faltantes):
        sys.exit("La base ya tiene actores: el escenario se carga sobre una base vacía.")

    contratos = contratos_sismo(api)

    por_entidad = defaultdict(list)
    for c in contratos:
        por_entidad[(c["nit_entidad"], c["entidad"])].append(c)
    con_nit = lambda cs: [c for c in cs if c.get("doc_proveedor") and float(c.get("valor") or 0) >= 1]
    elegidas = sorted(por_entidad.items(), key=lambda kv: -sum(float(c["valor"] or 0) for c in con_nit(kv[1])))
    elegidas = [kv for kv in elegidas if "CAMARA DE COMERCIO" not in sin_tildes(kv[0][1])][:ENTIDADES]

    actores = []
    for (nit, nombre), cs in elegidas:
        total = sum(float(c["valor"] or 0) for c in cs)
        actores.append({"nit": nit, "nombre": nombre.strip("* "), "total": int(round(total)), "contratos": con_nit(cs), "n": len(cs)})
    asignables = [c for x in actores for c in x["contratos"]]
    total = sum(x["total"] for x in actores)

    por_rubro = defaultdict(int)
    for c in asignables:
        por_rubro[rubro_de(c["unspsc"])] += int(float(c["valor"]))
    rubros = []
    for nombre in [n for n, _ in RUBROS] + [OTROS]:
        if por_rubro[nombre]:
            pb = min(10000, math.ceil(por_rubro[nombre] * 10000 / total / 100) * 100)
            rubros.append({"nombre": nombre, "pb": pb})
    while sum(r["pb"] for r in rubros) > 10000:
        max(rubros, key=lambda r: r["pb"])["pb"] -= 100

    nits = sorted({c["doc_proveedor"] for c in asignables})
    proveedores = {}
    for nit in nits:
        codigo, d = api._pedir("GET", f"/analisis/proveedores/{urllib.parse.quote(nit)}")
        if codigo == 200 and d.get("proveedor"):
            proveedores[nit] = d["proveedor"]
    ciius = defaultdict(set)
    for c in asignables:
        pr = proveedores.get(c["doc_proveedor"])
        if pr and pr.get("ciiu"):
            ciius[rubro_de(c["unspsc"])].add(pr["ciiu"][:2])

    print(f"Plan: {len(actores)} actores, ${total:,} comprometidos, {len(rubros)} rubros, "
          f"{len(proveedores)} de {len(nits)} proveedores en el RUES, {len(asignables)} contratos.")
    for r in rubros:
        print(f"  rubro {r['nombre']}: {r['pb'] / 100:.0f} % · CIIU {','.join(sorted(ciius[r['nombre']])) or '-'}")
    if a.simular:
        return

    mapa = municipios(a.municipios)
    if a.faltantes:
        registradas = {x["acto"] for x in api.get("/asignaciones")}
        ids_actor = {x["nombre"]: x["id"] for x in api.get("/actores")}
        ids_rubro = {r["nombre"]: r["id"] for r in api.get("/cuadre")["rubros"]}
        ids_prov = {p["nit"]: p["id"] for p in api.get("/proveedores")}
        for x in actores:
            for c in x["contratos"]:
                acto = f"{c['sistema']} {c['id_contrato']}"
                if acto in registradas:
                    continue
                municipio = mapa.get((sin_tildes(c.get("municipio")), sin_tildes(c.get("departamento"))),
                                     (c.get("municipio") or "Sin municipio").title())
                cuerpo = {"actorId": ids_actor[x["nombre"]], "rubroId": ids_rubro[rubro_de(c["unspsc"])],
                          "proveedorId": ids_prov.get(c["doc_proveedor"]), "municipio": municipio,
                          "item": " ".join((c.get("objeto") or "Contrato del sismo").split())[:180], "unidad": "contrato",
                          "cantidad": 1, "precioUnitario": int(float(c["valor"])), "acto": acto,
                          "justificacion": JUSTIFICACION}
                codigo, r = api.post("/asignaciones", cuerpo, "ordenador")
                print(f"  {acto}: {codigo} {r.get('codigo') if isinstance(r, dict) else ''} {r.get('error', '') if isinstance(r, dict) else ''} {r.get('estado', '') if isinstance(r, dict) else ''}")
        return
    hoy = date.today().isoformat()
    resumen = defaultdict(int)

    def anota(etiqueta, codigo, cuerpo):
        clave = f"{etiqueta} {codigo}" + (f" {cuerpo.get('codigo')}" if isinstance(cuerpo, dict) and cuerpo.get("codigo") else "")
        resumen[clave] += 1
        return cuerpo

    anota("política", *api.post("/proveedores/politica", {"fechaCorte": "2026-12-31", "maximoTardio": 100_000_000}, "coordinador"))
    for x in actores:
        codigo, cuerpo = api.post("/actores", {"nombre": x["nombre"], "tipo": "publico"}, "coordinador")
        x["id"] = anota("actor", codigo, cuerpo)["id"]
        codigo, cuerpo = api.post("/compromisos", {"actorId": x["id"], "valor": x["total"],
                                                   "respaldo": f"Contratado en SECOP por el sismo: {x['n']} contratos (datos abiertos)"}, "ordenador")
        comp = anota("compromiso", codigo, cuerpo)["id"]
        anota("verificación", *api.post(f"/compromisos/{comp}/verificar", {}, "coordinador"))
    for r in rubros:
        anota("rubro", *api.post("/rubros", {"nombre": r["nombre"], "porcentajePb": r["pb"],
                                             "ciiu": ",".join(sorted(ciius[r["nombre"]])) or "00"}, "coordinador"))
    ids_rubro = {r["nombre"]: r["id"] for r in api.get("/cuadre")["rubros"]}

    for nit, pr in proveedores.items():
        anota("proveedor", *api.post("/proveedores", {
            "nit": nit, "razonSocial": pr["nombre"], "fechaCreacion": pr.get("fecha_matricula") or "2000-01-01",
            "ciiu": pr.get("ciiu") or "0000", "direccion": (pr.get("direccion") or "Sin dirección en el RUES")[:200],
            "contratosPrevios": max(0, int(pr.get("n_contratos") or 1) - 1), "beneficiarios": True, "antecedentes": False}, "ordenador"))
    ids_prov = {p["nit"]: p["id"] for p in api.get("/proveedores")}

    for x in actores:
        for c in sorted(x["contratos"], key=lambda c: c.get("fecha_firma") or ""):
            prov = ids_prov.get(c["doc_proveedor"])
            if not prov:
                resumen["asignación sin proveedor en el RUES"] += 1
                continue
            municipio = mapa.get((sin_tildes(c.get("municipio")), sin_tildes(c.get("departamento"))),
                                 (c.get("municipio") or "Sin municipio").title())
            anota("asignación", *api.post("/asignaciones", {
                "actorId": x["id"], "rubroId": ids_rubro[rubro_de(c["unspsc"])], "proveedorId": prov,
                "municipio": municipio, "item": " ".join((c.get("objeto") or "Contrato del sismo").split())[:180], "unidad": "contrato",
                "cantidad": 1, "precioUnitario": int(float(c["valor"])), "acto": f"{c['sistema']} {c['id_contrato']}",
                "justificacion": JUSTIFICACION}, "ordenador"))

    if not a.sin_facturas:
        facturas(api, anota)

    print("Resultado:")
    for clave, n in sorted(resumen.items()):
        print(f"  {clave}: {n}")
    totales(api)
    print("Cadena:", api.get("/ledger/verify"))


def contratos_sismo(api):
    contratos = []
    for offset in range(0, 5000, 200):
        pagina = api.get(f"/analisis/sismo?limit=200&offset={offset}")["contratos"]
        contratos += pagina
        if len(pagina) < 200:
            break
    return contratos


def nuevos(api, mapa):
    """La pasada incremental que repite el servicio `real` cada SYNC_MINUTOS (docker/real/cargar.py).

    Solo agrega lo que apareció en la bodega desde la última pasada, y solo si es real: los contratos del sismo de las
    entidades que ya están cargadas (no suma entidades ni rubros ni compromisos), su proveedor si está en el RUES, y
    las facturas con CUFE de SECOP II de los contratos aceptados. Lo ya registrado se reconoce por el acto
    («SECOP II <id>») y por el CUFE, así que correrla dos veces no duplica nada. Cada escritura pasa por la API: se
    sella y los navegadores se enteran por /vivo. Las reglas deciden igual que en la carga inicial: un contrato que no
    cabe en el compromiso de la entidad queda bloqueado, y eso es lo que se muestra.
    """
    actores = api.get("/actores")
    if not actores:
        print("sin novedades: la base no tiene actores (falta la carga inicial)")
        return
    # La API lista hasta 500: con la lista cortada, lo viejo parecería nuevo y se duplicaría.
    # ponytail: paginar /asignaciones y /facturas cuando la base real pase de 500.
    if max(len(api.get("/asignaciones")), len(api.get("/facturas"))) >= 500:
        sys.exit("la base llegó a 500 contratos o facturas: no se sincroniza para no duplicar")
    ids_actor = {sin_tildes(x["nombre"]): x["id"] for x in actores}
    ids_rubro = {r["nombre"]: r["id"] for r in api.get("/cuadre")["rubros"]}
    registradas = {x.get("acto") for x in api.get("/asignaciones")}
    ids_prov = {p["nit"]: p["id"] for p in api.get("/proveedores")}
    cuenta, omitidos = Counter(), Counter()

    pendientes = []
    for c in contratos_sismo(api):
        actor = ids_actor.get(sin_tildes((c.get("entidad") or "").strip("* ")))
        acto = f"{c['sistema']} {c['id_contrato']}"
        if actor is None or acto in registradas or not c.get("doc_proveedor") or float(c.get("valor") or 0) < 1:
            continue
        if rubro_de(c["unspsc"]) not in ids_rubro:
            omitidos["sin rubro"] += 1   # un tipo de gasto que no se cargó: no se inventa un rubro ni se mueven puntos
            continue
        pendientes.append((actor, acto, c))

    for _, _, c in pendientes:
        nit = c["doc_proveedor"]
        if nit in ids_prov:
            continue
        codigo, d = api._pedir("GET", f"/analisis/proveedores/{urllib.parse.quote(nit)}")
        pr = d.get("proveedor") if codigo == 200 and isinstance(d, dict) else None
        if not pr:
            ids_prov[nit] = None   # no está en el RUES: sus contratos no se cargan
            continue
        codigo, r = api.post("/proveedores", {
            "nit": nit, "razonSocial": pr["nombre"], "fechaCreacion": pr.get("fecha_matricula") or "2000-01-01",
            "ciiu": pr.get("ciiu") or "0000", "direccion": (pr.get("direccion") or "Sin dirección en el RUES")[:200],
            "contratosPrevios": max(0, int(pr.get("n_contratos") or 1) - 1), "beneficiarios": True, "antecedentes": False},
            "ordenador")
        ids_prov[nit] = r.get("id") if codigo in (200, 201) and isinstance(r, dict) else None
        cuenta["proveedores" if ids_prov[nit] else "proveedores con error"] += 1

    for actor, acto, c in sorted(pendientes, key=lambda t: t[2].get("fecha_firma") or ""):
        prov = ids_prov.get(c["doc_proveedor"])
        if not prov:
            omitidos["sin RUES"] += 1
            continue
        municipio = mapa.get((sin_tildes(c.get("municipio")), sin_tildes(c.get("departamento"))),
                             (c.get("municipio") or "Sin municipio").title())
        codigo, r = api.post("/asignaciones", {
            "actorId": actor, "rubroId": ids_rubro[rubro_de(c["unspsc"])], "proveedorId": prov, "municipio": municipio,
            "item": " ".join((c.get("objeto") or "Contrato del sismo").split())[:180], "unidad": "contrato",
            "cantidad": 1, "precioUnitario": int(float(c["valor"])), "acto": acto, "justificacion": JUSTIFICACION}, "ordenador")
        cuenta[f"contratos {r.get('estado')}" if isinstance(r, dict) and r.get("estado") else f"contratos con error {codigo}"] += 1

    def anota(etiqueta, codigo, cuerpo):
        if etiqueta.startswith("factura"):
            cuenta["facturas" if codigo in (200, 201) else f"facturas con error {codigo}"] += 1
        else:
            omitidos[etiqueta] += 1   # pagos sin CUFE válido o contratos sin detalle: se repiten en cada pasada

    facturas(api, anota)
    linea = "sin novedades" if not cuenta else "nuevos: " + ", ".join(f"{k} {n}" for k, n in sorted(cuenta.items()))
    if omitidos:
        linea += " (omitidos: " + ", ".join(f"{k} {n}" for k, n in sorted(omitidos.items())) + ")"
    print(linea)


def facturas(api, anota):
    """Facturas reales de SECOP II (fact_pago: número, fecha, valor y CUFE) de cada contrato aceptado.

    Solo hay contratos aceptados cuando pasaron todas las reglas o el supervisor liberó su alerta: el script no decide
    por el supervisor. Pasan por las mismas reglas que cualquier factura: el CUFE en la DIAN, el NIT del proveedor y el
    saldo del contrato (F2). Como ya se cobraron en SECOP, quedan con esa alerta y el pago retenido: es lo que muestran
    los datos. Un CUFE ya registrado no se vuelve a mandar.
    """
    nit_de = {p["id"]: p["nit"] for p in api.get("/proveedores")}
    ya = {f.get("cufe") for f in api.get("/facturas")}
    for asig in api.get("/asignaciones"):
        acto = asig.get("acto") or ""
        if asig.get("estado") != "aceptada" or not acto.startswith("SECOP II ") or asig.get("proveedorId") not in nit_de:
            continue
        codigo, d = api._pedir("GET", "/analisis/contratos/" + urllib.parse.quote(acto.removeprefix("SECOP II ")))
        if codigo != 200 or not isinstance(d, dict):
            anota("contrato sin detalle en la bodega", codigo, None)
            continue
        for pago in sorted(d.get("pagos") or [], key=lambda x: x.get("fecha_emision") or ""):
            cufe = (pago.get("cufe") or "").strip().lower()
            valor = int(float(pago.get("valor_total") or 0))
            if cufe in ya:
                continue
            if len(cufe) != 96 or valor < 1 or not pago.get("fecha_emision") or not pago.get("numero_factura"):
                anota("pago sin CUFE válido", 0, None)
                continue
            codigo, f = api.post("/facturas", {
                "asignacionId": asig["id"], "nit": nit_de[asig["proveedorId"]], "numero": str(pago["numero_factura"])[:60],
                "cufe": cufe, "fecha": str(pago["fecha_emision"])[:10], "cantidad": 1, "precioUnitario": valor,
                "maquinas": None, "dias": None}, "ordenador")
            estado = f" {f.get('estado')}{' ' + f['regla'] if f.get('regla') else ''}" if isinstance(f, dict) and f.get("estado") else ""
            anota("factura" + estado, codigo, f)


def totales(api):
    """Lo que quedó en la base, contado por la API."""
    estados = lambda filas: ", ".join(f"{k} {v}" for k, v in sorted(Counter(f.get("estado") for f in filas).items()))
    asignaciones, facturas_ = api.get("/asignaciones"), api.get("/facturas")
    print(f"Cargado: {len(api.get('/actores'))} actores, {len(api.get('/cuadre')['rubros'])} rubros, "
          f"{len(api.get('/proveedores'))} proveedores ({estados(api.get('/proveedores'))}), "
          f"{len(asignaciones)} asignaciones ({estados(asignaciones)}), {len(facturas_)} facturas ({estados(facturas_)}).")


if __name__ == "__main__":
    main()
