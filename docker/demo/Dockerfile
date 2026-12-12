# Contexto: la raíz del repo  ->  docker build -t hack/demo -f docker/demo/Dockerfile .
FROM alpine:3.22
RUN apk add --no-cache bash curl jq postgresql17-client
COPY scripts/demo.sh /demo/demo.sh
COPY docker/demo/reiniciar.sh /demo/reiniciar.sh
USER nobody
ENTRYPOINT ["/demo/reiniciar.sh"]
