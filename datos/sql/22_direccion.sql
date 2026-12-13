-- Vecinas por dirección de cada empresa, ya calculadas: la API la consulta por documento con índice
-- (antes recorría core.dim_proveedor con una regexp por cada consulta, unos 20 s).
DROP MATERIALIZED VIEW IF EXISTS mart.mv_direccion_proveedor;
CREATE MATERIALIZED VIEW mart.mv_direccion_proveedor AS
WITH n AS (
  SELECT documento, upper(regexp_replace(direccion, '[^A-Za-z0-9]', '', 'g')) AS direccion_norm
  FROM core.dim_proveedor
  WHERE direccion IS NOT NULL AND length(regexp_replace(direccion, '[^A-Za-z0-9]', '', 'g')) >= 8
)
SELECT n.documento, n.direccion_norm, (count(*) OVER (PARTITION BY n.direccion_norm) - 1)::int AS vecinas
FROM n;
CREATE UNIQUE INDEX ix_mv_dir_doc ON mart.mv_direccion_proveedor (documento);
