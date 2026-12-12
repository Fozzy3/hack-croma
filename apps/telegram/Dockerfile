# Contexto: apps/telegram  ->  docker build -t hack/telegram apps/telegram
FROM python:3.13-alpine

# La imagen base tarda en recoger los parches de Alpine.
RUN apk upgrade --no-cache

# Usuario sin privilegios. /datos es suyo para que el volumen nazca con ese dueño.
RUN addgroup -S bot && adduser -S bot -G bot && mkdir /datos && chown bot:bot /datos
COPY bot.py /app/bot.py
USER bot
VOLUME /datos

# -I: sin variables PYTHON*, sin site del usuario y sin el directorio actual en el path.
# -u: los logs salen sin búfer.
ENTRYPOINT ["python", "-I", "-u", "/app/bot.py"]
