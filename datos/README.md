# Carga del data warehouse

Scripts que bajan los datos abiertos de datos.gov.co, los limpian y los suben al warehouse que lee el módulo `analisis`. Las tablas y vistas que crean están en [docs/datos.md](../docs/datos.md).

## Cómo correrlo

Necesita Python 3 con `duckdb`, `curl`, unos 80 GB libres de disco y las credenciales del warehouse. Las credenciales se ponen en variables `PG*` o en `~/govtech/.env`, que nunca va a git:

```
PGHOST=...
PGPORT=5432
PGUSER=...
PGPASSWORD=...
PGDATABASE=postgres
```

Las rutas de trabajo son `~/govtech/data` (Parquet y logs) y `/var/tmp/govtech_csv` (CSV temporales). Para usarlas, copia `scripts/` a `~/govtech/scripts` y `sql/` a `~/govtech/sql`.

| Paso | Script |
|---|---|
| 1. Descarga completa: CSV → Parquet zstd, 3 en paralelo | `descargar_todo.sh` (y `descargar_reverso.sh` para más paralelo) |
| 2. Comparar filas con datos.gov.co y bajar de nuevo lo incompleto, luego core y mart | `pipeline.sh` |
| Corte rápido desde el sismo por la API, mientras termina la descarga completa | `rapido.py` y `PARQUET_DIR=~/govtech/data/parquet_rapido python3 construir_core.py` |
| Armar core (DuckDB → Postgres, con intercambio de tablas) | `construir_core.py [tabla ...]` |
| Vistas mart (sentencia por sentencia) | `sql.py ../sql/20_mart.sql` |

## Actualización incremental

`scripts/actualizar.py` trae de datos.gov.co solo lo que cambió en SECOP II desde la última corrida, lo transforma con las mismas reglas de `construir_core.py` (anonimización incluida) y reemplaza esas filas en la nube por llave, en una transacción por tabla. Después refresca las vistas materializadas de `mart`.

| Dataset | Se filtra por |
|---|---|
| Contratos | `ultima_actualizacion` |
| Procesos | `fecha_de_ultima_publicaci` |
| Facturas y plan de pagos | `:updated_at` |

SECOP republica los contratos y los procesos enteros cada día, así que en ellos `:updated_at` no sirve. Cada corrida vuelve a pedir un día de más; como el reemplazo es por llave, repetir filas no duplica nada.

La primera corrida, el 12 de diciembre de 2026, trajo 1.672 contratos, 1.313 procesos, 204 mil facturas y 186 mil pagos. El reemplazo tardó menos de un minuto por tabla y el refresco de las vistas unos 15 minutos, la mayor parte en `v_precio_atipico`.

Con cron, cada 6 horas y sin que dos corridas se crucen:

```
15 */6 * * * cd $HOME/govtech && flock -n data/logs/actualizar.lock python3 scripts/actualizar.py >> data/logs/actualizar.log 2>&1
```

## Datos personales

`raw`, la copia fiel, se queda local en Parquet. A la nube solo sube `core` anonimizado ([legal.md](../docs/legal.md)):

- Las empresas van con su NIT de 9 dígitos que empiezan por 8 o 9.
- Las personas naturales van como `Persona natural`, sin documento.
- No suben representantes, supervisores, cuentas, teléfonos ni correos.

Ver la macro `empresa()` en `construir_core.py`.
