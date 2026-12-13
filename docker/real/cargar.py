"""Carga una sola vez el escenario REAL del sismo en la base principal (la de quien entra con Google).

Espera a que la API responda y:
  - si la API no tiene bodega (/analisis/estado sin configurar o 503), lo dice y no hace nada: la base queda vacía,
    nunca con datos inventados;
  - si la base ya tiene actores, no vuelve a cargar (nunca corre sobre una base con datos);
  - si está vacía, corre scripts/escenario_sismo.py contra la API: actores, compromisos, rubros, proveedores,
    asignaciones y facturas, todo de SECOP II y el RUES, y cada paso sellado en la auditoría.

Hecho eso (o si la base ya tenía actores), cada SYNC_MINUTOS (30 por defecto; 0 lo apaga) corre
`escenario_sismo.py --nuevos`: solo lo nuevo y real de la bodega (contratos del sismo de las entidades ya cargadas, sus
proveedores y las facturas con CUFE de los contratos aceptados). Es idempotente y deja una sola línea por pasada. Cada
escritura pasa por la API, se sella y los navegadores se enteran por /vivo. Nunca toca la demo: solo corre con la API en
modo real y con bodega. Con SIGTERM (docker compose stop) termina la pasada en curso y sale.

`docker compose up --wait` da por fallido un servicio que termina, así que entre pasadas se queda esperando. Solo sale
con error si la API nunca responde, y entonces Docker lo reinicia.
"""
import json
import os
import signal
import threading
import subprocess
import sys
import time
import urllib.error
import urllib.request

API = os.environ.get("API", "http://api:8080").rstrip("/")
ESPERA_MAXIMA = int(os.environ.get("REAL_ESPERA_SEGUNDOS", "600"))
SYNC_MINUTOS = float(os.environ.get("SYNC_MINUTOS", "30") or 0)
PASADA_MAXIMA = 25 * 60   # una pasada colgada no frena las siguientes
ESCENARIO = [sys.executable, "-I", "/real/escenario_sismo.py", "--api", API, "--municipios", "/real/municipios.json"]

parar = threading.Event()
hijo = None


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
    """0: listo y con datos reales para mantener al día; 2: no hay nada que sincronizar; 1: la API no respondió."""
    limite = time.monotonic() + ESPERA_MAXIMA
    while pedir("/health/readiness", 5)[0] != 200:
        if time.monotonic() > limite:
            log(f"la API ({API}) no respondió en {ESPERA_MAXIMA} s; se reintenta en el próximo arranque")
            return 1
        if parar.wait(5):
            return 2

    codigo, modo = pedir("/modo")
    if codigo == 200 and isinstance(modo, dict) and modo.get("modo") != "real":
        log(f"la API está en modo {modo.get('modo')}: el escenario real solo se carga con MODO_DATOS=real. No se hace nada.")
        return 2

    codigo, estado = pedir("/analisis/estado")
    if codigo != 200 or not isinstance(estado, dict) or not estado.get("configurado"):
        log("la API no tiene la bodega de datos abiertos (ANALISIS_DB_URL vacía o sin respuesta, "
            f"/analisis/estado respondió {codigo}). La base principal queda vacía: no se carga nada inventado.")
        return 2

    codigo, actores = pedir("/actores")
    if codigo != 200:
        log(f"/actores respondió {codigo}; no se carga nada")
        return 2
    if actores:
        log(f"la base principal ya tiene {len(actores)} actores: no se vuelve a cargar, solo se mantiene al día")
        return 0

    log("base principal vacía: se carga el escenario real del sismo desde la bodega (tarda unos minutos)")
    inicio = time.monotonic()
    r = subprocess.run(ESCENARIO)
    if r.returncode != 0:
        log(f"el escenario terminó con error ({r.returncode}). No se repite solo ni se sincroniza: la base pudo quedar "
            "a medias; revisar el log y, si hace falta, vaciar la base y reiniciar este servicio.")
        return 2
    log(f"escenario real cargado en {time.monotonic() - inicio:.0f} s")
    return 0


def pasada():
    """Una corrida de `--nuevos`, una línea en el log. Si la API se cayó, lo dice y espera la próxima."""
    global hijo
    if pedir("/health/readiness", 5)[0] != 200:
        log("sincronización: la API no responde; se intenta en la próxima pasada")
        return
    inicio = time.monotonic()
    hijo = subprocess.Popen(ESCENARIO + ["--nuevos"], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    try:
        salida, _ = hijo.communicate(timeout=PASADA_MAXIMA)
    except subprocess.TimeoutExpired:
        hijo.kill()
        salida, _ = hijo.communicate()
        log(f"sincronización: la pasada pasó de {PASADA_MAXIMA // 60} min y se cortó; lo que alcanzó a entrar quedó")
        return
    finally:
        codigo, hijo = hijo.returncode, None
    lineas = [l for l in (salida or "").splitlines() if l.strip()]
    ultima = lineas[-1] if lineas else "sin salida"
    if codigo != 0 and not parar.is_set():
        log(f"sincronización con error ({codigo}): {ultima}")
    elif not parar.is_set():
        log(f"sincronización: {ultima} ({time.monotonic() - inicio:.0f} s)")


def detener(*_):
    """docker compose stop: no empieza otra pasada y corta la que corre (cada escritura en la API ya es atómica)."""
    parar.set()
    if hijo is not None and hijo.poll() is None:
        hijo.terminate()


if __name__ == "__main__":
    signal.signal(signal.SIGTERM, detener)
    signal.signal(signal.SIGINT, detener)
    estado = main()
    if estado == 1:
        sys.exit(1)
    if estado == 0 and SYNC_MINUTOS > 0:
        log(f"listo; se mantiene al día cada {SYNC_MINUTOS:g} min con lo nuevo de la bodega")
        while not parar.wait(SYNC_MINUTOS * 60):
            pasada()
    else:
        log("listo; queda en espera")
        parar.wait()
    log("detenido")
