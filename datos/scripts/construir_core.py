# Construye pg.core.* desde los Parquet locales usando DuckDB (conversiones tolerantes a datos sucios).
# Uso: construir_core.py [tabla ...]   (sin args: todas las que tengan sus parquet disponibles)
import sys, os, time
sys.path.insert(0, os.path.dirname(__file__)); from pg import connect
P = os.environ.get('PARQUET_DIR') or os.path.expanduser('~/govtech/data/parquet')
c = connect()
c.execute("SET memory_limit='20GB'; SET preserve_insertion_order=false; SET threads=2; SET temp_directory='/var/tmp/govtech_csv/duck_tmp'")
for s in ['core', 'mart', 'app']:
    c.execute(f"CALL postgres_execute('pg', 'CREATE SCHEMA IF NOT EXISTS {s}')")

def have(*names): return all(os.path.exists(f'{P}/{n}.parquet') for n in names)
def src(n): return f"read_parquet('{P}/{n}.parquet')"

# macros de limpieza
c.execute(r"""
CREATE OR REPLACE MACRO num(x) AS TRY_CAST(NULLIF(regexp_replace(trim(x), '[^0-9.\-]', '', 'g'), '') AS DECIMAL(24,2));
CREATE OR REPLACE MACRO int_(x) AS TRY_CAST(NULLIF(regexp_replace(trim(x), '[^0-9\-]', '', 'g'), '') AS BIGINT);
CREATE OR REPLACE MACRO d_us(x) AS CAST(COALESCE(TRY_STRPTIME(x, '%m/%d/%Y %I:%M:%S %p'), TRY_STRPTIME(x, '%m/%d/%Y'), TRY_CAST(left(x, 19) AS TIMESTAMP)) AS DATE);
CREATE OR REPLACE MACRO d_co(x) AS CAST(COALESCE(TRY_STRPTIME(x, '%d/%m/%Y'), TRY_STRPTIME(x, '%d/%m/%Y %I:%M:%S %p')) AS DATE);
CREATE OR REPLACE MACRO d_iso(x) AS CAST(COALESCE(TRY_CAST(left(x, 19) AS TIMESTAMP), TRY_STRPTIME(x, '%m/%d/%Y %I:%M:%S %p'), TRY_STRPTIME(x, '%m/%d/%Y')) AS DATE);
CREATE OR REPLACE MACRO txt(x) AS CASE WHEN x IS NULL OR upper(trim(x)) IN ('','NO DEFINIDO','NO DEFINIDA','N/D','NA','N/A','NULL','NO APLICA','SIN DESCRIPCION') THEN NULL ELSE trim(x) END;
CREATE OR REPLACE MACRO doc0(x) AS NULLIF(ltrim(regexp_replace(coalesce(x,''), '[^0-9]', '', 'g'), '0'), '');
CREATE OR REPLACE MACRO doc(x) AS CASE WHEN length(doc0(x)) = 10 AND left(doc0(x),1) IN ('8','9') THEN left(doc0(x), 9) ELSE doc0(x) END;
CREATE OR REPLACE MACRO up(x) AS upper(strip_accents(trim(x)));
-- Ley 1581 / docs/legal.md: a la nube solo van empresas. NIT de empresa = 9 dígitos que empiezan por 8 o 9.
CREATE OR REPLACE MACRO nit_ok(x) AS CASE WHEN length(doc(x)) = 9 AND left(doc(x),1) IN ('8','9') THEN doc(x) END;
CREATE OR REPLACE MACRO empresa(tipo, x) AS CASE
  WHEN up(tipo) LIKE 'NIT%' AND up(tipo) NOT LIKE '%NATURAL%' THEN nit_ok(x)
  WHEN tipo IS NULL OR up(tipo) IN ('OTRO', 'NO DEFINIDO', 'SOCIEDADES EXTRANJERAS') THEN nit_ok(x) END;
-- nombre de organización (para contratos sin tipo de documento: uniones temporales, consorcios, etc.)
CREATE OR REPLACE MACRO es_org(n) AS regexp_matches(up(coalesce(n,'')), '(^|[^A-Z])(UT|U\.T\.?|UNION TEMPORAL|CONSORCIO|S\.?A\.?S\.?|S\.?A\.?|LTDA|E\.?S\.?P\.?|FUNDACION|ASOCIACION|CORPORACION|COOPERATIVA|COMISION|FEDERACION|EMPRESA|SOCIEDAD|INSTITUTO|UNIVERSIDAD|CAJA DE COMPENSACION|COMPANIA|GROUP|INC|LLC)([^A-Z]|$)');
CREATE OR REPLACE MACRO nombre_org(tipo, x, n) AS CASE
  WHEN empresa(tipo, x) IS NOT NULL THEN txt(n)
  WHEN (tipo IS NULL OR up(tipo) IN ('OTRO', 'NO DEFINIDO', 'SOCIEDADES EXTRANJERAS')) AND es_org(n) THEN txt(n)
  ELSE 'Persona natural' END;
""")

