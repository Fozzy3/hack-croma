# Despliegue en una VM

Caddy recibe el tráfico, saca los certificados y sirve el front; la API y Postgres quedan en la red interna. ClickHouse no va: la API no lo usa.

> **Antes de abrirlo al público:** el rol (coordinador, actor o revisor) se elige en pantalla y no hay inicio de sesión. Cualquiera con la dirección puede registrar movimientos. Úsalo solo con datos ficticios.

## Qué hace falta

- Una VM con Linux, Docker con Compose y 2 GB de RAM o más.
- Los puertos 80 y 443 abiertos (TCP, y 443 también en UDP).
- Dos registros DNS hacia la IP de la VM: `tudominio.com` y `api.tudominio.com`. Sin ellos no salen los certificados.
- Una versión publicada (siguiente sección).

## 1. Publicar una versión

```bash
git tag v0.1.0 && git push origin v0.1.0
```

El workflow `release` construye las imágenes `api`, `web` y `db`, las publica en GHCR con su SBOM y las firma. La primera vez GitHub las crea privadas: hay que hacerlas públicas en *Packages* o iniciar sesión en la VM con `docker login ghcr.io`.

Sin el workflow, las imágenes se construyen a mano desde la raíz del repo:

```bash
docker build -t hack/api:0.1.0 apps/api
docker build -t hack/web:0.1.0 -f apps/web/Dockerfile apps
docker build -t hack/db:0.1.0 docker/postgres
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
| `API_TOKEN` | `openssl rand -hex 24`. Protege `/ai/**` y las escrituras de `/geo`. |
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
