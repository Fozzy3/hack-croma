# Contexto: apps/  ->  docker build -f apps/web/Dockerfile apps
FROM node:24-alpine AS landing
WORKDIR /build
COPY design-system/package.json design-system/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY design-system/ .
RUN npm run build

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
COPY --from=landing /build/dist/landing/index.html /srv/inicio.html
COPY --from=landing /build/dist/portada-b/index.html /srv/inicio-b.html
COPY --from=landing /build/dist/ingresar/index.html /srv/ingresar.html
COPY --from=landing /build/dist/privacidad/index.html /srv/privacidad.html
COPY --from=landing /build/dist/terminos/index.html /srv/terminos.html
COPY --from=landing /build/dist/cookies/index.html /srv/cookies.html
COPY --from=landing /build/dist/accesibilidad/index.html /srv/accesibilidad.html
COPY --from=landing /build/dist/seguridad/index.html /srv/seguridad.html
COPY --from=build /build/dist/web/browser /srv
COPY web/public/.well-known /srv/.well-known
USER caddy
