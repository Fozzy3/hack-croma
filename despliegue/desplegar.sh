#!/usr/bin/env bash
# Corre en la VM. Lo manda el workflow `despliegue` por SSH; también se puede correr a mano.
#
#   desplegar.sh desplegar VERSION IMAGENES DIRECTORIO [USUARIO]   lleva la VM a esa versión
#   desplegar.sh seco      VERSION IMAGENES DIRECTORIO [USUARIO]   no toca nada: valida el compose y que las imágenes existan
#   desplegar.sh volver    -       -        DIRECTORIO             vuelve a lo que había antes del último despliegue
#
# Por stdin llegan, en este orden: una línea con un token para leer de GHCR (vacía si no hace falta)
# y el compose.yml de la versión (vacío en `volver`). El token no queda en disco ni en `ps`: el login
# usa una carpeta de Docker temporal que se borra al salir.
set -euo pipefail
MODO=$1 VERSION=$2 IMAGENES=$3 DIRECTORIO=$4 USUARIO_GHCR=${5:-github}
CANDADO="$DIRECTORIO/.despliegue.lock"
cd "$DIRECTORIO"

TEMPORAL=$(umask 077 && mktemp -d)
trap 'docker logout ghcr.io >/dev/null 2>&1 || true; rm -rf "$TEMPORAL"' EXIT

IFS= read -r TOKEN || true
if [ -n "$TOKEN" ]; then
  export DOCKER_CONFIG="$TEMPORAL/docker"
  printf '%s' "$TOKEN" | docker login ghcr.io -u "$USUARIO_GHCR" --password-stdin >/dev/null 2>&1 \
    || { echo "No se pudo iniciar sesión en ghcr.io" >&2; exit 1; }
  unset TOKEN
  echo "Sesión en ghcr.io"
fi

# Lo que hay en el .env con VERSION e IMAGENES cambiadas, sin escribirlo.
env_con() { sed -e "s|^VERSION=.*|VERSION=$1|" -e "s|^IMAGENES=.*|IMAGENES=$2|" .env; }
fija() { if grep -q "^$1=" .env; then sed -i "s|^$1=.*|$1=$2|" .env; else echo "$1=$2" >> .env; fi; }
override=(); [ -f compose.override.yml ] && override=(-f compose.override.yml)

case "$MODO" in
  seco)
    # Una copia del .env con la versión nueva, en la carpeta temporal (solo la lee este usuario).
    cat > compose.yml.seco
    env_con "$VERSION" "$IMAGENES" > "$TEMPORAL/env"
    seco=(docker compose -f compose.yml.seco "${override[@]}" --env-file "$TEMPORAL/env")
    if "${seco[@]}" config --quiet; then echo "El compose de $VERSION es válido con este .env"; else rm -f compose.yml.seco; exit 1; fi
    for imagen in $("${seco[@]}" config --images | sort -u); do
      if docker manifest inspect "$imagen" >/dev/null 2>&1; then echo "  existe  $imagen"; else echo "  FALTA   $imagen"; fi
    done
    rm -f compose.yml.seco
    echo "Modo seco: no se cambió nada"
    ;;

  desplegar)
    rm -f .despliegue-anterior # si algo falla antes de guardarlo, `volver` no debe restaurar uno viejo
    cat > compose.yml.nuevo
    exec 9>"$CANDADO"
    flock -w 900 9
    ANTERIOR_VERSION=$(sed -n 's/^VERSION=//p' .env)
    ANTERIOR_IMAGENES=$(sed -n 's/^IMAGENES=//p' .env)
    printf 'VERSION=%s\nIMAGENES=%s\n' "$ANTERIOR_VERSION" "$ANTERIOR_IMAGENES" > .despliegue-anterior
    cp compose.yml compose.yml.anterior
    mv compose.yml.nuevo compose.yml
    fija VERSION "$VERSION"
    fija IMAGENES "$IMAGENES"
    chmod 600 .env
    docker compose pull --quiet
    docker compose up -d --wait --remove-orphans

    # La demo arranca de cero con la versión nueva: se borran su base y su plantilla y el
    # contenedor `demo` las vuelve a llenar con scripts/demo.sh.
    DEMO_DB=$(sed -n 's/^DEMO_DB=//p' .env); DEMO_DB=${DEMO_DB:-hack_demo}
    sql() { docker compose exec -T db sh -c 'psql -U "$POSTGRES_USER" -d postgres -v ON_ERROR_STOP=1 -tAc "$1"' sh "$1" </dev/null >/dev/null; }
    docker compose stop demo api-demo
    sql "DROP DATABASE IF EXISTS \"$DEMO_DB\" WITH (FORCE)"
    sql "DROP DATABASE IF EXISTS \"${DEMO_DB}_plantilla\" WITH (FORCE)"
    sql "CREATE DATABASE \"$DEMO_DB\""
    desde=$(date -u +%FT%TZ)
    docker compose up -d --wait api-demo demo
    # Solo lo que escribió desde ahora: el mismo contenedor guarda los logs de antes.
    registro() { docker compose logs demo --no-log-prefix --since "$desde" </dev/null 2>&1; }
    for _ in $(seq 1 60); do
      grep -q 'plantilla de la demo guardada' <<<"$(registro)" && break
      sleep 5
    done
    registro | tail -3
    grep -q 'plantilla de la demo guardada' <<<"$(registro)" \
      || { echo "La demo no guardó su plantilla en 5 minutos" >&2; exit 1; }
    echo "De $ANTERIOR_VERSION ($ANTERIOR_IMAGENES) a $VERSION ($IMAGENES)"
    ;;

  volver)
    cat >/dev/null
    [ -f .despliegue-anterior ] || { echo "No hay un despliegue anterior guardado" >&2; exit 1; }
    exec 9>"$CANDADO"
    flock -w 900 9
    VERSION=$(sed -n 's/^VERSION=//p' .despliegue-anterior)
    IMAGENES=$(sed -n 's/^IMAGENES=//p' .despliegue-anterior)
    [ -f compose.yml.anterior ] && cp compose.yml.anterior compose.yml
    fija VERSION "$VERSION"
    fija IMAGENES "$IMAGENES"
    chmod 600 .env
    docker compose up -d --wait --remove-orphans
    echo "Se volvió a $VERSION ($IMAGENES)"
    ;;

  *) echo "Modo desconocido: $MODO" >&2; exit 2 ;;
esac
