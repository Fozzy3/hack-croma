-- Vistas analíticas sobre core. Idempotente. Las pesadas son MATERIALIZED (refrescar tras recargar core).
CREATE SCHEMA IF NOT EXISTS mart;

-- Índices de core (si ya existen, no pasa nada)
CREATE INDEX IF NOT EXISTS ix_fc_id ON core.fact_contrato (id_contrato);
CREATE INDEX IF NOT EXISTS ix_fc_ent ON core.fact_contrato (nit_entidad, fecha_firma);
CREATE INDEX IF NOT EXISTS ix_fc_prov ON core.fact_contrato (doc_proveedor, fecha_firma);
CREATE INDEX IF NOT EXISTS ix_ff_id ON core.fact_fuente (id_contrato);
CREATE INDEX IF NOT EXISTS ix_fa_id ON core.fact_factura (id_contrato);
CREATE INDEX IF NOT EXISTS ix_fad_id ON core.fact_adicion (id_contrato);
CREATE INDEX IF NOT EXISTS ix_dp_doc ON core.dim_proveedor (documento);
CREATE INDEX IF NOT EXISTS ix_de_nit ON core.dim_entidad (nit);
CREATE INDEX IF NOT EXISTS ix_fp_id ON core.fact_pago (id_contrato);
CREATE INDEX IF NOT EXISTS ix_fc_notice ON core.fact_contrato (notice_uid);
CREATE INDEX IF NOT EXISTS ix_fpr_notice ON core.fact_proceso (notice_uid);
CREATE INDEX IF NOT EXISTS ix_fpr_contrato ON core.fact_proceso (id_contrato);
CREATE INDEX IF NOT EXISTS ix_fp_cufe ON core.fact_pago (cufe);
CREATE INDEX IF NOT EXISTS ix_tv_item ON core.fact_tvec (item);

-- 1. Ruta del dinero: cuánto puso cada fuente por año y cuánto de esos contratos ya se pagó
DROP MATERIALIZED VIEW IF EXISTS mart.v_ruta_del_dinero CASCADE;
CREATE MATERIALIZED VIEW mart.v_ruta_del_dinero AS
SELECT f.sistema, f.fuente, extract(year FROM c.fecha_firma)::int AS anno,
       count(DISTINCT f.id_contrato) AS contratos, sum(f.valor) AS valor_fuente,
       sum(f.valor * CASE WHEN c.valor > 0 THEN least(coalesce(c.valor_pagado,0) / c.valor, 1) END) AS valor_pagado_estimado
FROM core.fact_fuente f JOIN core.fact_contrato c USING (id_contrato)
GROUP BY 1, 2, 3;

-- 2. Proveedores matriculados menos de 90 días antes de firmar
CREATE OR REPLACE VIEW mart.v_proveedor_recien_creado AS
SELECT c.id_contrato, c.sistema, c.entidad, c.proveedor, c.doc_proveedor, p.fecha_matricula, c.fecha_firma,
       (c.fecha_firma - p.fecha_matricula) AS dias_desde_matricula, c.valor, c.modalidad, c.objeto, c.url
FROM core.fact_contrato c JOIN core.dim_proveedor p ON p.documento = c.doc_proveedor
WHERE p.fecha_matricula IS NOT NULL AND c.fecha_firma - p.fecha_matricula BETWEEN 0 AND 90 AND c.valor > 0;

-- 3a. Facturas con mismo número y valor para el mismo proveedor en contratos distintos
DROP MATERIALIZED VIEW IF EXISTS mart.v_factura_duplicada CASCADE;
CREATE MATERIALIZED VIEW mart.v_factura_duplicada AS
SELECT c.doc_proveedor, max(c.proveedor) AS proveedor, fa.numero_factura, fa.valor_total,
       count(DISTINCT fa.id_contrato) AS contratos, array_agg(DISTINCT fa.id_contrato) AS ids_contrato
FROM core.fact_factura fa JOIN core.fact_contrato c USING (id_contrato)
WHERE fa.numero_factura IS NOT NULL AND fa.valor_total > 0 AND c.doc_proveedor IS NOT NULL
GROUP BY 1, 3, 4 HAVING count(DISTINCT fa.id_contrato) > 1;

-- 3b. Contratos facturados por encima de su valor
CREATE OR REPLACE VIEW mart.v_facturado_mayor_contrato AS
SELECT c.id_contrato, c.entidad, c.proveedor, c.valor, s.facturado, s.facturado / nullif(c.valor,0) AS razon, c.url
FROM core.fact_contrato c
JOIN (SELECT id_contrato, sum(valor_total) AS facturado FROM core.fact_factura GROUP BY 1) s USING (id_contrato)
WHERE c.valor > 0 AND s.facturado > c.valor * 1.05;

