"""Bot de Telegram del asistente: un canal más, encima de POST /asistente.

Solo librería estándar. Long polling con getUpdates, sin webhook. Contrato en
docs/asistente.md. Los logs llevan eventos y códigos, nunca el texto ni el token.
"""

import json
import logging
import os
import signal
import sys
import threading
import time
import urllib.error
import urllib.request
from collections import deque

log = logging.getLogger("telegram")

ROLES = ("coordinador", "actor", "revisor")
MAX_TEXTO = 1000
MAX_AUDIO = 2 * 1024 * 1024
MAX_MENSAJE_TELEGRAM = 4000  # el límite real es 4096
ESPERA_LARGA = 50  # timeout de getUpdates
INTENTOS = 3


class ErrorApi(Exception):
    """La API respondió con error. `codigo` viene del catálogo, si lo trae."""

    def __init__(self, estado, codigo=None):
        super().__init__(f"{estado} {codigo or ''}".strip())
        self.estado = estado
        self.codigo = codigo


class Config:
    def __init__(self, env):
        self.token = env.get("TELEGRAM_BOT_TOKEN", "").strip()
        self.ids_reales = {
            int(x) for x in env.get("TELEGRAM_IDS_REALES", "").replace(" ", "").split(",") if x.isdigit()
        }
        self.api_real = env.get("ASISTENTE_API_REAL", "").strip() or "http://api:8080"
        self.api_demo = env.get("ASISTENTE_API_DEMO", "").strip() or "http://api-demo:8080"
        self.api_token = env.get("API_TOKEN", "").strip()
        self.telegram = env.get("TELEGRAM_API", "").strip() or "https://api.telegram.org"
        self.datos = env.get("TELEGRAM_DATOS", "").strip() or "/datos"
        self.limite = int(env.get("TELEGRAM_LIMITE_MINUTO", "") or 10)


def _http(req, timeout):
    """Hace la petición y devuelve (estado, cuerpo). Los errores HTTP no son excepción."""
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, r.read()
    except urllib.error.HTTPError as e:
        cuerpo = e.read()
        e.close()
        return e.code, cuerpo


def _json(cuerpo):
    try:
        return json.loads(cuerpo or b"{}")
    except ValueError:
        return {}


class Telegram:
    def __init__(self, base, token, dormir=time.sleep):
        self._api = f"{base.rstrip('/')}/bot{token}/"
        self._archivos = f"{base.rstrip('/')}/file/bot{token}/"
        self._dormir = dormir

    def llamar(self, metodo, espera=15, intentos=INTENTOS, **params):
        """Llama un método del Bot API con reintentos. Devuelve `result`."""
        datos = json.dumps(params).encode()
        for intento in range(1, intentos + 1):
            req = urllib.request.Request(
                self._api + metodo, data=datos, headers={"Content-Type": "application/json"}
            )
            try:
                estado, cuerpo = _http(req, espera)
            except (OSError, ValueError) as e:  # red, timeout
                log.warning("telegram %s fallo=%s intento=%d", metodo, type(e).__name__, intento)
                estado, cuerpo = None, b""
            r = _json(cuerpo)
            if estado == 200 and r.get("ok"):
                return r.get("result")
            if estado is not None:
                log.warning("telegram %s estado=%s intento=%d", metodo, estado, intento)
            reintentable = estado is None or estado == 429 or estado >= 500
            if not reintentable or intento == intentos:
                raise ErrorApi(estado or 0, "telegram")
            pausa = (r.get("parameters") or {}).get("retry_after") or 2 ** intento
            self._dormir(min(pausa, 30))
        return None

    def descargar(self, ruta, maximo):
        req = urllib.request.Request(self._archivos + ruta)
        for intento in range(1, INTENTOS + 1):
            try:
                with urllib.request.urlopen(req, timeout=30) as r:
                    datos = r.read(maximo + 1)
                if len(datos) > maximo:
                    raise ErrorApi(413, "audio_grande")
                return datos
            except (urllib.error.HTTPError, OSError) as e:
                log.warning("telegram descarga fallo=%s intento=%d", type(e).__name__, intento)
                if intento == INTENTOS:
                    raise ErrorApi(502, "descarga")
                self._dormir(2 ** intento)
        return b""


