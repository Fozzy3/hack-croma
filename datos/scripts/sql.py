# Ejecuta archivos .sql en el Postgres, sentencia por sentencia: si una falla, sigue con las demás y lo reporta.
# Uso: sql.py archivo.sql [...]   (los archivos con $$ se mandan enteros)
import sys, os, re
sys.path.insert(0, os.path.dirname(__file__)); from pg import connect
c = connect()
fallas = 0
for f in sys.argv[1:]:
    body = open(f).read()
    partes = [body] if '$$' in body else [p for p in re.split(r';\s*\n', body) if re.sub(r'--[^\n]*', '', p).strip()]
    for p in partes:
        try:
            c.execute("CALL postgres_execute('pg', '" + p.replace("'", "''") + "')")
        except Exception as e:
            fallas += 1
            primera = next(l for l in p.splitlines() if l.strip() and not l.strip().startswith('--'))
            print(f"FALLA {f}: {primera[:90]} -> {str(e).splitlines()[0][:160]}", flush=True)
    print("ok", f, f"({fallas} fallas)" if fallas else "", flush=True)