-- 4. Adiciones por encima del 50 % (tope legal art. 40 Ley 80)
CREATE OR REPLACE VIEW mart.v_sobrecosto_adiciones AS
SELECT c.id_contrato, c.sistema, c.entidad, c.proveedor, c.valor,
       coalesce(c.valor_adiciones, a.adiciones) AS valor_adiciones,
       coalesce(c.valor_adiciones, a.adiciones) / c.valor AS razon, c.fecha_firma, c.url
FROM core.fact_contrato c
LEFT JOIN (SELECT id_contrato, sum(valor) adiciones FROM core.fact_adicion GROUP BY 1) a USING (id_contrato)
WHERE c.valor > 0 AND coalesce(c.valor_adiciones, a.adiciones) > 0.5 * c.valor;

-- 5. Contratación directa por urgencia manifiesta, por entidad y mes
CREATE OR REPLACE VIEW mart.v_contratacion_directa_emergencia AS
SELECT nit_entidad, max(entidad) AS entidad, max(departamento) AS departamento, date_trunc('month', fecha_firma)::date AS mes,
       count(*) AS contratos, sum(valor) AS valor
FROM core.fact_contrato
WHERE modalidad ILIKE '%directa%' AND (justificacion ILIKE '%urgencia%' OR objeto ILIKE '%urgencia manifiesta%')
GROUP BY 1, 4;

-- 6. Procesos competitivos con un solo oferente
CREATE OR REPLACE VIEW mart.v_oferente_unico AS
SELECT id_proceso, entidad, departamento, modalidad, fecha_publicacion, precio_base, valor_adjudicado, proveedor, doc_proveedor
FROM core.fact_proceso
WHERE oferentes_unicos = 1 AND modalidad NOT ILIKE '%directa%' AND modalidad NOT ILIKE '%especial%' AND valor_adjudicado > 0;

-- 7. Concentración de proveedores por entidad y año (índice HHI 0-10000)
DROP MATERIALIZED VIEW IF EXISTS mart.v_concentracion_proveedor CASCADE;
CREATE MATERIALIZED VIEW mart.v_concentracion_proveedor AS
WITH s AS (
  SELECT nit_entidad, extract(year FROM fecha_firma)::int AS anno, doc_proveedor, sum(valor) v
  FROM core.fact_contrato WHERE valor > 0 AND doc_proveedor IS NOT NULL GROUP BY 1, 2, 3
), t AS (SELECT nit_entidad, anno, sum(v) total, count(*) proveedores FROM s GROUP BY 1, 2)
SELECT s.nit_entidad, e.nombre AS entidad, s.anno, t.proveedores, t.total,
       round(sum((s.v / t.total * 100)^2)) AS hhi, max(s.v) / t.total AS share_top1
FROM s JOIN t USING (nit_entidad, anno) LEFT JOIN core.dim_entidad e ON e.nit = s.nit_entidad
GROUP BY 1, 2, 3, 4, 5;

-- 8. Posible fraccionamiento: >=3 contratos mismo proveedor/entidad en un mes por mínima cuantía o directa
CREATE OR REPLACE VIEW mart.v_fraccionamiento AS
SELECT nit_entidad, max(entidad) AS entidad, doc_proveedor, max(proveedor) AS proveedor,
       date_trunc('month', fecha_firma)::date AS mes, count(*) AS contratos, sum(valor) AS valor_total, max(valor) AS valor_max
FROM core.fact_contrato
WHERE (modalidad ILIKE '%mínima%' OR modalidad ILIKE '%minima%') AND doc_proveedor IS NOT NULL AND valor > 0
GROUP BY 1, 3, 5 HAVING count(*) >= 3;

-- 9. Precio atípico: contrato > 10x la mediana de su código UNSPSC y año (mín. 20 contratos en el grupo)
DROP MATERIALIZED VIEW IF EXISTS mart.v_precio_atipico CASCADE;
CREATE MATERIALIZED VIEW mart.v_precio_atipico AS
WITH g AS (
  SELECT unspsc, extract(year FROM fecha_firma)::int anno, percentile_cont(0.5) WITHIN GROUP (ORDER BY valor) mediana, count(*) n
  FROM core.fact_contrato WHERE valor > 0 AND unspsc IS NOT NULL GROUP BY 1, 2 HAVING count(*) >= 20
)
SELECT c.id_contrato, c.sistema, c.entidad, c.proveedor, c.unspsc, g.anno, c.valor, g.mediana, c.valor / g.mediana AS veces_mediana, c.objeto, c.url
FROM core.fact_contrato c JOIN g ON g.unspsc = c.unspsc AND g.anno = extract(year FROM c.fecha_firma)
WHERE c.valor > 10 * g.mediana;