T = {}  # nombre -> (requisitos, SQL)

T['fact_contrato'] = (('secop2_contratos', 'secop1_procesos'), f"""
WITH s2 AS (
  SELECT id_contrato, 'SECOP II' AS sistema, doc(nit_entidad) AS nit_entidad, txt(nombre_entidad) AS entidad,
         txt(orden) AS orden_entidad, txt(sector) AS sector, up(departamento) AS departamento, up(txt(ciudad)) AS municipio,
         empresa(tipodocproveedor, documento_proveedor) AS doc_proveedor, nombre_org(tipodocproveedor, documento_proveedor, proveedor_adjudicado) AS proveedor, txt(tipodocproveedor) AS tipo_doc_proveedor,
         txt(modalidad_de_contratacion) AS modalidad, txt(justificacion_modalidad_de_contratacion) AS justificacion,
         txt(tipo_de_contrato) AS tipo_contrato, txt(estado_contrato) AS estado,
         coalesce(txt(objeto_del_contrato), txt(descripcion_del_proceso)) AS objeto,
         regexp_extract(codigo_de_categoria_principal, '([0-9]{{8}})', 1) AS unspsc,
         d_us(fecha_de_firma) AS fecha_firma, d_us(fecha_de_inicio_del_contrato) AS fecha_inicio, d_us(fecha_de_fin_del_contrato) AS fecha_fin,
         num(valor_del_contrato) AS valor, num(valor_facturado) AS valor_facturado, num(valor_pagado) AS valor_pagado,
         NULL::DECIMAL(24,2) AS valor_adiciones, int_(dias_adicionados) AS dias_adicionados,
         txt(origen_de_los_recursos) AS origen_recursos, txt(proceso_de_compra) AS id_portafolio,
         coalesce(regexp_extract(urlproceso, '(https?://[^"'' ]+)', 1), urlproceso) AS url
  FROM {src('secop2_contratos')}
), s1raw AS (
  SELECT id_adjudicacion, ultima_actualizacion, nit_de_la_entidad, nombre_entidad, orden_entidad, departamento_entidad, municipio_entidad, identificacion_del_contratista, nom_razon_social_contratista, tipo_identifi_del_contratista, modalidad_de_contratacion, causal_de_otras_formas_de_contratacion_directa, tipo_de_contrato, estado_del_proceso, objeto_del_contrato_a_la_firma, detalle_del_objeto_a_contratar, id_clase, fecha_de_firma_del_contrato, fecha_ini_ejec_contrato, fecha_fin_ejec_contrato, cuantia_contrato, valor_total_de_adiciones, tiempo_adiciones_en_dias, ruta_proceso_en_secop_i FROM {src('secop1_procesos')}
  {"UNION ALL SELECT id_adjudicacion, ultima_actualizacion, nit_de_la_entidad, nombre_entidad, orden_entidad, departamento_entidad, municipio_entidad, identificacion_del_contratista, nom_razon_social_contratista, tipo_identifi_del_contratista, modalidad_de_contratacion, causal_de_otras_formas_de_contratacion_directa, tipo_de_contrato, estado_del_proceso, objeto_del_contrato_a_la_firma, detalle_del_objeto_a_contratar, id_clase, fecha_de_firma_del_contrato, fecha_ini_ejec_contrato, fecha_fin_ejec_contrato, cuantia_contrato, valor_total_de_adiciones, tiempo_adiciones_en_dias, ruta_proceso_en_secop_i FROM " + src('secop1_procesos_hist') if have('secop1_procesos_hist') else ''}
), s1 AS (
  SELECT 'S1-' || id_adjudicacion AS id_contrato, 'SECOP I' AS sistema, doc(nit_de_la_entidad), txt(nombre_entidad),
         txt(orden_entidad), NULL, up(departamento_entidad), up(txt(municipio_entidad)),
         empresa(tipo_identifi_del_contratista, identificacion_del_contratista), nombre_org(tipo_identifi_del_contratista, identificacion_del_contratista, nom_razon_social_contratista), txt(tipo_identifi_del_contratista),
         txt(modalidad_de_contratacion), txt(causal_de_otras_formas_de_contratacion_directa),
         txt(tipo_de_contrato), txt(estado_del_proceso),
         coalesce(txt(objeto_del_contrato_a_la_firma), txt(detalle_del_objeto_a_contratar)),
         CASE WHEN length(id_clase) >= 6 THEN rpad(id_clase, 8, '0') END,
         d_co(fecha_de_firma_del_contrato), d_co(fecha_ini_ejec_contrato), d_co(fecha_fin_ejec_contrato),
         num(cuantia_contrato), NULL, NULL,
         num(valor_total_de_adiciones), int_(tiempo_adiciones_en_dias),
         NULL, NULL, txt(ruta_proceso_en_secop_i)
  FROM s1raw
  WHERE txt(id_adjudicacion) IS NOT NULL AND id_adjudicacion <> '0'
  QUALIFY row_number() OVER (PARTITION BY id_adjudicacion ORDER BY ultima_actualizacion DESC NULLS LAST) = 1
)
SELECT *, NULLIF(regexp_extract(url, 'noticeUID=([A-Za-z0-9.]+)', 1), '') AS notice_uid FROM (
  SELECT * FROM s2 QUALIFY row_number() OVER (PARTITION BY id_contrato) = 1
  UNION ALL SELECT * FROM s1
)
""")

