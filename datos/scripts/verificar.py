# Compara filas de cada parquet con el conteo actual en datos.gov.co
import duckdb, os, json, urllib.request
D=os.path.expanduser('~/govtech'); bad=[]
for line in open(f'{D}/scripts/datasets.tsv'):
    n,i=line.split()
    p=f'{D}/data/parquet/{n}.parquet'
    if not os.path.exists(p): print(f'FALTA {n}'); bad.append(n); continue
    k=duckdb.sql(f"select count(*) from '{p}'").fetchone()[0]
    r=json.load(urllib.request.urlopen(f'https://www.datos.gov.co/resource/{i}.json?$select=count(*)'))
    e=int(list(r[0].values())[0]); ok=k>=0.98*e
    print(f"{'ok ' if ok else 'MAL'} {n}: {k} de {e}")
    if not ok: bad.append(n)
open(f'{D}/data/logs/_malos','w').write('\n'.join(bad))
