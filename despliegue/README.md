# Despliegue en una VM

Caddy recibe el tráfico, saca los certificados y sirve el front; la API y Postgres quedan en la red interna. ClickHouse no va: la API no lo usa.

> **Antes de abrirlo al público:** se entra con Google o con «Probar la demo». En la demo el cargo se elige en pantalla. En la base con datos reales solo escribe quien esté en `CARGOS_REALES`, con su cargo; los demás solo leen (ver [Datos reales](#datos-reales)).

## Qué hace falta

- Una VM con Linux, Docker con Compose y 2 GB de RAM o más.
- Los puertos 80 y 443 abiertos (TCP, y 443 también en UDP).
- Dos registros DNS hacia la IP de la VM: `tudominio.com` y `api.tudominio.com`. Sin ellos no salen los certificados.
- Una versión publicada (siguiente sección).

## 1. Publicar una versión

```bash
git tag v0.1.0 && git push origin v0.1.0
```

El workflow `release` construye las imágenes `api`, `web`, `db`, `demo`, `real` y `telegram`, las publica en GHCR con su SBOM y las firma. La primera vez GitHub las crea privadas. El despliegue automático inicia sesión con el token del job; a mano hace falta `docker login ghcr.io`.

Sin el workflow, las imágenes se construyen a mano desde la raíz del repo:

```bash
docker build -t hack/api:0.1.0 apps/api
docker build -t hack/web:0.1.0 --build-context repo=. -f apps/web/Dockerfile apps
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
| `LLAMADAS_SAL_TELEFONO` | `openssl rand -hex 32`. Sin ella no levanta. Cambiarla después hace que las huellas viejas no se comparen con las nuevas |
| `CARGOS_REALES` | Quién escribe con datos reales: `correo:cargo` separados por coma, un cargo por correo. Vacío: quien entra con Google solo lee |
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

- **Google.** oauth2-proxy guarda la sesión en una cookie cifrada para `DOMINIO` y sus subdominios. Caddy le pregunta por cada petición a `api.DOMINIO` y, si vale, le pasa a la API el correo en `Remote-User`. La API lo agrega a cada bloque de la auditoría y lo muestra en `/yo`. El cargo sale de `CARGOS_REALES`; quien no está en la lista solo lee. Esa API (`api`) corre con `MODO_DATOS=real`: **solo datos reales**.
- **Demo.** `/demo` deja la cookie `hack_demo` y Caddy manda esas peticiones a `api` como `demo`, que no tiene cargo: ve los datos reales sin cuenta y no escribe. `api-demo`, la misma imagen sobre la base `DEMO_DB` y con `MODO_DATOS=demo`, queda para el bot de Telegram. El contenedor `demo` la llena con `scripts/demo.sh` (datos ficticios), guarda una plantilla y la restaura cada `DEMO_REINICIO_HORAS`. Lo que se haga en la demo no toca la base principal.

Sin sesión, la API responde 401 con `codigo: sin_sesion` y el front manda a `/ingresar`. La landing, `/ingresar`, los archivos del front y `/health` son públicos. Caddy borra cualquier `Remote-User` que mande el navegador y la API no publica puertos, así que solo cree lo que escribe Caddy.

Para el cliente de Google: en Google Cloud, una credencial OAuth de tipo aplicación web con `https://DOMINIO/oauth2/callback` como URI de redirección, y el dominio entre los autorizados de la pantalla de consentimiento. Con los scopes `openid email profile` no hace falta verificación.

## Datos reales

Quien entra con Google o con «Probar la demo» ve solo datos reales. Los datos de ejemplo son del bot de Telegram, para quien no está en `TELEGRAM_IDS_REALES`. Lo separa `MODO_DATOS`, que `compose.yml` fija por servicio:

| Servicio | `MODO_DATOS` | Base | Qué tiene |
|---|---|---|---|
| `api` (Google y «Probar la demo») | `real` | `POSTGRES_DB` | El escenario real del sismo, cargado por el servicio `real` |
| `api-demo` (Telegram) | `demo` | `DEMO_DB` | La demo ficticia de `scripts/demo.sh`, igual que antes |

`GET /modo` responde `{modo, fuente, corte, soloLectura}`. La web lo lee al entrar y pone en la barra lateral «Datos reales · SECOP/RUES (corte …)» o «Demo · datos de ejemplo». El corte es el de `core.corte` en la bodega o, si no lo trae, la firma del contrato del sismo más reciente.

En modo `real` la API rechaza con **409 `solo_en_demo`** todo lo que inventa datos: la demo sintética de entregas (`POST /beneficiarios/demo`), inscribir empresas ficticias (NIT `999…`) y guardar comparaciones de colusión con ellas. La web esconde esos botones, el tour de la demo y los ejemplos con empresas ficticias. Los simulacros (`/demo/ataques`, `/demo/reputacion`, `/demo/redteam`) siguen en los dos modos: se revierten y no tocan los datos del negocio. El agente atacante guarda el resumen de sus corridas y su cola de propuestas, y el panel las marca como simulacro.

**Pagar con datos reales.** Hacen falta tres correos en `CARGOS_REALES`, uno por cargo: `ordenador`, `supervisor` y `tesorero`. Tras cambiar el `.env`, `docker compose up -d api`.

1. El supervisor libera la alerta de un contrato en revisión.
2. El servicio `real` trae las facturas de SECOP II de ese contrato en la siguiente pasada (`SYNC_MINUTOS`), o el ordenador registra una.
3. El supervisor revisa las alertas de la factura, registra el recibido y llama. Las de SECOP suelen traer `cobrada_en_secop`: ya se cobraron allá.
4. El tesorero registra el pago.

KUPO registra la aprobación y la sella; no gira dinero. La cadena no se borra: cada pago de ensayo queda en la base real.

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

Al empujar un tag `vX.Y.Z`, `release` publica las imágenes firmadas y luego `despliegue` las lleva a la VM. La VM no tiene SSH público y GitHub no guarda secretos:

1. El job entra a GCP con Workload Identity Federation (el token OIDC del workflow, sin llaves de GCP) como la cuenta `kupo-despliegue`.
2. Esa cuenta solo puede leer dos secretos de Secret Manager, la llave SSH de despliegue (`kupo-despliegue-llave`) y la huella de la VM (`kupo-despliegue-huella`), y abrir el túnel de IAP a la instancia `l2m-app`.
3. Por el túnel corre [`desplegar.sh`](desplegar.sh) en la VM. Recibe por stdin el token de GHCR del job y el `compose.yml` del tag, y luego:
   - deja ese compose y pone `VERSION` e `IMAGENES=ghcr.io/fozzy3/hack-croma` en el `.env`;
   - inicia sesión en GHCR en una carpeta temporal, que se borra al salir;
   - con el candado `/srv/hack/.despliegue.lock`, el mismo de los scripts a mano, corre `docker compose pull` y `docker compose up -d --wait --remove-orphans`;
   - vuelve a sembrar la demo: borra `hack_demo` y su plantilla, y espera «plantilla de la demo guardada».
4. Espera a que `https://api.<DOMINIO>/health` responda `UP`.

Si el despliegue o `/health` fallan, vuelve a la versión, las imágenes y el compose de antes. Para desplegar o volver atrás a mano: *Actions → despliegue → Run workflow* con la versión (p. ej. `0.2.0`).

El `compose.override.yml` de la VM (red del proxy de afuera, sin puertos) no se toca: Compose lo suma solo.

### Configuración

En el repositorio hacen falta solo variables (*Settings → Secrets and variables → Actions → Variables*). Ninguna es sensible. Si falta alguna, el trabajo se salta y lo avisa.

| Variable | Valor |
|---|---|
| `GCP_WIF_PROVIDER` | `projects/<número>/locations/global/workloadIdentityPools/github/providers/hack-croma` |
| `GCP_SA` | `kupo-despliegue@<proyecto>.iam.gserviceaccount.com` |
| `GCP_PROYECTO` | `<proyecto>` |
| `GCP_ZONA` | `us-central1-a` |
| `GCP_VM` | `l2m-app` |
| `DOMINIO` | `kupo.lumak.co` |
| `VM_DIRECTORIO` | `/srv/hack` (por defecto) |
| `VM_USUARIO` | `l2m` (por defecto) |

El entorno `produccion` es opcional. Si se le ponen revisores obligatorios, cada despliegue espera aprobación.

En GCP (proyecto `<proyecto>`) ya está creado:

- el pool `github` con el proveedor OIDC `hack-croma`, que solo acepta tokens de `Fozzy3/hack-croma`;
- la cuenta `kupo-despliegue`, que el repo puede usar por `roles/iam.workloadIdentityUser`. No tiene roles en el proyecto, solo:
  - `roles/iap.tunnelResourceAccessor` sobre la instancia `l2m-app`;
  - `roles/secretmanager.secretAccessor` sobre los dos secretos.
- la pública de la llave, en la metadata `ssh-keys` de la instancia, para el usuario `l2m`.

Para cambiar la llave:

1. Generar una nueva: `ssh-keygen -t ed25519 -N '' -f llave`.
2. Subirla con `gcloud secrets versions add kupo-despliegue-llave --data-file llave`.
3. Agregar `llave.pub` a la metadata `ssh-keys` de la instancia y quitar la vieja.

Las migraciones de Flyway corren al arrancar la API. Volver a una versión anterior no deshace las migraciones: la versión vieja arranca sobre el esquema nuevo.