T['fact_proceso'] = (('secop2_procesos',), f"""
SELECT id_del_proceso AS id_proceso, txt(id_del_portafolio) AS id_portafolio, txt(id_contrato) AS id_contrato,
       doc(nit_entidad) AS nit_entidad, txt(entidad) AS entidad, up(departamento_entidad) AS departamento,
       txt(modalidad_de_contratacion) AS modalidad, txt(tipo_de_contrato) AS tipo_contrato,
       txt(estado_del_procedimiento) AS estado, txt(adjudicado) AS adjudicado,
       d_us(fecha_de_publicacion_del_proceso) AS fecha_publicacion, d_us(fecha_adjudicacion) AS fecha_adjudicacion,
       num(precio_base) AS precio_base, num(valor_total_adjudicacion) AS valor_adjudicado,
       int_(proveedores_invitados) AS invitados, int_(proveedores_que_manifestaron_interes) AS interesados,
       int_(respuestas_al_procedimiento) AS respuestas, int_(proveedores_unicos_con_respuestas) AS oferentes_unicos,
       nit_ok(nit_del_proveedor_adjudicado) AS doc_proveedor, CASE WHEN nit_ok(nit_del_proveedor_adjudicado) IS NOT NULL THEN txt(nombre_del_proveedor_adjudicado) END AS proveedor,
       regexp_extract(codigo_principal_de_categoria, '([0-9]{{8}})', 1) AS unspsc,
       NULLIF(regexp_extract(urlproceso, 'noticeUID=([A-Za-z0-9.]+)', 1), '') AS notice_uid,
       coalesce(regexp_extract(urlproceso, '(https?://[^"'' ]+)', 1), urlproceso) AS url
FROM {src('secop2_procesos')}
QUALIFY row_number() OVER (PARTITION BY id_del_proceso) = 1
""")