class Asistente:
    """Cliente de POST /asistente y /asistente/voz/texto."""

    def __init__(self, api_token="", dormir=time.sleep):
        self._api_token = api_token
        self._dormir = dormir

    def _post(self, url, usuario, cuerpo, tipo, timeout):
        cabeceras = {"Content-Type": tipo, "Remote-User": usuario, "Accept": "application/json"}
        if self._api_token:
            cabeceras["X-Api-Token"] = self._api_token
        for intento in range(1, INTENTOS + 1):
            req = urllib.request.Request(url, data=cuerpo, headers=cabeceras)
            try:
                estado, crudo = _http(req, timeout)
            except (OSError, ValueError) as e:
                log.warning("asistente fallo=%s intento=%d", type(e).__name__, intento)
                estado, crudo = None, b""
            r = _json(crudo)
            if estado == 200:
                return r
            codigo = r.get("codigo") if isinstance(r, dict) else None
            if estado is not None:
                log.warning("asistente estado=%s codigo=%s intento=%d", estado, codigo, intento)
            # Sin key de DeepInfra no sirve reintentar; los 4xx tampoco.
            reintentable = estado is None or (estado >= 500 and codigo != "servicio_no_disponible")
            if not reintentable or intento == INTENTOS:
                raise ErrorApi(estado or 0, codigo)
            self._dormir(2 ** intento)
        return {}

    def preguntar(self, base, usuario, texto, conversacion, rol):
        cuerpo = {"conversacion": conversacion, "texto": texto, "canal": "telegram", "rol": rol}
        return self._post(f"{base}/asistente", usuario, json.dumps(cuerpo).encode(), "application/json", 90)

    def transcribir(self, base, usuario, audio):
        r = self._post(f"{base}/asistente/voz/texto", usuario, audio, "audio/ogg", 90)
        return (r.get("texto") or "").strip()


class Estado:
    """Conversación y rol de cada chat, en un JSON pequeño en el volumen."""

    def __init__(self, carpeta):
        self._ruta = os.path.join(carpeta, "estado.json")
        self._candado = threading.Lock()
        try:
            with open(self._ruta, encoding="utf-8") as f:
                self._datos = json.load(f)
        except (OSError, ValueError):
            self._datos = {}

    def leer(self, clave):
        with self._candado:
            return dict(self._datos.get(clave, {}))

    def cambiar(self, clave, **valores):
        with self._candado:
            fila = self._datos.setdefault(clave, {})
            fila.update(valores)
            tmp = self._ruta + ".tmp"
            try:
                with open(tmp, "w", encoding="utf-8") as f:
                    json.dump(self._datos, f)
                os.replace(tmp, self._ruta)
            except OSError as e:
                log.error("estado no se pudo guardar fallo=%s", type(e).__name__)


class Limite:
    """Ventana deslizante por chat: `n` mensajes por `ventana` segundos."""

    def __init__(self, n, ventana=60, reloj=time.monotonic):
        self._n, self._ventana, self._reloj = n, ventana, reloj
        self._marcas = {}
        self._candado = threading.Lock()

    def permitir(self, chat):
        ahora = self._reloj()
        with self._candado:
            marcas = self._marcas.setdefault(chat, deque())
            while marcas and ahora - marcas[0] >= self._ventana:
                marcas.popleft()
            if len(marcas) >= self._n:
                return False
            marcas.append(ahora)
            return True


AYUDA = (
    "Pregúntame por el gasto de la emergencia: cupo, rubros, proveedores, facturas, alertas o auditoría. "
    "Puedes escribir o mandar una nota de voz.\n\n"
    "/nueva: empieza una conversación nueva\n"
    "/rol coordinador|actor|revisor: cambia el rol con el que pregunto\n"
    "/start: qué soy y qué datos ves\n"
    "/ayuda: esta ayuda"
)


def _mensaje_error(e):
    if e.codigo == "servicio_no_disponible" or e.estado == 503:
        return "El asistente no está disponible en este momento. Intenta más tarde."
    if e.estado == 429:
        return "Hay muchas preguntas en este momento. Espera un minuto y vuelve a intentar."
    if e.codigo == "audio_grande":
        return "La nota de voz es muy larga: el máximo es 2 MB (unos 2 minutos)."
    return "No pude responder ahora. Intenta de nuevo en un momento."


