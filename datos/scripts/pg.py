# Conexión al warehouse. Credenciales desde variables PGHOST/PGPORT/PGUSER/PGPASSWORD/PGDATABASE
# o desde ~/govtech/.env (ver datos/README.md). Nunca imprime la clave.
import os, duckdb
ENV = os.path.expanduser('~/govtech/.env')
def creds():
    d = dict(os.environ)
    if 'PGHOST' not in d and os.path.exists(ENV):
        d.update(l.strip().split('=', 1) for l in open(ENV) if '=' in l)
    return d['PGHOST'], d.get('PGPORT', '5432'), d['PGUSER'], d['PGPASSWORD'], d.get('PGDATABASE', 'postgres')
def connect():
    h, p, u, pw, db = creds()
    c = duckdb.connect()
    c.execute("INSTALL postgres; LOAD postgres;")
    c.execute(f"ATTACH 'host={h} port={p} user={u} password={pw} dbname={db} sslmode=require' AS pg (TYPE postgres)")
    return c
