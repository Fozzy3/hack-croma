CREATE SCHEMA IF NOT EXISTS mart;
CREATE INDEX IF NOT EXISTS ix_tv_item ON core.fact_tvec (item);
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