T['fact_fuente'] = (('secop2_contratos', 'secop1_origen_recursos'), f"""
WITH s2 AS (
  SELECT id_contrato, unnest(['Presupuesto General de la Nación','Sistema General de Participaciones','Sistema General de Regalías',
                              'Recursos propios territoriales','Recursos de crédito','Otros: privados, cooperación, propios']) AS fuente,
         unnest([num(presupuesto_general_de_la_nacion_pgn), num(sistema_general_de_participaciones), num(sistema_general_de_regalias),
                 num(recursos_propios_alcaldias_y_gobernaciones), num(recursos_de_credito),
                 num(otros_recursos_especie_privados_cooperacion_propios_entidades_autonomas)]) AS valor,
         NULL AS bpin, 'SECOP II' AS sistema
  FROM {src('secop2_contratos')}
)
SELECT * FROM s2 WHERE valor > 0
UNION ALL
SELECT 'S1-' || id_adjudicacion, txt(orig_rec_nombre), num(valor), txt(codigo_bpin), 'SECOP I'
FROM {src('secop1_origen_recursos')} WHERE num(valor) > 0
""")

T['fact_factura'] = (('secop2_facturas',), f"""
SELECT id_contrato, txt(id_pago) AS id_pago, txt(numero_de_factura) AS numero_factura,
       d_iso(fecha_factura) AS fecha_factura, d_iso(fecha_de_entrega) AS fecha_entrega, d_iso(fecha_estiamda_de_pago) AS fecha_estimada_pago,
       num(valor_neto) AS valor_neto, num(valor_total) AS valor_total, num(valor_a_pagar) AS valor_a_pagar,
       txt(estado) AS estado, lower(pago_confirmado) = 'true' AS pago_confirmado, txt(codigo_entidad) AS codigo_entidad
FROM {src('secop2_facturas')}
""")

T['fact_adicion'] = (('secop1_adiciones',), f"""
SELECT 'S1-' || id_adjudicacion AS id_contrato, 'SECOP I' AS sistema, 'Adición' AS tipo, NULL AS descripcion,
       d_us(fecha_firma) AS fecha, num(adicion_en_valor) AS valor, coalesce(int_(adicion_en_dias),0) + 30*coalesce(int_(adicion_en_meses),0) AS dias
FROM {src('secop1_adiciones')}
{f"UNION ALL SELECT id_contrato, 'SECOP II', txt(tipo), txt(descripcion), d_us(fecharegistro), NULL, NULL FROM {src('secop2_adiciones')}" if have('secop2_adiciones') else ''}
""")

T['fact_rubro'] = (('secop2_rubros',), f"""
SELECT id_contrato, txt(codigo) AS rubro_codigo, txt(nombre) AS rubro_nombre, num(valor_actual) AS valor, int_(anno) AS anno
FROM {src('secop2_rubros')}
""")

T['fact_presupuesto'] = (('siif_dnp_dnh',), f"""
SELECT int_(vigencia_id) AS vigencia, int_(periodo_id) AS periodo, txt(sector) AS sector, txt(entidad_id) AS entidad_id,
       txt(unidad_ejecutora) AS unidad_ejecutora, txt(tipo_presupuesto_id) AS tipo_presupuesto, txt(tipo_gasto) AS tipo_gasto,
       txt(bpin) AS bpin, txt(proyecto) AS proyecto, txt(nombre) AS nombre, txt(rubro) AS rubro, txt(recursos_id) AS recurso,
       txt(situacion_id) AS situacion_fondos,
       num(apropiacion_inicial) AS apropiacion_inicial, num(apropiacion_vigente) AS apropiacion_vigente,
       num(compromiso) AS compromiso, num(obligacion) AS obligacion, num(pago) AS pago
FROM {src('siif_dnp_dnh')}
""")

