# Despliegue en una VM

Caddy recibe el tráfico, saca los certificados y sirve el front; la API y Postgres quedan en la red interna. ClickHouse no va: la API no lo usa.

> **Antes de abrirlo al público:** se entra con Google o con «Probar la demo», pero el rol (coordinador, ordenador, supervisor o tesorero) se elige en pantalla. Cualquiera que entre puede registrar movimientos, también sobre la base con datos reales (ver [Datos reales](#datos-reales)).

## Qué hace falta

- Una VM con Linux, Docker con Compose y 2 GB de RAM o más.
- Los puertos 80 y 443 abiertos (TCP, y 443 también en UDP).
- Dos registros DNS hacia la IP de la VM: `tudominio.com` y `api.tudominio.com`. Sin ellos no salen los certificados.
- Una versión publicada (siguiente sección).

## 1. Publicar una versión

```bash
git tag v0.1.0 && git push origin v0.1.0
```

El workflow `release` construye las imágenes `api`, `web`, `db`, `demo`, `real` y `telegram`, las publica en GHCR con su SBOM y las firma. La primera vez GitHub las crea privadas: hay que hacerlas públicas en *Packages* o iniciar sesión en la VM con `docker login ghcr.io`.

Sin el workflow, las imágenes se construyen a mano desde la raíz del repo:

```bash
docker build -t hack/api:0.1.0 apps/api
docker build -t hack/web:0.1.0 -f apps/web/Dockerfile apps
docker build -t hack/db:0.1.0 docker/postgres
docker build -t hack/demo:0.1.0 -f docker/demo/Dockerfile .
docker build -t hack/real:0.1.0 -f docker/real/Dockerfile .
docker build -t hack/telegram:0.1.0 apps/telegram
```

La imagen `web` incluye la landing del design system en `/` y el front en el resto de rutas.

## 2. Preparar la VM

```bash
sudo mkdir -p /srv/hack && sudo chown "$USER" /srv/hack && cd /srv/hack
curl -fsSLO https://raw.githubusercontent.com/Fozzy3/hack-croma/v0.1.0/despliegue/compose.yml
curl -fsSL https://raw.githubusercontent.com/Fozzy3/hack-croma/v0.1.0/env.example -o .env
chmod 600 .env
```

En el `.env` se llenan al menos:

| Variable | Valor |
|---|---|
| `DOMINIO` | Sin `https://` ni `www` |
| `VERSION` | La del tag, sin la `v` |
| `POSTGRES_PASSWORD` | `openssl rand -hex 24`. Se fija al crear la base; cambiarla después aquí no la cambia en Postgres. |
| `GOOGLE_OAUTH_CLIENT_ID`, `GOOGLE_OAUTH_CLIENT_SECRET` | Cliente OAuth de tipo aplicación web, con `https://<DOMINIO>/oauth2/callback` como redirección |
| `OAUTH2_PROXY_COOKIE_SECRET` | `openssl rand -base64 32 \| tr -- '+/' '-_'` |
| `API_TOKEN` | Vacío: el navegador no lo manda y Caddy ya exige sesión |
| `LLAMADAS_ELEVENLABS`, `ELEVENLABS_AGENT_ID` | Opcionales: sin ellas habla la voz del celular ([detalle](../docs/llamada.md)) |
| `ANALISIS_DB_*` | La bodega de datos abiertos. Sin ella el análisis responde 503 y la base de Google queda vacía ([Datos reales](#datos-reales)) |
| `DEEPINFRA_API_KEY` | Opcional: sin ella la IA responde 503 |

## 3. Verificar la firma (opcional)

```bash
cosign verify ghcr.io/fozzy3/hack-croma/api:0.1.0 \
  --certificate-identity-regexp '^https://github.com/Fozzy3/hack-croma/.github/workflows/release.yml@refs/tags/v' \
  --certificate-oidc-issuer https://token.actions.githubusercontent.com
```

## 4. Levantar

```bash
docker compose up -d --wait
curl https://api.tudominio.com/health
```

Debe responder `"status":"UP"`. Si algo falla: `docker compose logs api` o `docker compose logs web`.

## Inicio de sesión

La página `/ingresar` ofrece dos entradas:

- **Google.** oauth2-proxy guarda la sesión en una cookie cifrada para `DOMINIO` y sus subdominios. Caddy le pregunta por cada petición a `api.DOMINIO` y, si vale, le pasa a la API el correo en `Remote-User`. La API lo agrega a cada bloque de la auditoría y lo muestra en `/yo`. El rol se sigue eligiendo en la página. Esa API (`api`) corre con `MODO_DATOS=real`: **solo datos reales**.
- **Demo.** `/demo` deja la cookie `hack_demo` y Caddy manda esas peticiones a `api-demo`, la misma imagen sobre la base `DEMO_DB` y con `MODO_DATOS=demo`. El contenedor `demo` la llena con `scripts/demo.sh` (datos ficticios), guarda una plantilla y la restaura cada `DEMO_REINICIO_HORAS`. Lo que se haga en la demo no toca la base principal.

Sin sesión, la API responde 401 con `codigo: sin_sesion` y el front manda a `/ingresar`. La landing, `/ingresar`, los archivos del front y `/health` son públicos. Caddy borra cualquier `Remote-User` que mande el navegador y la API no publica puertos, así que solo cree lo que escribe Caddy.

Para el cliente de Google: en Google Cloud, una credencial OAuth de tipo aplicación web con `https://DOMINIO/oauth2/callback` como URI de redirección, y el dominio entre los autorizados de la pantalla de consentimiento. Con los scopes `openid email profile` no hace falta verificación.

## Datos reales

Quien entra con Google ve solo datos reales; solo la demo tiene datos ficticios. Lo separa `MODO_DATOS`, que `compose.yml` fija por servicio:

| Servicio | `MODO_DATOS` | Base | Qué tiene |
|---|---|---|---|
| `api` (Google) | `real` | `POSTGRES_DB` | El escenario real del sismo, cargado por el servicio `real` |
| `api-demo` («Probar la demo») | `demo` | `DEMO_DB` | La demo ficticia de `scripts/demo.sh`, igual que antes |

`GET /modo` responde `{modo, fuente, corte}`. La web lo lee al entrar y pone en la barra lateral «Datos reales · SECOP/RUES (corte …)» o «Demo con datos ficticios». El corte es el de `core.corte` en la bodega o, si no lo trae, la firma del contrato del sismo más reciente.

En modo `real` la API rechaza con **409 `solo_en_demo`** todo lo que inventa datos: la demo sintética de entregas (`POST /beneficiarios/demo`), la llamada a las familias con respuestas simuladas (`POST /facturas/{id}/llamadas`), inscribir empresas ficticias (NIT `999…`) y guardar comparaciones de colusión con ellas. La web esconde esos botones, el tour de la demo y los ejemplos con empresas ficticias. Los simulacros (`/demo/ataques`, `/demo/reputacion`, `/demo/redteam`) siguen en los dos modos: se revierten y no tocan los datos del negocio. El agente atacante guarda el resumen de sus corridas y su cola de propuestas, y el panel las marca como simulacro.

**Carga automática.** El servicio `real` (imagen `docker/real`) espera a que `api` esté sana y:

1. Si la API no tiene la bodega (`ANALISIS_DB_*` vacías o sin respuesta: `/analisis/estado` no dice `configurado: true`), lo escribe en el log y no hace nada. La base principal queda vacía; nunca se llena con datos ficticios.
2. Si la base principal ya tiene actores, no hace nada. Nunca vuelve a cargar sobre datos.
3. Si está vacía, corre `scripts/escenario_sismo.py` contra `http://api:8080` una sola vez: las 5 entidades que más contrataron por el sismo como actores, sus compromisos reales, rubros por UNSPSC, los proveedores con su matrícula, CIIU y dirección del RUES, una asignación por contrato y, en los aceptados, las facturas que SECOP II publica en su plan de pagos (número, fecha, valor y CUFE reales). Todo entra por la API, con las reglas del control previo y sellado en la auditoría. En local tarda unos 2,5 minutos (212 bloques): la verificación de cada proveedor lee sus vecinas por dirección de `mart.mv_direccion_proveedor` (`datos/sql/22_direccion.sql`, hay que crearla en la bodega) en vez de recorrer `core.dim_proveedor` con una regexp, que tomaba unos 25 minutos en total.

Con el corte del 7 de diciembre quedaron 5 actores, 6 rubros, 65 proveedores (47 aprobados, 18 en revisión) y 78 asignaciones: 55 bloqueadas (45 por el tope de la fase, U2, y 10 por proveedor sin aprobar, P1) y 23 en revisión (sin precio de referencia). Ninguna queda aceptada sola, así que la carga inicial no trae facturas: el script no decide por el supervisor. Cuando el supervisor libere contratos, las facturas reales de esos contratos se cargan con:

```bash
docker compose run --rm --entrypoint python real -I /real/escenario_sismo.py --api http://api:8080 --solo-facturas
```

No repite un CUFE ya registrado. Las facturas quedan con la alerta «ya se cobró en SECOP» (es cierto: SECOP ya las pagó) y esperando el recibido.

Al terminar escribe un resumen (`docker compose logs real`).

**Al día, sin ruido.** Después de la carga (o al arrancar sobre una base que ya tiene actores), el servicio `real` corre cada `SYNC_MINUTOS` (30 por defecto; `0` lo apaga) `escenario_sismo.py --nuevos`, que solo agrega lo nuevo y real de la bodega:

- los contratos del sismo que aparecieron para las entidades ya cargadas (no suma entidades, rubros ni compromisos: un contrato que no cabe queda bloqueado por las reglas, como en la carga inicial);
- el proveedor de cada contrato nuevo, si está en el RUES (si no, el contrato se omite);
- las facturas con CUFE de SECOP II de los contratos aceptados, incluidas las de los que un revisor liberó (lo mismo que `--solo-facturas`).

Lo ya registrado se reconoce por el acto (`SECOP II <id>`) y por el CUFE: correrlo dos veces no duplica nada. Deja una línea por pasada, por ejemplo `[real] sincronización: nuevos: contratos bloqueada 2, facturas 3 (14 s)` o `[real] sincronización: sin novedades (omitidos: sin RUES 4) (9 s)`. Solo corre con la API en modo `real` y con bodega; la demo (`api-demo`) nunca se toca. `docker compose stop real` corta la pasada en curso y sale. Para una pasada a mano:

```bash
docker compose run --rm --entrypoint python real -I /real/escenario_sismo.py --api http://api:8080 --nuevos
```

Cada escritura entra por la API, se sella en la auditoría y avisa por WebSocket (`/vivo`) a los navegadores abiertos, que se actualizan solos (ver «En vivo» en `docs/api-operacion.md`). No inventa beneficiarios, llamadas, recibidos ni reportes ciudadanos: esas pantallas empiezan vacías y lo dicen («Aún no hay … reales»).

Si la carga falló a medias, no se repite sola. Para empezar de nuevo, con una copia antes:

```bash
docker compose stop api real
docker compose exec -T db sh -c 'dropdb -U "$POSTGRES_USER" "$POSTGRES_DB" && createdb -U "$POSTGRES_USER" "$POSTGRES_DB"'
docker compose up -d --wait
```

## Bot de Telegram

El servicio `telegram` es otro canal del asistente ([detalle](../apps/telegram/README.md)). Sin token queda dormido, así que se puede desplegar sin él.

1. En Telegram, hablarle a [@BotFather](https://t.me/BotFather), mandar `/newbot` y elegir nombre y usuario (termina en `bot`).
2. Copiar el token que entrega a `TELEGRAM_BOT_TOKEN` en el `.env`. Es un secreto: quien lo tenga controla el bot. Si se filtra, `/revoke` en @BotFather.
3. Por defecto todos ven la demo. Para que alguien vea los datos reales, le escribe `/start` al bot, que le contesta su ID, y ese ID se agrega a `TELEGRAM_IDS_REALES` (separados por coma).
4. `docker compose up -d telegram` y `docker compose logs telegram` para ver que diga `bot listo`.

El bot solo responde en chats privados y no publica puertos: usa long polling hacia Telegram y llama a `api` y `api-demo` por la red interna.

## Detrás de otro proxy

Si la VM ya tiene un proxy en 80 y 443, el contenedor `web` no publica puertos y se une a la red de ese proxy. Con `ESQUEMA=http` en su entorno, Caddy sirve los dos dominios sin TLS y el proxy de afuera termina el TLS y le reenvía `DOMINIO` y `api.DOMINIO` conservando el `Host`.

## Actualizar

Se cambia `VERSION` en el `.env` y se corre `docker compose pull && docker compose up -d --wait`. Las migraciones corren solas al arrancar y no se deshacen: antes, una copia.

## Copia y restauración

```bash
docker compose exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" -Fc "$POSTGRES_DB"' > "hack-$(date +%F).dump"
docker compose exec -T db sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists' < hack-2026-12-12.dump
```

La copia debe guardarse fuera de la VM.

## Despliegue automático (CD)

Al empujar un tag `vX.Y.Z`, `release` publica las imágenes firmadas y luego `despliegue` las lleva a la VM:

1. Baja `despliegue/compose.yml` de ese tag.
2. Cambia `VERSION` en el `.env`.
3. Corre `docker compose pull` y `docker compose up -d --wait`.
4. Espera a que `https://api.<DOMINIO>/health` responda `UP`.

Si `/health` no responde, vuelve a la versión anterior. Para desplegar o volver atrás a mano: *Actions → despliegue → Run workflow* con la versión (p. ej. `0.2.0`).

Hay que configurarlo una vez en *Settings* del repositorio. Sin `VM_HOST`, el trabajo se salta y lo avisa.

| Dónde | Nombre | Valor |
|---|---|---|
| Secret | `VM_HOST` | IP o nombre de la VM |
| Secret | `VM_USUARIO` | Usuario de SSH con permiso sobre Docker |
| Secret | `VM_LLAVE_SSH` | Llave privada **solo para esto**. Su pública va en `~/.ssh/authorized_keys` de la VM |
| Secret | `VM_HUELLA` | La línea de `ssh-keyscan -t ed25519 <VM_HOST>`, verificada a mano |
| Variable | `DOMINIO` | `kupo.lumak.co` |
| Variable | `VM_DIRECTORIO` | La carpeta del compose; por defecto `/srv/hack` |
| Environment | `produccion` | Opcional: con revisores obligatorios, cada despliegue espera aprobación |

Las migraciones de Flyway corren al arrancar la API. Volver a una versión anterior no deshace las migraciones: la versión vieja arranca sobre el esquema nuevo.
