# Crea ~/govtech/data/govtech.duckdb con una vista por cada parquet descargado
import duckdb, glob, os
D=os.path.expanduser('~/govtech/data')
c=duckdb.connect(f'{D}/govtech.duckdb')
for p in sorted(glob.glob(f'{D}/parquet/*.parquet')):
    n=os.path.basename(p)[:-8]
    c.execute(f"CREATE OR REPLACE VIEW {n} AS SELECT * FROM read_parquet('{p}')")
    print(n, c.execute(f'select count(*) from {n}').fetchone()[0])
