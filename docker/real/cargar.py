"""Carga una sola vez el escenario REAL del sismo en la base principal (la de quien entra con Google).

Espera a que la API responda y:
  - si la API no tiene bodega (/analisis/estado sin configurar o 503), lo dice y no hace nada: la base queda vacía,
    nunca con datos inventados;
  - si la base ya tiene actores, no vuelve a cargar (nunca corre sobre una base con datos);
  - si está vacía, corre scripts/escenario_sismo.py contra la API: actores, compromisos, rubros, proveedores,
    asignaciones y facturas, todo de SECOP II y el RUES, y cada paso sellado en la auditoría.

Hecho eso, se queda quieto (sin consumir nada): `docker compose up --wait` da por fallido un servicio que termina, y
reiniciarlo no cambiaría nada. Solo sale con error si la API nunca responde, y entonces Docker lo reinicia.
"""
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request

API = os.environ.get("API", "http://api:8080").rstrip("/")
ESPERA_MAXIMA = int(os.environ.get("REAL_ESPERA_SEGUNDOS", "600"))


def log(texto):
    print(f"[real] {texto}", flush=True)


def pedir(ruta, timeout=30):
    cab = {"X-Api-Token": os.environ["API_TOKEN"]} if os.environ.get("API_TOKEN") else {}
    try:
        with urllib.request.urlopen(urllib.request.Request(API + ruta, headers=cab), timeout=timeout) as r:
            return r.status, json.loads(r.read().decode() or "null")
    except urllib.error.HTTPError as e:
        return e.code, None
    except (urllib.error.URLError, OSError, ValueError):
        return 0, None


def main():
    limite = time.monotonic() + ESPERA_MAXIMA
    while pedir("/health/readiness", 5)[0] != 200:
        if time.monotonic() > limite:
            log(f"la API ({API}) no respondió en {ESPERA_MAXIMA} s; se reintenta en el próximo arranque")
            return 1
        time.sleep(5)

    codigo, modo = pedir("/modo")
    if codigo == 200 and isinstance(modo, dict) and modo.get("modo") != "real":
        log(f"la API está en modo {modo.get('modo')}: el escenario real solo se carga con MODO_DATOS=real. No se hace nada.")
        return 0

    codigo, estado = pedir("/analisis/estado")
    if codigo != 200 or not isinstance(estado, dict) or not estado.get("configurado"):
        log("la API no tiene la bodega de datos abiertos (ANALISIS_DB_URL vacía o sin respuesta, "
            f"/analisis/estado respondió {codigo}). La base principal queda vacía: no se carga nada inventado.")
        return 0

    codigo, actores = pedir("/actores")
    if codigo != 200:
        log(f"/actores respondió {codigo}; no se carga nada")
        return 0
    if actores:
        log(f"la base principal ya tiene {len(actores)} actores: no se vuelve a cargar")
        return 0

    log("base principal vacía: se carga el escenario real del sismo desde la bodega (tarda unos minutos)")
    inicio = time.monotonic()
    r = subprocess.run([sys.executable, "-I", "/real/escenario_sismo.py", "--api", API,
                        "--municipios", "/real/municipios.json"])
    if r.returncode != 0:
        log(f"el escenario terminó con error ({r.returncode}). No se repite solo: la base pudo quedar a medias; "
            "revisar el log y, si hace falta, vaciar la base y reiniciar este servicio.")
        return 0
    log(f"escenario real cargado en {time.monotonic() - inicio:.0f} s")
    return 0


if __name__ == "__main__":
    if main() != 0:
        sys.exit(1)
    log("listo; queda en espera")
    while True:
        time.sleep(86400)