-- 10. Ejecución presupuestal SIIF (último periodo de cada vigencia)
CREATE OR REPLACE VIEW mart.v_ejecucion_presupuestal AS
WITH u AS (SELECT vigencia, max(periodo) periodo FROM core.fact_presupuesto GROUP BY 1)
SELECT p.vigencia, p.sector, p.entidad_id, p.unidad_ejecutora,
       sum(apropiacion_vigente) AS apropiacion, sum(compromiso) AS compromiso, sum(obligacion) AS obligacion, sum(pago) AS pago,
       sum(compromiso) / nullif(sum(apropiacion_vigente),0) AS pct_comprometido, sum(pago) / nullif(sum(apropiacion_vigente),0) AS pct_pagado
FROM core.fact_presupuesto p JOIN u USING (vigencia, periodo)
GROUP BY 1, 2, 3, 4;

-- 11. ONG / ESAL que contratan con el Estado
CREATE OR REPLACE VIEW mart.v_esal_contratistas AS
SELECT p.documento, p.nombre, p.en_rte_dian, count(*) AS contratos, sum(c.valor) AS valor, min(c.fecha_firma) AS desde, max(c.fecha_firma) AS hasta
FROM core.dim_proveedor p JOIN core.fact_contrato c ON c.doc_proveedor = p.documento
WHERE p.es_esal GROUP BY 1, 2, 3;

-- 12. Cooperación internacional y aportes privados/ONG
CREATE OR REPLACE VIEW mart.v_cooperacion_por_actor AS
SELECT tipo_actor, actor, pais_actor,
       CASE WHEN tipo_actor ILIKE '%privado%' OR tipo_actor ILIKE '%ánimo de lucro%' THEN 'Privado / ONG'
            WHEN tipo_actor ILIKE 'nacional%' THEN 'Nacional' ELSE 'Cooperación oficial' END AS clase,
       count(DISTINCT codigo) AS intervenciones, sum(monto_usd) AS monto_usd, min(fecha_inicial) desde, max(fecha_final) hasta
FROM core.fact_cooperacion GROUP BY 1, 2, 3, 4;

-- 13. Ayuda vs daño por municipio (emergencias UNGRD vs contratos de urgencia manifiesta)
CREATE OR REPLACE VIEW mart.v_ayuda_vs_dano AS
WITH e AS (
  SELECT departamento, municipio, count(*) eventos, sum(personas) personas, sum(viviendas_destruidas) viv_destruidas, sum(valor_fngrd) valor_fngrd
  FROM core.fact_emergencia GROUP BY 1, 2
), u AS (
  SELECT departamento, municipio, count(*) contratos_urgencia, sum(valor) valor_urgencia
  FROM core.fact_contrato WHERE justificacion ILIKE '%urgencia%' AND fecha_firma >= DATE '2025-01-01' GROUP BY 1, 2
)
SELECT e.*, coalesce(u.contratos_urgencia,0) AS contratos_urgencia, coalesce(u.valor_urgencia,0) AS valor_urgencia
FROM e LEFT JOIN u USING (departamento, municipio);

-- 14. Proveedores multados que siguen contratando
CREATE OR REPLACE VIEW mart.v_sancionados_activos AS
SELECT m.doc_proveedor, max(m.proveedor) AS proveedor, count(DISTINCT m.resolucion) AS multas, max(m.fecha_firmeza) AS ultima_multa,
       count(DISTINCT c.id_contrato) AS contratos_despues, sum(c.valor) AS valor_despues
FROM core.fact_multa m JOIN core.fact_contrato c ON c.doc_proveedor = m.doc_proveedor AND c.fecha_firma > m.fecha_firmeza
GROUP BY 1;

-- 15. Contratos del sismo del 10-ago-2026: mismo filtro que docs/requerimientos.md §6 de hack-croma, más "Fondo Milagro"
CREATE OR REPLACE VIEW mart.v_contratos_sismo AS
WITH t AS (SELECT c.*, upper(coalesce(c.objeto,'')) AS o, upper(coalesce(c.entidad,'')) AS e FROM core.fact_contrato c WHERE c.fecha_firma >= DATE '2026-08-10')
SELECT t.id_contrato, t.sistema, t.nit_entidad, t.entidad, t.departamento, t.municipio, t.doc_proveedor, t.proveedor,
       t.modalidad, t.justificacion, t.tipo_contrato, t.estado, t.objeto, t.unspsc, t.fecha_firma, t.valor, t.valor_pagado, t.url,
       (t.o LIKE '%MILAGRO%' OR t.e LIKE '%MILAGRO%') AS menciona_fondo_milagro,
       (SELECT sum(valor_total) FROM core.fact_factura f WHERE f.id_contrato = t.id_contrato) AS facturado
