# Imagen para renderizar en pc143: Node 22, Chromium, ffmpeg y HyperFrames fijado (sin telemetría).
FROM node:22-bookworm
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg chromium fonts-noto-color-emoji fonts-dejavu-core libnss3 libatk-bridge2.0-0 libgbm1 libxkbcommon0 libasound2 libxcomposite1 libxdamage1 libxrandr2 libpango-1.0-0 libcups2 && rm -rf /var/lib/apt/lists/*
RUN npm i -g hyperframes@0.10.40
ENV PUPPETEER_EXECUTABLE_PATH=/usr/bin/chromium CHROME_PATH=/usr/bin/chromium DO_NOT_TRACK=1 HOME=/home/hf
RUN mkdir -p /home/hf && hyperframes telemetry disable && chmod -R a+rwX /home/hf
WORKDIR /w
