# Contexto: apps/  ->  docker build --build-context repo=. -f apps/web/Dockerfile apps
FROM node:24-alpine AS landing
WORKDIR /build
COPY design-system/package.json design-system/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY design-system/ .
RUN npm run build

# La documentación vive en la raíz del repositorio: llega por el contexto adicional «repo».
# Mermaid se sirve desde aquí, porque la CSP no deja cargar código de otro dominio.
FROM node:24-alpine AS mermaid
RUN npm pack mermaid@11.17.2 --silent && tar xzf mermaid-*.tgz package/dist/mermaid.min.js

FROM squidfunk/mkdocs-material:9 AS docs
COPY --from=repo mkdocs.yml README.md CHANGELOG.md /docs/
COPY --from=repo docs /docs/docs
COPY --from=repo apps/api/README.md /docs/apps/api/
COPY --from=repo despliegue/README.md /docs/despliegue/
RUN mkdocs build --strict && sed -i 's|https://unpkg.com/mermaid@11/dist/|/docs/assets/javascripts/|' site/assets/javascripts/bundle.*.min.js
COPY --from=mermaid /package/dist/mermaid.min.js site/assets/javascripts/

FROM node:24-alpine AS build
WORKDIR /build
COPY web/package.json web/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY web/ .
RUN npm run build

# Caddy con el WAF Coraza (reglas OWASP CRS). xcaddy avisa si el módulo no encaja con esta versión de Caddy.
FROM caddy:2.11-builder AS caddy
RUN xcaddy build --with github.com/corazawaf/coraza-caddy/v2

# Caddy sirve la landing en /, el front en el resto, le pasa la API a su contenedor y saca los certificados solo.
FROM caddy:2.11-alpine
COPY --from=caddy /usr/bin/caddy /usr/bin/caddy
RUN apk upgrade --no-cache && adduser -S -D caddy && chown -R caddy /data /config
COPY web/Caddyfile /etc/caddy/Caddyfile
COPY --from=landing /build/dist/_astro /srv/_astro
COPY --from=landing /build/dist/obras /srv/obras
COPY --from=landing /build/dist/favicon.svg /srv/favicon.svg
COPY --from=landing /build/dist/og-image.jpg /srv/og-image.jpg
COPY --from=landing /build/dist/apple-touch-icon.png /srv/apple-touch-icon.png
COPY --from=landing /build/dist/portada-b/index.html /srv/inicio.html
COPY --from=landing /build/dist/sistema /srv/sistema
COPY --from=landing /build/dist/laboratorio /srv/laboratorio
COPY --from=docs /docs/site /srv/docs
COPY --from=landing /build/dist/ingresar/index.html /srv/ingresar.html
COPY --from=landing /build/dist/privacidad/index.html /srv/privacidad.html
COPY --from=landing /build/dist/terminos/index.html /srv/terminos.html
COPY --from=landing /build/dist/cookies/index.html /srv/cookies.html
COPY --from=landing /build/dist/accesibilidad/index.html /srv/accesibilidad.html
COPY --from=landing /build/dist/seguridad/index.html /srv/seguridad.html
COPY --from=build /build/dist/web/browser /srv
COPY web/public/.well-known /srv/.well-known
USER caddy