FROM t
WHERE (t.o LIKE '%TERREMOTO%' OR t.o LIKE '%SISMO%' OR t.o LIKE '%SÍSMICO%' OR t.o LIKE '%SISMICO%' OR t.o LIKE '%FONDO MILAGRO%' OR t.e LIKE '%MILAGRO%')
  AND NOT (t.o LIKE '%SISMOL%' OR t.o LIKE '%SISMOR%' OR t.o LIKE '%SISMO RES%' OR t.o LIKE '%SISMO-RES%' OR t.o LIKE '%VIRTUOSISMO%'
           OR t.o LIKE '%SIMULACRO%' OR t.o LIKE '%RIESGO SÍSMICO%' OR t.o LIKE '%MONITOREO SÍSMICO%')
  AND t.e NOT LIKE '%GEOLOGICO COLOMBIANO%';
CREATE OR REPLACE VIEW mart.v_fondo_milagro AS SELECT * FROM mart.v_contratos_sismo WHERE menciona_fondo_milagro;

-- 15b. Precio de referencia por ítem y unidad (Tienda Virtual): la mediana es la base de la alerta de sobreprecio (+30 %)
DROP MATERIALIZED VIEW IF EXISTS mart.precios_referencia CASCADE;
CREATE MATERIALIZED VIEW mart.precios_referencia AS
SELECT item, unidad, count(*) AS n, min(fecha) AS desde, max(fecha) AS hasta,
       percentile_cont(0.25) WITHIN GROUP (ORDER BY precio) AS p25,
       percentile_cont(0.5) WITHIN GROUP (ORDER BY precio) AS mediana,
       percentile_cont(0.75) WITHIN GROUP (ORDER BY precio) AS p75
FROM core.fact_tvec WHERE precio > 0 AND item IS NOT NULL
GROUP BY 1, 2 HAVING count(*) >= 3;
CREATE INDEX IF NOT EXISTS ix_pref_item ON mart.precios_referencia (item);

-- 15c. CUFE repetido (duplicada exacta) en el plan de pagos de SECOP II
DROP MATERIALIZED VIEW IF EXISTS mart.v_cufe_duplicado CASCADE;
CREATE MATERIALIZED VIEW mart.v_cufe_duplicado AS
SELECT cufe, count(*) AS pagos, count(DISTINCT id_contrato) AS contratos, sum(valor_total) AS valor_total,
       array_agg(DISTINCT id_contrato) AS ids_contrato, max(doc_proveedor) AS doc_proveedor
FROM core.fact_pago WHERE cufe IS NOT NULL GROUP BY 1 HAVING count(*) > 1;

-- 15d. Dos o más empresas con la misma dirección (caso UNGRD carrotanques)
CREATE OR REPLACE VIEW mart.v_direccion_repetida AS
SELECT upper(regexp_replace(direccion, '[^A-Za-z0-9]', '', 'g')) AS direccion_norm, max(direccion) AS direccion, max(municipio_proveedor) AS municipio,
       count(*) AS empresas, array_agg(documento) AS nits, array_agg(nombre) AS nombres
FROM core.dim_proveedor
WHERE direccion IS NOT NULL AND length(regexp_replace(direccion, '[^A-Za-z0-9]', '', 'g')) >= 8
GROUP BY 1 HAVING count(*) BETWEEN 2 AND 20;

-- 16. Resumen de alertas por proveedor (para un ranking rápido)
CREATE OR REPLACE VIEW mart.v_ranking_alertas_proveedor AS
SELECT doc_proveedor, max(proveedor) AS proveedor, sum(n) AS alertas, jsonb_object_agg(tipo, n) AS detalle
FROM (
  SELECT doc_proveedor, proveedor, 'recien_creado' tipo, count(*) n FROM mart.v_proveedor_recien_creado GROUP BY 1, 2
  UNION ALL SELECT doc_proveedor, proveedor, 'factura_duplicada', count(*) FROM mart.v_factura_duplicada GROUP BY 1, 2
  UNION ALL SELECT doc_proveedor, proveedor, 'fraccionamiento', count(*) FROM mart.v_fraccionamiento GROUP BY 1, 2
  UNION ALL SELECT doc_proveedor, proveedor, 'sancionado_activo', 1 FROM mart.v_sancionados_activos
) x GROUP BY 1;