T['fact_ejecucion_pgn'] = (('pgn_ejecucion',), f"""
SELECT txt(nombre_del_sector) AS sector, txt(codigo_entidad) AS codigo_entidad, txt(nombre_entidad) AS entidad,
       txt(fuente_de_financiacion) AS fuente, txt(situacion_de_fondos) AS situacion_fondos, txt(recurso_presupuestal) AS recurso,
       num(apropiacion_vigente) AS apropiacion_vigente, num(compromisos) AS compromisos, num(obligaciones) AS obligaciones, num(pagos) AS pagos
FROM {src('pgn_ejecucion')}
""")

T['fact_cooperacion'] = (('apc_cooperacion',), f"""
SELECT txt(codigo_intervencion) AS codigo, txt(nombre_intervencion) AS intervencion, txt(objetivo_general) AS objetivo,
       d_iso(fecha_inicial) AS fecha_inicial, d_iso(fecha_final) AS fecha_final, txt(estado_intervencion) AS estado,
       txt(modalidad_cooperacion) AS modalidad, txt(ods) AS ods, txt(sectores_gobierno) AS sector,
       txt(nombre_del_actor) AS actor, txt(tipo_de_actor) AS tipo_actor, txt(pais_del_actor) AS pais_actor, txt(rol_del_actor) AS rol_actor,
       txt(tipo_de_asistencia) AS tipo_asistencia, num(monto_aporte_en_usd) AS monto_usd, txt(es_adicion) AS es_adicion,
       int_(total_territorios) AS total_territorios
FROM {src('apc_cooperacion')}
""")

T['fact_emergencia'] = (('ungrd_emergencias',), f"""
SELECT d_us(fecha) AS fecha, up(departamento) AS departamento, up(municipio) AS municipio, txt(codificacion_segun_divipola) AS divipola,
       txt(evento) AS evento, int_(fallecidos) AS fallecidos, int_(heridos) AS heridos, int_(personas) AS personas, int_(familias) AS familias,
       int_(viviendas_destruidas) AS viviendas_destruidas, int_(viviviendas_averiadas) AS viviendas_averiadas,
       num(valor_asistencia_humanitaria) AS valor_asistencia, num(valor_subsidios_de_arriendo) AS valor_arriendos,
       num(valor_obras_de_emergencia_banco_de_maquinaria) AS valor_obras, num(valor_apoyo_total_del_fngrd) AS valor_fngrd,
       txt(no_decreto_de_calamidad_publica) AS decreto_calamidad, txt(codigo_emergencia) AS codigo_emergencia
FROM {src('ungrd_emergencias')}
""")

T['fact_fondo_adaptacion'] = (('fondo_adaptacion',), f"""
SELECT up(departamento) AS departamento, up(municipio) AS municipio, txt(sector) AS sector, txt(cod_proyecto) AS cod_proyecto,
       txt(nombre_proyecto) AS proyecto, txt(intervencion) AS intervencion, txt(estado_proyecto) AS estado,
       txt(tipo_producto) AS tipo_producto, d_iso(fecha_entrega) AS fecha_entrega, num(cantidad) AS cantidad, txt(u_medida) AS unidad,
       TRY_CAST(latitud AS DOUBLE) AS lat, TRY_CAST(longitud AS DOUBLE) AS lon, num(total) AS valor
FROM {src('fondo_adaptacion')}
""")

