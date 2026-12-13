# Actualización silenciosa de la bodega: trae de datos.gov.co solo lo que cambió en SECOP II desde la última
# corrida, lo transforma con las mismas reglas de construir_core.py (anonimización incluida) y reemplaza esas
# filas en la nube por llave. Después refresca las vistas materializadas de mart.
#
#   python3 scripts/actualizar.py            (lo corre cron; ver el final de este archivo)
#
# Los contratos se filtran por `ultima_actualizacion` y los procesos por `fecha_de_ultima_publicaci`
# (SECOP republica los datasets enteros cada día, así que :updated_at no sirve ahí); facturas y plan de
# pagos sí cambian por fila y van por :updated_at. Cada corrida vuelve a pedir un día de más: el reemplazo
# por llave hace que repetir filas no duplique nada.
import datetime as dt, duckdb, json, os, subprocess, sys, time, urllib.parse

sys.path.insert(0, os.path.dirname(__file__))
D = os.path.expanduser('~/govtech/data')
FULL, DELTA, TMP = f'{D}/parquet', f'{D}/parquet_delta', '/var/tmp/govtech_csv'
ESTADO = f'{D}/logs/actualizar.json'
LOCAL = f'{D}/core_delta.duckdb'

# dataset -> (id Socrata, campo de cambio, renombres API -> descarga masiva, tabla de core)
JOBS = {
    'secop2_contratos': ('jbjy-vk9h', 'ultima_actualizacion', {
        'justificacion_modalidad_de': 'justificacion_modalidad_de_contratacion',
        'sistema_general_de_regal_as': 'sistema_general_de_regalias',
        'recursos_propios_alcald_as_gobernaciones_y_resguardos_ind_genas_': 'recursos_propios_alcaldias_y_gobernaciones',
        'recursos_propios': 'otros_recursos_especie_privados_cooperacion_propios_entidades_autonomas'}, 'fact_contrato'),
    'secop2_procesos': ('p6dx-8zbt', 'fecha_de_ultima_publicaci', {
        'fecha_de_publicacion_del': 'fecha_de_publicacion_del_proceso',
        'fecha_de_ultima_publicaci': 'fecha_de_ultima_publicacion',
        'justificaci_n_modalidad_de': 'justificacion_modalidad_de_contratacion',
        'proveedores_que_manifestaron': 'proveedores_que_manifestaron_interes',
        'proveedores_unicos_con': 'proveedores_unicos_con_respuestas',
        'nombre_del_proveedor': 'nombre_del_proveedor_adjudicado',
        'descripci_n_del_procedimiento': 'descripcion_del_procedimiento'}, 'fact_proceso'),
    'secop2_facturas': ('ibyt-yi2f', ':updated_at', {}, 'fact_factura'),
    'secop2_plan_pagos': ('uymx-8p3j', ':updated_at', {'obligado_a_facturar_electr': 'obligado_a_facturar_electronicamente'}, 'fact_pago'),
}
# Lo que construir_core pide además para esas tablas: va vacío, con el esquema de la descarga completa.
VACIOS = ['secop1_procesos']
MVS = ['v_ruta_del_dinero', 'v_factura_duplicada', 'v_cufe_duplicado', 'v_concentracion_proveedor', 'v_precio_atipico',
       'mv_direccion_proveedor']


def log(*a):
    print(dt.datetime.now().strftime('%F %T'), *a, flush=True)


def main():
    os.makedirs(DELTA, exist_ok=True); os.makedirs(TMP, exist_ok=True)
    estado = json.load(open(ESTADO)) if os.path.exists(ESTADO) else {}
    inicio = dt.datetime.now()
    c = duckdb.connect()
    tablas = []
    for n, (rid, campo, ren, tabla) in JOBS.items():
        desde = estado.get(n) or (inicio - dt.timedelta(days=3)).strftime('%Y-%m-%dT00:00:00')
        where = f"{campo} > '{desde}'"
        csv = f'{TMP}/{n}.delta.csv'
        url = f'https://www.datos.gov.co/resource/{rid}.csv?' + urllib.parse.urlencode({'$where': where, '$limit': 2000000})
        subprocess.run(['curl', '-sSfL', '--retry', '6', '--retry-all-errors', '--retry-delay', '15', '-o', csv, url], check=True)
        cols_api = c.sql(f"SELECT * FROM read_csv('{csv}', all_varchar=true, normalize_names=true, max_line_size=20000000) LIMIT 0").columns
        cols_full = c.sql(f"SELECT * FROM read_parquet('{FULL}/{n}.parquet') LIMIT 0").columns
        api = {ren.get(x, x): x for x in cols_api}
        # mismas columnas y en el mismo orden que la descarga completa; lo que la API no trae va nulo
        sel = ', '.join(f'"{api[x]}" AS "{x}"' if x in api else f'NULL::VARCHAR AS "{x}"' for x in cols_full)
        c.execute(f"COPY (SELECT {sel} FROM read_csv('{csv}', all_varchar=true, normalize_names=true, ignore_errors=true, "
                  f"max_line_size=20000000)) TO '{DELTA}/{n}.parquet' (FORMAT parquet, COMPRESSION zstd)")
        k = c.execute(f"SELECT count(*) FROM '{DELTA}/{n}.parquet'").fetchone()[0]
        os.remove(csv)
        log(f'{n}: {k} filas cambiadas desde {desde}')
        if k:
            tablas.append(tabla)
        # un día de solape: SECOP publica con rezago y el reemplazo por llave tolera repetir
        estado[n] = (inicio - dt.timedelta(days=1)).strftime('%Y-%m-%dT%H:%M:%S')
    for v in VACIOS:
        c.execute(f"COPY (SELECT * FROM read_parquet('{FULL}/{v}.parquet') LIMIT 0) TO '{DELTA}/{v}.parquet' (FORMAT parquet)")

    if tablas:
        if os.path.exists(LOCAL):
            os.remove(LOCAL)
        env = dict(os.environ, PARQUET_DIR=DELTA, INCREMENTAL='1', CORE_LOCAL=LOCAL)
        r = subprocess.run([sys.executable, os.path.join(os.path.dirname(__file__), 'construir_core.py'), *tablas],
                           env=env, capture_output=True, text=True)
        for linea in r.stdout.splitlines():
            if 'filas al día' in linea:
                log(linea)
        if r.returncode:
            log('construir_core falló:', r.stderr.strip().splitlines()[-1:] or r.returncode)
            sys.exit(1)
        from pg import connect
        pg = connect()
        for mv in MVS:
            t = time.time()
            try:
                pg.execute(f"CALL postgres_execute('pg', 'REFRESH MATERIALIZED VIEW mart.{mv}')")
                log(f'mart.{mv} al día en {time.time() - t:.0f}s')
            except Exception as e:
                log(f'mart.{mv} no se refrescó: {str(e).splitlines()[0][:160]}')
    else:
        log('nada nuevo en SECOP II')
    json.dump(estado, open(ESTADO, 'w'), indent=1)


if __name__ == '__main__':
    main()

# cron (cada 6 horas, sin solaparse):
#   15 */6 * * * cd ~/govtech && flock -n data/logs/actualizar.lock python3 scripts/actualizar.py >> data/logs/actualizar.log 2>&1
