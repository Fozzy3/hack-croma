FROM node:24-alpine AS build
WORKDIR /build
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# Caddy sirve el front, le pasa la API a su contenedor y saca los certificados solo.
FROM caddy:2.11-alpine
RUN apk upgrade --no-cache && adduser -S -D caddy && chown -R caddy /data /config
COPY Caddyfile /etc/caddy/Caddyfile
COPY --from=build /build/dist/web/browser /srv
USER caddy