T['fact_multa'] = (('secop1_multas',), f"""
SELECT txt(nombre_entidad) AS entidad, doc(nit_entidad) AS nit_entidad, nit_ok(documento_contratista) AS doc_proveedor,
       CASE WHEN nit_ok(documento_contratista) IS NOT NULL THEN txt(nombre_contratista) END AS proveedor, txt(numero_de_contrato) AS numero_contrato, txt(numero_de_resolucion) AS resolucion,
       num(valor_sancion) AS valor_sancion, d_us(fecha_de_firmeza) AS fecha_firmeza
FROM {src('secop1_multas')}
""")

T['fact_pago'] = (('secop2_plan_pagos',), f"""
SELECT id_del_contrato AS id_contrato, txt(id_de_pago) AS id_pago, txt(numero_de_factura) AS numero_factura,
       CASE WHEN length(txt(cufe)) > 20 THEN lower(trim(cufe)) END AS cufe, txt(obligado_a_facturar_electronicamente) AS factura_electronica,
       d_iso(fecha_de_emision) AS fecha_emision, d_iso(fecha_de_recepcion) AS fecha_recepcion, d_iso(fecha_real_de_pago) AS fecha_pago,
       num(valor_total_de_la_factura) AS valor_total, num(valor_a_pagar) AS valor_a_pagar, txt(estado) AS estado,
       doc(nit_entidad) AS nit_entidad, txt(nombre_entidad) AS entidad, nit_ok(documento_proveedor) AS doc_proveedor
FROM {src('secop2_plan_pagos')}
""")

T['fact_tvec'] = (('tvec_items',), f"""
SELECT txt(orden_de_compra) AS orden, d_iso(fecha) AS fecha, doc(nit_entidad) AS nit_entidad, txt(entidad) AS entidad,
       nit_ok(nit_proveedor) AS doc_proveedor, CASE WHEN nit_ok(nit_proveedor) IS NOT NULL THEN txt(provedor) END AS proveedor,
       txt(item) AS item, txt(unidad_de_medida) AS unidad, num(precio) AS precio, num(cantidad) AS cantidad, num(total_por_item) AS total
FROM {src('tvec_items')}
""")

# dimensiones (dependen de fact_contrato ya construida en DuckDB local)
T['dim_entidad'] = (('secop2_contratos',), """
SELECT nit_entidad AS nit, arg_max(entidad, n) AS nombre, arg_max(orden_entidad, n) AS orden, arg_max(sector, n) AS sector,
       arg_max(departamento, n) AS departamento, arg_max(municipio, n) AS municipio, sum(n) AS n_contratos
FROM (SELECT nit_entidad, entidad, orden_entidad, sector, departamento, municipio, count(*) n FROM fc WHERE nit_entidad IS NOT NULL GROUP BY ALL)
GROUP BY nit_entidad
""")