class Bot:
    def __init__(self, config, dormir=time.sleep, reloj=time.monotonic):
        self.c = config
        self.tg = Telegram(config.telegram, config.token, dormir)
        self.asistente = Asistente(config.api_token, dormir)
        self.estado = Estado(config.datos)
        self.limite = Limite(config.limite, reloj=reloj)
        self._offset = None
        self._chats = {}
        self._candado = threading.Lock()
        self._cupos = threading.BoundedSemaphore(8)

    # ── Identidad ──────────────────────────────────────────
    def destino(self, usuario_id):
        """(url, Remote-User, nombre) según la lista blanca."""
        if usuario_id in self.c.ids_reales:
            return self.c.api_real.rstrip("/"), f"telegram:{usuario_id}", "real"
        return self.c.api_demo.rstrip("/"), "demo", "demo"

    # ── Telegram ───────────────────────────────────────────
    def enviar(self, chat, texto):
        for i in range(0, max(len(texto), 1), MAX_MENSAJE_TELEGRAM):
            try:
                self.tg.llamar("sendMessage", chat_id=chat, text=texto[i:i + MAX_MENSAJE_TELEGRAM] or "…")
            except ErrorApi:
                log.error("no se pudo enviar el mensaje")
                return

    def _escribiendo(self, chat, listo):
        while not listo.is_set():
            try:
                self.tg.llamar("sendChatAction", intentos=1, chat_id=chat, action="typing")
            except ErrorApi:
                pass
            listo.wait(4)

    # ── Mensajes ───────────────────────────────────────────
    def procesar(self, update):
        m = update.get("message")
        if not m or "from" not in m:
            return
        chat = m["chat"]["id"]
        if m["chat"].get("type") != "private":
            # En un grupo, los datos reales de alguien de la lista los verían todos.
            log.info("evento=grupo_ignorado")
            return
        with self._candado:
            candado_chat = self._chats.setdefault(chat, threading.Lock())
        with candado_chat:
            self._procesar(m, chat)

    def _procesar(self, m, chat):
        usuario = m["from"]["id"]
        if not self.limite.permitir(chat):
            log.info("evento=limite")
            self.enviar(chat, "Vas muy rápido: el máximo es %d mensajes por minuto. Espera un momento." % self.c.limite)
            return
        texto = m.get("text")
        if texto is not None:
            if texto.startswith("/"):
                return self._comando(chat, usuario, texto)
            if len(texto) > MAX_TEXTO:
                log.info("evento=texto_largo")
                return self.enviar(chat, f"El mensaje es muy largo: el máximo es {MAX_TEXTO} caracteres.")
            log.info("evento=texto destino=%s", self.destino(usuario)[2])
            return self._responder(chat, usuario, texto)
        if "voice" in m:
            return self._voz(chat, usuario, m["voice"])
        log.info("evento=no_soportado")
        self.enviar(chat, "Por ahora entiendo texto y notas de voz.")

    def _clave(self, chat, usuario):
        return f"{chat}:{usuario}"

    def _comando(self, chat, usuario, texto):
        partes = texto.split()
        cmd = partes[0][1:].split("@")[0].lower()
        arg = partes[1].lower() if len(partes) > 1 else ""
        clave = self._clave(chat, usuario)
        log.info("evento=comando comando=%s", cmd if cmd in ("start", "nueva", "rol", "ayuda", "help") else "otro")
        if cmd == "start":
            real = self.destino(usuario)[2] == "real"
            datos = (
                "Estás viendo los datos reales."
                if real
                else "Estás viendo la demo, con datos ficticios. Para ver los datos reales, pásale tu ID "
                "a quien administra hack-croma para que lo agregue a la lista."
            )
            self.enviar(
                chat,
                "Hola. Soy el asistente de hack-croma: respondo preguntas sobre el gasto de la emergencia "
                "(cupo, rubros, proveedores, facturas, alertas y auditoría). Solo leo datos: no registro, "
                f"asigno ni pago nada.\n\n{datos}\nTu ID de Telegram: {usuario}\n\nEscribe /ayuda para ver los comandos.",
            )
        elif cmd == "nueva":
            self.estado.cambiar(clave, conversacion=None)
            self.enviar(chat, "Listo, empezamos una conversación nueva.")
        elif cmd == "rol":
            if arg in ROLES:
                self.estado.cambiar(clave, rol=arg)
                self.enviar(chat, f"Ahora pregunto como {arg}.")
            else:
                actual = self.estado.leer(clave).get("rol") or "coordinador"
                self.enviar(chat, f"Tu rol es {actual}. Usa /rol coordinador, /rol actor o /rol revisor.")
        elif cmd in ("ayuda", "help"):
            self.enviar(chat, AYUDA)
        else:
            self.enviar(chat, "No conozco ese comando.\n\n" + AYUDA)

    def _responder(self, chat, usuario, texto):
        base, remoto, nombre = self.destino(usuario)
        clave = self._clave(chat, usuario)
        fila = self.estado.leer(clave)
        # Una conversación de la demo no existe en la API real, y al revés.
        conversacion = fila.get("conversacion") if fila.get("destino") == nombre else None
        listo = threading.Event()
        threading.Thread(target=self._escribiendo, args=(chat, listo), daemon=True).start()
        try:
            r = self.asistente.preguntar(base, remoto, texto, conversacion, fila.get("rol") or "coordinador")
        except ErrorApi as e:
            self.enviar(chat, _mensaje_error(e))
            return
        finally:
            listo.set()
        if r.get("conversacion"):
            self.estado.cambiar(clave, conversacion=r["conversacion"], destino=nombre)
        if r.get("bloqueado"):
            log.info("evento=bloqueado motivo=%s", r.get("motivo"))
        self.enviar(chat, r.get("respuesta") or "No tengo una respuesta para eso.")

    def _voz(self, chat, usuario, voz):
        log.info("evento=voz destino=%s", self.destino(usuario)[2])
        if (voz.get("file_size") or 0) > MAX_AUDIO:
            return self.enviar(chat, _mensaje_error(ErrorApi(413, "audio_grande")))
        base, remoto, _ = self.destino(usuario)
        listo = threading.Event()
        threading.Thread(target=self._escribiendo, args=(chat, listo), daemon=True).start()
        try:
            archivo = self.tg.llamar("getFile", file_id=voz["file_id"])
            audio = self.tg.descargar(archivo["file_path"], MAX_AUDIO)
            texto = self.asistente.transcribir(base, remoto, audio)
        except (ErrorApi, KeyError, TypeError) as e:
            self.enviar(chat, _mensaje_error(e if isinstance(e, ErrorApi) else ErrorApi(0)))
            return
        finally:
            listo.set()
        if not texto:
            return self.enviar(chat, "No entendí la nota de voz. ¿La repites o la escribes?")
        self.enviar(chat, f"🎙️ Entendí: {texto}")
        if len(texto) > MAX_TEXTO:
            return self.enviar(chat, f"La pregunta es muy larga: el máximo es {MAX_TEXTO} caracteres.")
        self._responder(chat, usuario, texto)

    # ── Bucle ──────────────────────────────────────────────
    def ciclo(self, esperar=False):
        """Una vuelta de getUpdates. Cada mensaje va en su hilo; un chat a la vez."""
        params = {"timeout": ESPERA_LARGA, "allowed_updates": ["message"]}
        if self._offset is not None:
            params["offset"] = self._offset
        updates = self.tg.llamar("getUpdates", espera=ESPERA_LARGA + 15, **params) or []
        hilos = []
        for u in updates:
            self._offset = u["update_id"] + 1
            self._cupos.acquire()
            h = threading.Thread(target=self._en_hilo, args=(u,), daemon=True)
            h.start()
            hilos.append(h)
        if esperar:
            for h in hilos:
                h.join()
        return len(updates)

    def _en_hilo(self, update):
        try:
            self.procesar(update)
        except Exception as e:  # un mensaje raro no tumba el bot
            log.error("evento=error fallo=%s", type(e).__name__)
        finally:
            self._cupos.release()

    def correr(self, dormir=time.sleep):
        espera = 1
        while True:
            try:
                self.ciclo()
                espera = 1
            except ErrorApi as e:
                log.warning("getUpdates estado=%s, espero %ds", e.estado, espera)
                dormir(espera)
                espera = min(espera * 2, 60)


def main(env=None, quieto=None):
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s", stream=sys.stdout)
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(0))
    quieto = quieto or threading.Event().wait
    c = Config(os.environ if env is None else env)
    if not c.token:
        # Dormido y no caído: con restart: unless-stopped no entra en bucle.
        log.warning("sin TELEGRAM_BOT_TOKEN: el bot no arranca y queda dormido")
        quieto()
        return
    bot = Bot(c)
    espera = 5
    while True:
        try:
            bot.tg.llamar("getMe")
            break
        except ErrorApi as e:
            if e.estado in (401, 404):  # token inválido: reintentar no lo arregla
                log.error("Telegram rechaza el token (estado=%s): el bot queda dormido", e.estado)
                quieto()
                return
            log.warning("Telegram no responde (estado=%s), espero %ds", e.estado, espera)
            time.sleep(espera)
            espera = min(espera * 2, 300)
    log.info("bot listo ids_reales=%d", len(c.ids_reales))
    bot.correr()


if __name__ == "__main__":
    main()
