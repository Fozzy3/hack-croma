# Despliegue en una VM

Caddy recibe el tráfico, saca los certificados y sirve el front; la API y Postgres quedan en la red interna. ClickHouse no va: la API no lo usa.

> **Antes de abrirlo al público:** se entra con Google o con «Probar la demo», pero el rol (coordinador, ordenador, supervisor o tesorero) se elige en pantalla. Cualquiera que entre puede registrar movimientos. Úsalo solo con datos ficticios.

## Qué hace falta

- Una VM con Linux, Docker con Compose y 2 GB de RAM o más.
- Los puertos 80 y 443 abiertos (TCP, y 443 también en UDP).
- Dos registros DNS hacia la IP de la VM: `tudominio.com` y `api.tudominio.com`. Sin ellos no salen los certificados.
- Una versión publicada (siguiente sección).

## 1. Publicar una versión

```bash
git tag v0.1.0 && git push origin v0.1.0
```

El workflow `release` construye las imágenes `api`, `web`, `db` y `demo`, las publica en GHCR con su SBOM y las firma. La primera vez GitHub las crea privadas: hay que hacerlas públicas en *Packages* o iniciar sesión en la VM con `docker login ghcr.io`.

Sin el workflow, las imágenes se construyen a mano desde la raíz del repo:

```bash
docker build -t hack/api:0.1.0 apps/api
docker build -t hack/web:0.1.0 -f apps/web/Dockerfile apps
docker build -t hack/db:0.1.0 docker/postgres
docker build -t hack/demo:0.1.0 -f docker/demo/Dockerfile .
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
| `ANALISIS_DB_*`, `DEEPINFRA_API_KEY` | Opcionales: sin ellas esos módulos responden 503 |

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

- **Google.** oauth2-proxy guarda la sesión en una cookie cifrada para `DOMINIO` y sus subdominios. Caddy le pregunta por cada petición a `api.DOMINIO` y, si vale, le pasa a la API el correo en `Remote-User`. La API lo agrega a cada bloque de la auditoría y lo muestra en `/yo`. El rol se sigue eligiendo en la página.
- **Demo.** `/demo` deja la cookie `hack_demo` y Caddy manda esas peticiones a `api-demo`, la misma imagen sobre la base `DEMO_DB`. El contenedor `demo` la llena con `scripts/demo.sh`, guarda una plantilla y la restaura cada `DEMO_REINICIO_HORAS`. Lo que se haga en la demo no toca la base principal.

Sin sesión, la API responde 401 con `codigo: sin_sesion` y el front manda a `/ingresar`. La landing, `/ingresar`, los archivos del front y `/health` son públicos. Caddy borra cualquier `Remote-User` que mande el navegador y la API no publica puertos, así que solo cree lo que escribe Caddy.

Para el cliente de Google: en Google Cloud, una credencial OAuth de tipo aplicación web con `https://DOMINIO/oauth2/callback` como URI de redirección, y el dominio entre los autorizados de la pantalla de consentimiento. Con los scopes `openid email profile` no hace falta verificación.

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