T['dim_proveedor'] = (('secop2_contratos',), f"""
WITH base AS (
  SELECT doc_proveedor AS documento, arg_max(proveedor, n) AS nombre, arg_max(tipo_doc_proveedor, n) AS tipo_documento, sum(n) AS n_contratos,
         min(primera) AS primer_contrato
  FROM (SELECT doc_proveedor, proveedor, tipo_doc_proveedor, count(*) n, min(fecha_firma) primera FROM fc WHERE doc_proveedor IS NOT NULL GROUP BY ALL)
  GROUP BY doc_proveedor
)
{"" if not have('rues_personas_esal') else f''', rues AS (
  SELECT nit_ok(nit) AS documento,
         arg_max(txt(organizacion_juridica), fecha_matricula) AS organizacion_juridica,
         arg_max(txt(categoria_matricula), fecha_matricula) AS categoria_matricula,
         arg_max(txt(estado_matricula), fecha_matricula) AS estado_matricula,
         min(CAST(COALESCE(TRY_STRPTIME(fecha_matricula, '%Y%m%d'), TRY_CAST(left(fecha_matricula,19) AS TIMESTAMP), TRY_STRPTIME(fecha_matricula, '%m/%d/%Y %I:%M:%S %p')) AS DATE)) AS fecha_matricula,
         arg_max(txt(cod_ciiu_act_econ_pri), fecha_matricula) AS ciiu
  FROM {src('rues_personas_esal')} WHERE nit_ok(nit) IS NOT NULL AND up(coalesce(organizacion_juridica,'')) NOT LIKE '%PERSONA NATURAL%' GROUP BY 1
)'''}
SELECT b.*, {'sp.direccion, sp.municipio_proveedor, sp.departamento_proveedor, sp.es_pyme,' if have('secop2_proveedores') else 'NULL::VARCHAR AS direccion, NULL::VARCHAR AS municipio_proveedor, NULL::VARCHAR AS departamento_proveedor, NULL::VARCHAR AS es_pyme,'}
       {"r.organizacion_juridica, r.categoria_matricula, r.estado_matricula, r.fecha_matricula, r.ciiu," if have('rues_personas_esal') else "NULL::VARCHAR AS organizacion_juridica, NULL::VARCHAR AS categoria_matricula, NULL::VARCHAR AS estado_matricula, NULL::DATE AS fecha_matricula, NULL::VARCHAR AS ciiu,"}
       {"(up(r.organizacion_juridica) LIKE '%ANIMO DE LUCRO%' OR up(r.categoria_matricula) LIKE '%ESAL%' OR up(r.organizacion_juridica) LIKE '%ESAL%') OR rte.nit IS NOT NULL" if have('rues_personas_esal') else "rte.nit IS NOT NULL"} AS es_esal,
       rte.nit IS NOT NULL AS en_rte_dian,
       coalesce(m.n_multas, 0) AS n_multas
FROM base b
{"LEFT JOIN rues r USING (documento)" if have('rues_personas_esal') else ""}
{f"""LEFT JOIN (SELECT nit_ok(nit) AS documento, arg_max(txt(direccion), fecha_creacion) AS direccion, arg_max(up(txt(municipio)), fecha_creacion) AS municipio_proveedor,
                  arg_max(up(txt(departamento)), fecha_creacion) AS departamento_proveedor, arg_max(txt(espyme), fecha_creacion) AS es_pyme
           FROM {src('secop2_proveedores')} WHERE nit_ok(nit) IS NOT NULL GROUP BY 1) sp USING (documento)""" if have('secop2_proveedores') else ''}
LEFT JOIN (SELECT DISTINCT doc(nit) AS nit FROM {src('esal_rte_dian')}) rte ON rte.nit = b.documento
LEFT JOIN (SELECT doc_proveedor, count(*) n_multas FROM fm GROUP BY 1) m ON m.doc_proveedor = b.documento
""")

ORDER = ['fact_contrato', 'fact_proceso', 'fact_fuente', 'fact_factura', 'fact_adicion', 'fact_rubro', 'fact_presupuesto',
         'fact_ejecucion_pgn', 'fact_pago', 'fact_tvec', 'fact_cooperacion', 'fact_emergencia', 'fact_fondo_adaptacion', 'fact_multa', 'dim_entidad', 'dim_proveedor']
want = sys.argv[1:] or ORDER
local = os.environ.get('CORE_LOCAL') or os.path.expanduser('~/govtech/data/core_local.duckdb')
# INCREMENTAL=1: los parquets de P son solo lo que cambió; se reemplazan esas filas en la nube por llave
# (DELETE + INSERT en una transacción) en lugar de cambiar la tabla entera.
INCREMENTAL = os.environ.get('INCREMENTAL') == '1'
DELTA = 'delta' + os.environ.get('DELTA_SUFIJO', '')   # nombre de la tabla temporal: dos corridas a la vez no chocan
LLAVES = {'fact_contrato': ['id_contrato'], 'fact_proceso': ['id_proceso'],
          'fact_factura': ['id_contrato', 'numero_factura', 'fecha_factura'],
          'fact_pago': ['id_contrato', 'numero_factura', 'cufe']}
