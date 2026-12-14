# Empezar

<p class="kupo-eyebrow">Demo en línea y entorno local</p>

Hay dos formas de probar KUPO. La demo en línea no pide registro. El entorno local sirve para tocar el código.

## Probar la demo

!!! note "La demo en línea está apagada"
    `kupo.lumak.co` se apagó el 14 de diciembre de 2026, al terminar el hackathon. Lo que sigue describe cómo era. Para probar KUPO hoy, [córrelo en local](#correrlo-en-local).

1. Abre [kupo.lumak.co/demo](https://kupo.lumak.co/demo). Entra sin cuenta y te lleva a la portada.
2. Elige el cargo en el menú, bajo **Actúas como**: coordinador, ordenador del gasto, supervisor o tesorero. El botón de cada paso se activa solo para el cargo que lo hace.
3. Sigue el **Tour de la demo** del menú o abre un contrato desde **Sigue un contrato**.

[![Portada de la demo: el proceso por etapas y en qué va cada contrato](assets/capturas/demo-inicio.png)](assets/capturas/demo-inicio.png)

La demo trae datos ficticios que se reinician: actores, proveedores con NIT 999…, contratos y facturas. Los contratos de SECOP II del mapa y de la máquina del tiempo sí son reales. Lo que se hace ahí no toca los datos reales. Qué más es simulado está en [Qué es simulado](simulado.md).

Cada pantalla tiene su ruta. Con `https://kupo.lumak.co/demo?rd=/cupo` entras directo al presupuesto. Todas están en [Funciones](funciones/index.md).

!!! warning "El cargo de la demo no autentica"
    En la demo el cargo se elige en pantalla y viaja en el encabezado `X-Rol`. Con datos reales sale del correo con el que se entra con Google ([Seguridad](seguridad.md#quién-puede-hacer-qué)).

## Correrlo en local

Requiere Docker y Node 24 o 26. En Linux no hace falta Maven: el `Makefile` usa el de Docker. El script de la demo usa `curl` y `jq`.

```bash
make dev    # base de datos y API en http://localhost:8080
make web    # web en http://localhost:4200 (otra terminal)
make demo   # carga los datos ficticios (con la API arriba y la base vacía)
make test   # pruebas de la API
```

La API está lista cuando `curl -s localhost:8080/health` trae `"status":"UP"`. Abre <http://localhost:4200>: entra en modo demo.

Si ya hay otro Postgres en el puerto 5432, cambia los puertos **en la misma terminal y en todos los comandos**; si no, la API se conecta a la base equivocada:

```bash
export DB_PORT=55432 CH_PORT=58123 DATABASE_URL=jdbc:postgresql://localhost:55432/hack
```

`make reset` borra la base de este proyecto de Docker Compose.

`make dev` levanta Postgres y ClickHouse con Docker Compose y arranca la API con Spring Boot. La API se documenta sola en `http://localhost:8080/swagger-ui.html`.

El ciclo completo de la demo funciona sin claves. Para lo demás se crea un archivo `.env` en la raíz, solo con las variables que hagan falta. `env.example` trae valores de producción: no lo copies completo.

| Para | Variable |
| --- | --- |
| Leer facturas en PDF y explicar alertas | `DEEPINFRA_API_KEY` |
| Datos abiertos: mapa, precios de referencia, máquina del tiempo | `ANALISIS_DB_URL`, `ANALISIS_DB_USER` y `ANALISIS_DB_PASSWORD` |
| DIAN, RUES y Procuraduría en vivo | `CROMA_API_KEY` |

Sin `ANALISIS_DB_*`, lo que lee la bodega responde 503 y los contratos pasan a revisión por falta de precio de referencia ([Datos abiertos](datos.md)).

### Primera prueba

En lugar de `make demo`, con la base vacía:

```bash
curl -s -X POST localhost:8080/actores -H 'Content-Type: application/json' \
  -H 'X-Rol: coordinador' -d '{"nombre":"Alcaldía Ejemplo","tipo":"publico"}'
curl -s localhost:8080/ledger/verify   # la cadena ya tiene un bloque
```

Más atajos: `make verify` revisa la cadena y `make break` la adultera por fuera de la API para ver que se rompe. `make reset` tira la base y empieza de cero. `make` sin argumentos lista todos.

## Esta documentación

```bash
make docs-serve   # http://127.0.0.1:8000, recarga al guardar
make docs-build   # genera site/ y falla con cualquier enlace roto
make docs-stop
```

Corre en Docker con `squidfunk/mkdocs-material`. No hace falta Python local.
