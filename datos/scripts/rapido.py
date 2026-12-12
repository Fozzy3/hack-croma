# Corte rápido por la API de datos.gov.co (solo desde el sismo) mientras termina la descarga completa.
# Renombra columnas de la API a los nombres de la descarga masiva para que construir_core.py sirva igual.
import duckdb, os, sys, urllib.parse, subprocess
D = os.path.expanduser('~/govtech/data'); R = f'{D}/parquet_rapido'; TMP = '/var/tmp/govtech_csv'
JOBS = {
  'secop2_contratos': ('jbjy-vk9h', "fecha_de_firma >= '2026-08-10T00:00:00'", {
      'justificacion_modalidad_de': 'justificacion_modalidad_de_contratacion',
      'sistema_general_de_regal_as': 'sistema_general_de_regalias',
      'recursos_propios_alcald_as_gobernaciones_y_resguardos_ind_genas_': 'recursos_propios_alcaldias_y_gobernaciones',
      'recursos_propios': 'otros_recursos_especie_privados_cooperacion_propios_entidades_autonomas'}),
  'secop2_facturas': ('ibyt-yi2f', "fecha_factura >= '2026-08-10T00:00:00'", {}),
  'secop2_plan_pagos': ('uymx-8p3j', "fecha_de_emision >= '2026-08-10T00:00:00'", {'obligado_a_facturar_electr': 'obligado_a_facturar_electronicamente'}),
  'secop2_procesos': ('p6dx-8zbt', "fecha_de_publicacion_del >= '2026-08-10T00:00:00'", {
      'fecha_de_publicacion_del': 'fecha_de_publicacion_del_proceso', 'justificaci_n_modalidad_de': 'justificacion_modalidad_de_contratacion',
      'proveedores_que_manifestaron': 'proveedores_que_manifestaron_interes', 'proveedores_unicos_con': 'proveedores_unicos_con_respuestas',
      'nombre_del_proveedor': 'nombre_del_proveedor_adjudicado', 'descripci_n_del_procedimiento': 'descripcion_del_procedimiento'}),
}
for n in (sys.argv[1:] or JOBS):
    rid, where, ren = JOBS[n]
    csv = f'{TMP}/{n}.rapido.csv'
    url = f'https://www.datos.gov.co/resource/{rid}.csv?' + urllib.parse.urlencode({'$where': where, '$limit': 2000000})
    if not os.path.exists(csv):
      subprocess.run(['curl', '-sSfL', '--retry', '8', '--retry-all-errors', '--retry-delay', '15', '-o', csv + '.part', url], check=True)
      os.rename(csv + '.part', csv)
    c = duckdb.connect()
    cols = c.sql(f"SELECT * FROM read_csv('{csv}', all_varchar=true, normalize_names=true, max_line_size=20000000) LIMIT 0").columns
    sel = ', '.join(f'"{x}" AS "{ren.get(x, x)}"' for x in cols)
    c.execute(f"COPY (SELECT {sel} FROM read_csv('{csv}', all_varchar=true, normalize_names=true, ignore_errors=true, max_line_size=20000000)) TO '{R}/{n}.parquet' (FORMAT parquet, COMPRESSION zstd)")
    print(n, c.execute(f"SELECT count(*) FROM '{R}/{n}.parquet'").fetchone()[0], flush=True)
    os.remove(csv)