L = c  # misma conexión; tablas intermedias en archivo local
c.execute(f"ATTACH '{local}' AS loc")
for n in ORDER:
    if n not in want: continue
    req, sql = T[n]
    if not have(*req):
        print(f"{n}: falta {req}, se salta", flush=True); continue
    t = time.time()
    if n.startswith('dim_'):
        c.execute("CREATE OR REPLACE TEMP VIEW fc AS SELECT * FROM loc.fact_contrato")
        c.execute("CREATE OR REPLACE TEMP VIEW fm AS SELECT * FROM loc.fact_multa")
    c.execute(f"CREATE OR REPLACE TABLE loc.{n} AS {sql}")
    if INCREMENTAL:
        k = c.execute(f"SELECT count(*) FROM loc.{n}").fetchone()[0]
        if k:
            # igualdad simple (con coalesce para los nulos): IS NOT DISTINCT FROM no deja usar el índice ni el hash join
            # y el DELETE se vuelve un cruce fila por fila contra decenas de millones
            on = ' AND '.join(f't.{x} = d.{x}' if i == 0 else f"coalesce(t.{x}::text, '''') = coalesce(d.{x}::text, '''')"
                              for i, x in enumerate(LLAVES[n]))
            cols = ', '.join(r[0] for r in c.execute(f"DESCRIBE loc.{n}").fetchall())
            c.execute(f"CALL postgres_execute('pg', 'DROP TABLE IF EXISTS core.{n}__{DELTA}')")
            c.execute(f"CREATE TABLE pg.core.{n}__{DELTA} AS SELECT * FROM loc.{n}")
            c.execute(f"CALL postgres_execute('pg', 'BEGIN; DELETE FROM core.{n} t USING core.{n}__{DELTA} d WHERE {on}; "
                      f"INSERT INTO core.{n} ({cols}) SELECT {cols} FROM core.{n}__{DELTA}; DROP TABLE core.{n}__{DELTA}; COMMIT;')")
        print(f"{n}: {k} filas al día en {time.time()-t:.0f}s", flush=True)
        continue
    # se sube a una tabla nueva y se intercambia: la vieja sigue sirviendo mientras sube la nueva
    c.execute(f"CALL postgres_execute('pg', 'DROP TABLE IF EXISTS core.{n}__new')")
    c.execute(f"CREATE TABLE pg.core.{n}__new AS SELECT * FROM loc.{n}")
    c.execute(f"CALL postgres_execute('pg', 'BEGIN; DROP TABLE IF EXISTS core.{n} CASCADE; ALTER TABLE core.{n}__new RENAME TO {n}; COMMIT;')")
    k = c.execute(f"SELECT count(*) FROM loc.{n}").fetchone()[0]
    print(f"{n}: {k} filas en {time.time()-t:.0f}s", flush=True)

if INCREMENTAL:
    sys.exit(0)
# fecha de corte: cuántas filas y de cuándo es cada tabla (R10: "cada dato indica su fuente y su fecha de corte")
import datetime
rows = []
for n in ORDER:
    try:
        k = c.execute(f"SELECT count(*) FROM loc.{n}").fetchone()[0]
    except Exception:
        continue
    req = T[n][0]
    ts = [os.path.getmtime(f'{P}/{r}.parquet') for r in req if os.path.exists(f'{P}/{r}.parquet')]
    m = max(ts) if ts else time.time()
    rows.append((n, k, ', '.join(req), datetime.datetime.fromtimestamp(m).date().isoformat()))
c.execute("CREATE OR REPLACE TABLE loc.corte (tabla VARCHAR, filas BIGINT, fuente VARCHAR, fecha_corte DATE)")
c.executemany("INSERT INTO loc.corte VALUES (?, ?, ?, ?)", rows)
c.execute("CALL postgres_execute('pg', 'DROP TABLE IF EXISTS core.corte CASCADE')")
c.execute("CREATE TABLE pg.core.corte AS SELECT tabla, filas, 'datos.gov.co: ' || fuente AS fuente, fecha_corte FROM loc.corte")
print("corte:", len(rows), "tablas", flush=True)
