# Contexto: la raíz del repo  ->  docker build -t hack/real -f docker/real/Dockerfile .
# Carga una vez el escenario real del sismo (SECOP II y RUES) en la base principal vacía. Ver docker/real/cargar.py.
FROM python:3.13-alpine
COPY scripts/escenario_sismo.py /real/escenario_sismo.py
COPY apps/web/public/municipios.json /real/municipios.json
COPY docker/real/cargar.py /real/cargar.py
USER nobody
ENTRYPOINT ["python", "-I", "-u", "/real/cargar.py"]
