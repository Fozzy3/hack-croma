"""Bot de Telegram del asistente: un canal más, encima de POST /asistente.

Solo librería estándar. Long polling con getUpdates, sin webhook. Contrato en
docs/asistente.md. Los logs llevan eventos y códigos, nunca el texto ni el token.
"""

import base64
import hashlib
import json
import logging
import os
import re
import signal
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from collections import deque

log = logging.getLogger("telegram")

ROLES = ("coordinador", "ordenador", "supervisor", "tesorero")
MAX_TEXTO = 1000
MAX_AUDIO = 2 * 1024 * 1024
MAX_MP3 = 10 * 1024 * 1024  # el audio de la rendición de cuentas; Telegram acepta hasta 50 MB
MAX_FOTO = 700_000  # la foto de una entrega; la API la re-codifica sin EXIF ni GPS y no acepta más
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
        # Veeduría ciudadana: abierta a todos y siempre a la API real (es un reporte, no una consulta).
        self.veeduria_api = env.get("VEEDURIA_API", "").strip() or self.api_real
        self.veeduria_token = env.get("VEEDURIA_TOKEN", "").strip()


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

    def subir(self, metodo, campos, archivo, nombre, datos, tipo, espera=60):
        """Un método del Bot API con un archivo (multipart/form-data), p. ej. sendAudio. Un solo intento:
        si falla, el texto ya llegó y el audio es un extra."""
        limite = uuid.uuid4().hex
        partes = []
        for clave, valor in campos.items():
            partes.append(f'--{limite}\r\nContent-Disposition: form-data; name="{clave}"\r\n\r\n{valor}\r\n'.encode())
        partes.append(
            f'--{limite}\r\nContent-Disposition: form-data; name="{archivo}"; filename="{nombre}"\r\n'
            f"Content-Type: {tipo}\r\n\r\n".encode() + datos + b"\r\n"
        )
        partes.append(f"--{limite}--\r\n".encode())
        req = urllib.request.Request(
            self._api + metodo, data=b"".join(partes),
            headers={"Content-Type": f"multipart/form-data; boundary={limite}"},
        )
        try:
            estado, cuerpo = _http(req, espera)
        except (OSError, ValueError) as e:
            log.warning("telegram %s fallo=%s", metodo, type(e).__name__)
            raise ErrorApi(0, "telegram")
        r = _json(cuerpo)
        if estado == 200 and r.get("ok"):
            return r.get("result")
        log.warning("telegram %s estado=%s", metodo, estado)
        raise ErrorApi(estado, "telegram")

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


class Veeduria:
    """Cliente de POST /veeduria/reportes. Contrato en docs/veeduria.md."""

    def __init__(self, base, token, api_token="", dormir=time.sleep):
        self._url = f"{base.rstrip('/')}/veeduria/reportes"
        self._token = token
        self._api_token = api_token
        self._dormir = dormir

    def reportar(self, texto, lat, lon, municipio, reportante, llave):
        cuerpo = json.dumps({"texto": texto, "lat": lat, "lon": lon, "municipio": municipio,
                             "canal": "telegram", "reportante": reportante}).encode()
        cabeceras = {"Content-Type": "application/json", "Accept": "application/json",
                     "X-Veeduria-Token": self._token, "Idempotency-Key": llave}
        if self._api_token:
            cabeceras["X-Api-Token"] = self._api_token
        for intento in range(1, INTENTOS + 1):
            req = urllib.request.Request(self._url, data=cuerpo, headers=cabeceras)
            try:
                estado, crudo = _http(req, 30)
            except (OSError, ValueError) as e:
                log.warning("veeduria fallo=%s intento=%d", type(e).__name__, intento)
                estado, crudo = None, b""
            r = _json(crudo)
            if estado in (200, 201):
                return r
            codigo = r.get("codigo") if isinstance(r, dict) else None
            if estado is not None:
                log.warning("veeduria estado=%s codigo=%s intento=%d", estado, codigo, intento)
            # La Idempotency-Key hace seguro el reintento: la API no cuenta dos veces el mismo mensaje.
            reintentable = estado is None or (estado >= 500 and estado != 503)
            if not reintentable or intento == INTENTOS:
                raise ErrorApi(estado or 0, codigo)
            self._dormir(2 ** intento)
        return {}


class Radar:
    """Cliente del QR de una orden de entrega: GET y POST /entregas/confirmar/{codigo}. Contrato en
    docs/radar-ciudadano.md. Va con el token de la veeduría: la API sabe que es el bot y usa la huella del chat."""

    def __init__(self, base, token, api_token="", dormir=time.sleep):
        self._url = f"{base.rstrip('/')}/entregas/confirmar/"
        self._token = token
        self._api_token = api_token
        self._dormir = dormir

    def _pedir(self, codigo, cuerpo=None, llave=None):
        cabeceras = {"Accept": "application/json", "X-Veeduria-Token": self._token}
        if cuerpo is not None:
            cabeceras["Content-Type"] = "application/json"
            cabeceras["Idempotency-Key"] = llave
        if self._api_token:
            cabeceras["X-Api-Token"] = self._api_token
        datos = None if cuerpo is None else json.dumps(cuerpo).encode()
        for intento in range(1, INTENTOS + 1):
            req = urllib.request.Request(self._url + codigo, data=datos, headers=cabeceras)
            try:
                estado, crudo = _http(req, 30)
            except (OSError, ValueError) as e:
                log.warning("radar fallo=%s intento=%d", type(e).__name__, intento)
                estado, crudo = None, b""
            r = _json(crudo)
            if estado in (200, 201):
                return r
            codigo_error = r.get("codigo") if isinstance(r, dict) else None
            if estado is not None:
                log.warning("radar estado=%s codigo=%s intento=%d", estado, codigo_error, intento)
            reintentable = estado is None or (estado >= 500 and estado != 503)
            if not reintentable or intento == INTENTOS:
                raise ErrorApi(estado or 0, codigo_error)
            self._dormir(2 ** intento)
        return {}

    def entrega(self, codigo):
        return self._pedir(codigo)

    def responder(self, codigo, respuesta, respondente, foto, llave):
        cuerpo = {"respuesta": respuesta, "respondente": respondente}
        if foto:
            cuerpo["foto"] = base64.b64encode(foto).decode()
        return self._pedir(codigo, cuerpo, llave)


class Rendicion:
    """Cliente de GET /rendicion/{municipio} y de su MP3. Contrato en docs/rendicion.md."""

    def __init__(self, api_token="", dormir=time.sleep):
        self._api_token = api_token
        self._dormir = dormir

    def _get(self, url, usuario, timeout, maximo=None):
        cabeceras = {"Remote-User": usuario, "Accept": "application/json, audio/mpeg"}
        if self._api_token:
            cabeceras["X-Api-Token"] = self._api_token
        for intento in range(1, INTENTOS + 1):
            req = urllib.request.Request(url, headers=cabeceras)
            try:
                if maximo is None:
                    estado, crudo = _http(req, timeout)
                else:
                    with urllib.request.urlopen(req, timeout=timeout) as r:
                        estado, crudo = r.status, r.read(maximo + 1)
                    if len(crudo) > maximo:
                        raise ErrorApi(413, "audio_grande")
            except urllib.error.HTTPError as e:
                e.close()
                estado, crudo = e.code, b""
            except (OSError, ValueError) as e:
                log.warning("rendicion fallo=%s intento=%d", type(e).__name__, intento)
                estado, crudo = None, b""
            if estado == 200:
                return crudo
            r = _json(crudo) if maximo is None else {}
            codigo = r.get("codigo") if isinstance(r, dict) else None
            if estado is not None:
                log.warning("rendicion estado=%s codigo=%s intento=%d", estado, codigo, intento)
            reintentable = estado is None or (estado >= 500 and estado != 503)
            if not reintentable or intento == INTENTOS:
                raise ErrorApi(estado or 0, codigo)
            self._dormir(2 ** intento)
        return b""

    def pedir(self, base, usuario, municipio):
        url = f"{base}/rendicion/{urllib.parse.quote(municipio, safe='')}"
        return _json(self._get(url, usuario, 120))

    def audio(self, base, usuario, ruta):
        if not ruta.startswith("/rendicion/audio/"):
            raise ErrorApi(0, "ruta_invalida")
        return self._get(base + ruta, usuario, 60, MAX_MP3)


def _resumen(r):
    """Texto de /resumen: el guion verificado, qué se descartó y la huella sellada."""
    lugar = ", ".join(x for x in (r.get("municipio"), r.get("departamento")) if x)
    v = r.get("verificacion") or {}
    cifras = len(v.get("cifras") or [])
    lineas = [f"🔊 Rendición de cuentas de {lugar}", "", r.get("guion") or ""]
    lineas.append("")
    lineas.append(f"Verificación: {cifras} {'cifra' if cifras == 1 else 'cifras'}, todas en los datos del municipio.")
    descartadas = len(v.get("rechazadas") or [])
    if descartadas:
        lineas.append(
            f"Se {'descartó' if descartadas == 1 else 'descartaron'} {descartadas} "
            f"{'frase' if descartadas == 1 else 'frases'} del borrador de la IA por traer cifras que no estaban en los datos."
        )
    if v.get("fuente") == "plantilla":
        lineas.append("Guion de plantilla, sin IA.")
    sello = "sellada en la cadena" if r.get("sellado") else "sin sellar"
    lineas.append(f"Huella: {r.get('huella')} ({sello})")
    return "\n".join(lineas)


def _mensaje_resumen(e):
    if e.estado == 404:
        return "No reconozco ese municipio. Escribe «municipio, departamento», por ejemplo: /resumen Pereira, Risaralda"
    if e.estado == 400:
        return "Escribe un municipio o su código DIVIPOLA, por ejemplo: /resumen Pereira, Risaralda"
    if e.estado == 429:
        return "Hay muchas consultas en este momento. Espera un minuto y vuelve a intentar."
    return "No pude preparar la rendición de cuentas ahora. Intenta de nuevo en un momento."


def _huella(*partes):
    """SHA-256 con el token del bot adelante, como sal: el ID del chat no sale del bot y no se adivina
    probando IDs. La API además le aplica su propio HMAC antes de guardarlo."""
    return hashlib.sha256(":".join(str(p) for p in partes).encode()).hexdigest()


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
    "/reportar: cuéntanos si la ayuda no llegó a tu vereda (veeduría ciudadana, abierta a todos)\n"
    "/resumen municipio, departamento: rendición de cuentas del municipio, en texto y audio, con su huella\n"
    "/nueva: empieza una conversación nueva\n"
    "/rol coordinador|ordenador|supervisor|tesorero: cambia el rol con el que pregunto\n"
    "/start: qué soy y qué datos ves\n"
    "/ayuda: esta ayuda"
)


# ─── Veeduría ciudadana ──────────────────────────────────
FLUJO_VENCE = 15 * 60  # segundos para terminar un /reportar
BOTON_UBICACION = "📍 Compartir mi ubicación"
BOTON_CANCELAR = "Cancelar"
TECLADO_UBICACION = {
    "keyboard": [[{"text": BOTON_UBICACION, "request_location": True}], [{"text": BOTON_CANCELAR}]],
    "resize_keyboard": True,
    "one_time_keyboard": True,
}
SIN_TECLADO = {"remove_keyboard": True}
PRIVACIDAD = "https://kupo.lumak.co/privacidad"
PIDE_UBICACION = (
    "Veeduría ciudadana: cuéntanos si la ayuda de la emergencia no llegó, llegó incompleta, llegó en mal estado "
    "o si te cobraron por ella. Tu reporte abre una revisión de los contratos de tu municipio.\n\n"
    "1. Toca «" + BOTON_UBICACION + "» (solo usamos el municipio; guardamos la ubicación redondeada a 1 km), "
    "o escribe «municipio, departamento».\n"
    "Con el reporte no guardamos tu número ni tu ID de Telegram, solo una huella para no contarte dos veces. "
    "Al enviarlo autorizas ese uso: " + PRIVACIDAD
)
PIDE_TEXTO = "2. Ahora cuéntanos en pocas palabras qué pasó. Por ejemplo: «En mi vereda no llegó nada»."


def _mensaje_veeduria(e):
    if e.estado == 429:
        return "Ya recibimos varios reportes tuyos en la última hora. Gracias: intenta más tarde si pasa algo nuevo."
    if e.estado == 400:
        return ("No pude ubicar tu municipio. Comparte la ubicación con el botón o escribe «municipio, departamento», "
                "y vuelve a empezar con /reportar.")
    return "No pude guardar el reporte en este momento. Intenta de nuevo con /reportar en unos minutos."


def _recibo(r):
    otros = max(int(r.get("vecinos") or 1) - 1, 0)
    vecinos = (
        "Eres la primera persona que lo reporta en las últimas 24 horas."
        if otros == 0
        else f"{otros} {'vecino más lo reportó' if otros == 1 else 'vecinos más lo reportaron'} en las últimas 24 horas."
    )
    lugar = ", ".join(x for x in (r.get("municipio"), r.get("departamento")) if x)
    contratos = int(r.get("contratos") or 0)
    return (
        f"✅ Recibimos tu reporte {r.get('ticket')}.\n"
        f"Tipo: {r.get('tipoNombre') or r.get('tipo')}. Municipio: {lugar}.\n"
        f"{vecinos}\n"
        f"Lo cruzamos con {contratos} {'contrato' if contratos == 1 else 'contratos'} de la emergencia en tu municipio.\n\n"
        "Es un reporte ciudadano, sin verificar: abre una revisión, no es una acusación. Guarda el número del ticket."
        + _orientacion(r)
    )


# Denuncia asistida: a qué entidad acudir si la ayuda no llegó o llegó incompleta. Solo nombres y sitios
# oficiales raíz; de la Personería no se inventa dirección. El bot orienta, no presenta nada por la persona.
ORIENTA_TIPOS = ("no_llego", "incompleto", "cobro_indebido")


def _orientacion(r):
    if r.get("tipo") not in ORIENTA_TIPOS:
        return ""
    municipio = r.get("municipio") or "tu municipio"
    return (
        "\n\nSi quieres poner una queja formal:\n"
        f"• Personería de {municipio}: recibe quejas ciudadanas y orienta la veeduría. Es el primer paso.\n"
        "• Contraloría General de la República (www.contraloria.gov.co): si se pagó por ayuda que no llegó.\n"
        "• Procuraduría General de la Nación (www.procuraduria.gov.co): si un servidor público certificó o pagó lo que no se entregó.\n"
        "• Fiscalía General de la Nación (www.fiscalia.gov.co): si crees que hubo un delito, como cobrar por la ayuda.\n"
        "Lleva el número del ticket. Nosotros no enviamos la queja por ti."
    )


# ─── Radar ciudadano: QR de la orden de entrega ─────────
CODIGO_QR = re.compile(r"^[A-Za-z2-7]{26}$")
RESPUESTAS_QR = {"✅ Llegó": "llego", "❌ No llegó": "no_llego", "⚠️ Llegó incompleto": "incompleto"}
NOMBRES_QR = {"llego": "Llegó", "no_llego": "No llegó", "incompleto": "Llegó incompleto"}
SIN_FOTO = "Sin foto"
TECLADO_QR = {
    "keyboard": [[{"text": t}] for t in RESPUESTAS_QR] + [[{"text": BOTON_CANCELAR}]],
    "resize_keyboard": True,
    "one_time_keyboard": True,
}
TECLADO_FOTO = {"keyboard": [[{"text": SIN_FOTO}], [{"text": BOTON_CANCELAR}]], "resize_keyboard": True, "one_time_keyboard": True}
PIDE_FOTO = (
    "¿Tienes una foto de la entrega (o del lugar donde debía llegar)? Mándala ahora o toca «" + SIN_FOTO + "».\n"
    "Antes de guardarla le quitamos la ubicación GPS y los datos del celular. Procura que no salgan caras.\n"
    "Al mandarla autorizas que la vea el supervisor: " + PRIVACIDAD
)


def _texto_entrega(e):
    cantidad = e.get("cantidad")
    que = " ".join(str(x) for x in (cantidad, e.get("unidad"), "de" if cantidad else None, e.get("item")) if x)
    return (
        f"Orden de entrega: {que} en {e.get('municipio') or 'tu municipio'}.\n\n"
        "¿Llegó a tu comunidad? Tu respuesta es anónima: no guardamos tu número ni tu ID de Telegram."
    )


def _recibo_qr(r, municipio):
    texto = (
        f"✅ Gracias. Recibimos tu respuesta {r.get('ticket')}: {NOMBRES_QR.get(r.get('respuesta'), r.get('respuesta'))}."
        + (" Con foto." if r.get("foto") else "")
        + "\n\nSi varias personas dicen que no llegó, el supervisor lo mira antes de que se le pague al proveedor. "
        "Es una respuesta ciudadana, sin verificar: no es una acusación."
    )
    return texto + _orientacion({"tipo": r.get("respuesta"), "municipio": municipio})


def _mensaje_qr(e, con_foto=False):
    if e.estado == 404:
        return "Ese código de entrega no existe o ya no sirve. Revisa que escaneaste el QR completo."
    if e.estado == 409:
        return "Ya habías respondido por esta entrega. Gracias."
    if e.estado == 429:
        return "Recibimos muchas respuestas en este momento. Intenta de nuevo en un rato."
    if e.estado == 400 and con_foto:
        return "No pude usar esa foto (solo JPEG o PNG de menos de 700 KB). Vuelve a escanear el QR y responde sin foto."
    if e.estado == 503:
        return "La confirmación de entregas no está activa en este momento."
    return "No pude guardar tu respuesta ahora. Vuelve a escanear el QR en unos minutos."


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
        self.veeduria = Veeduria(config.veeduria_api, config.veeduria_token, config.api_token, dormir)
        self.rendicion = Rendicion(config.api_token, dormir)
        self.radar = Radar(config.veeduria_api, config.veeduria_token, config.api_token, dormir)
        self._reloj = reloj
        # Solo en memoria: ni la ubicación ni el texto del reporte tocan el disco del bot.
        self._flujos = {}
        # Respuestas al QR de una entrega a medio camino; la foto tampoco toca el disco.
        self._confirmaciones = {}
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
    def enviar(self, chat, texto, teclado=None):
        for i in range(0, max(len(texto), 1), MAX_MENSAJE_TELEGRAM):
            extra = {"reply_markup": teclado} if teclado is not None and i == 0 else {}
            try:
                self.tg.llamar("sendMessage", chat_id=chat, text=texto[i:i + MAX_MENSAJE_TELEGRAM] or "…", **extra)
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
        confirmacion = self._confirmacion(chat)
        if confirmacion is not None and ("photo" in m or (texto is not None and not texto.startswith("/"))):
            return self._paso_confirmacion(chat, m, confirmacion, texto)
        if "location" in m:
            return self._ubicacion(chat, m)
        flujo = self._flujo(chat)
        if texto is not None and flujo is not None and not texto.startswith("/"):
            return self._paso(chat, m, flujo, texto)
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
        self.enviar(chat, "Por ahora entiendo texto y notas de voz. Las fotos solo al responder el QR de una entrega.")

    def _clave(self, chat, usuario):
        return f"{chat}:{usuario}"

    def _comando(self, chat, usuario, texto):
        partes = texto.split()
        cmd = partes[0][1:].split("@")[0].lower()
        arg = partes[1].lower() if len(partes) > 1 else ""
        clave = self._clave(chat, usuario)
        conocidos = ("start", "nueva", "rol", "ayuda", "help", "reportar", "cancelar", "resumen")
        log.info("evento=comando comando=%s", cmd if cmd in conocidos else "otro")
        if cmd == "reportar":
            # «/reportar no llegó nada» ya trae el texto: solo falta la ubicación.
            resto = texto.split(maxsplit=1)[1].strip() if len(partes) > 1 else None
            self._flujos[chat] = {"desde": self._reloj(), "texto": resto}
            return self.enviar(chat, PIDE_UBICACION, TECLADO_UBICACION)
        if cmd == "resumen":
            resto = texto.split(maxsplit=1)[1].strip() if len(partes) > 1 else ""
            return self._resumen(chat, usuario, resto)
        if cmd == "start" and len(partes) > 1 and CODIGO_QR.match(partes[1]):
            # t.me/<bot>?start=<código>: alguien escaneó el QR de una orden de entrega.
            return self._iniciar_confirmacion(chat, partes[1].lower())
        if cmd == "cancelar":
            self._flujos.pop(chat, None)
            self._confirmaciones.pop(chat, None)
            return self.enviar(chat, "Listo, no enviamos nada.", SIN_TECLADO)
        if cmd == "start":
            real = self.destino(usuario)[2] == "real"
            datos = (
                "Estás viendo los datos reales."
                if real
                else "Estás viendo la demo, con datos de ejemplo. Para ver los datos reales, pásale tu ID "
                "a quien administra KUPO para que lo agregue a la lista."
            )
            self.enviar(
                chat,
                "Hola. Soy el asistente de KUPO: respondo preguntas sobre el gasto de la emergencia "
                "(cupo, rubros, proveedores, facturas, alertas y auditoría). Solo leo datos: no registro, "
                f"asigno ni pago nada.\n\n{datos}\nTu ID de Telegram: {usuario}\n\n"
                "¿La ayuda no llegó a tu vereda? Repórtalo con /reportar.\nEscribe /ayuda para ver los comandos.\n\n"
                f"Si sigues, autorizas guardar el número de este chat y lo que escribas para responderte: {PRIVACIDAD}",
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
                self.enviar(chat, f"Tu rol es {actual}. Usa /rol coordinador, /rol ordenador, /rol supervisor o /rol tesorero.")
        elif cmd in ("ayuda", "help"):
            self.enviar(chat, AYUDA)
        else:
            self.enviar(chat, "No conozco ese comando.\n\n" + AYUDA)

    # ── Veeduría ciudadana ────────────────────────────────
    def _flujo(self, chat):
        flujo = self._flujos.get(chat)
        if flujo is not None and self._reloj() - flujo["desde"] > FLUJO_VENCE:
            self._flujos.pop(chat, None)
            return None
        return flujo

    def _ubicacion(self, chat, m):
        """Una ubicación compartida abre el reporte aunque no haya escrito /reportar."""
        loc = m.get("location") or {}
        try:
            lat, lon = float(loc["latitude"]), float(loc["longitude"])
        except (KeyError, TypeError, ValueError):
            return self.enviar(chat, "No pude leer esa ubicación. Intenta de nuevo con /reportar.")
        log.info("evento=veeduria_ubicacion")
        flujo = self._flujo(chat) or {"desde": self._reloj(), "texto": None}
        flujo.update(lat=lat, lon=lon, municipio=None)
        self._flujos[chat] = flujo
        if flujo.get("texto"):
            return self._enviar_reporte(chat, m, flujo)
        self.enviar(chat, PIDE_TEXTO, SIN_TECLADO)

    def _paso(self, chat, m, flujo, texto):
        if texto.strip().lower() == BOTON_CANCELAR.lower():
            self._flujos.pop(chat, None)
            return self.enviar(chat, "Listo, no enviamos nada.", SIN_TECLADO)
        if len(texto) > MAX_TEXTO:
            return self.enviar(chat, f"El mensaje es muy largo: el máximo es {MAX_TEXTO} caracteres.")
        if "lat" not in flujo and not flujo.get("municipio"):
            # Sin ubicación todavía: lo que escribe es el municipio.
            log.info("evento=veeduria_municipio")
            flujo["municipio"] = texto.strip()
            if flujo.get("texto"):
                return self._enviar_reporte(chat, m, flujo)
            return self.enviar(chat, PIDE_TEXTO, SIN_TECLADO)
        flujo["texto"] = texto.strip()
        self._enviar_reporte(chat, m, flujo)

    def _enviar_reporte(self, chat, m, flujo):
        self._flujos.pop(chat, None)
        if not self.c.veeduria_token:
            log.warning("evento=veeduria_sin_token")
            return self.enviar(chat, "La veeduría ciudadana no está activa en este momento.", SIN_TECLADO)
        log.info("evento=veeduria_reporte")
        try:
            r = self.veeduria.reportar(
                flujo["texto"], flujo.get("lat"), flujo.get("lon"), flujo.get("municipio"),
                reportante=_huella(self.c.token, "telegram", chat),
                llave="tg-" + _huella(self.c.token, "veeduria", chat, m.get("message_id"))[:40],
            )
        except ErrorApi as e:
            return self.enviar(chat, _mensaje_veeduria(e), SIN_TECLADO)
        self.enviar(chat, _recibo(r), SIN_TECLADO)

    # ── Radar ciudadano: QR de la orden de entrega ───────
    def _confirmacion(self, chat):
        c = self._confirmaciones.get(chat)
        if c is not None and self._reloj() - c["desde"] > FLUJO_VENCE:
            self._confirmaciones.pop(chat, None)
            return None
        return c

    def _iniciar_confirmacion(self, chat, codigo):
        log.info("evento=radar_qr")
        if not self.c.veeduria_token:
            return self.enviar(chat, "La confirmación de entregas no está activa en este momento.")
        try:
            e = self.radar.entrega(codigo)
        except ErrorApi as err:
            return self.enviar(chat, _mensaje_qr(err))
        self._flujos.pop(chat, None)
        self._confirmaciones[chat] = {"desde": self._reloj(), "codigo": codigo, "respuesta": None,
                                      "municipio": e.get("municipio")}
        self.enviar(chat, _texto_entrega(e), TECLADO_QR)

    def _paso_confirmacion(self, chat, m, c, texto):
        if texto is not None and texto.strip().lower() == BOTON_CANCELAR.lower():
            self._confirmaciones.pop(chat, None)
            return self.enviar(chat, "Listo, no enviamos nada.", SIN_TECLADO)
        if c["respuesta"] is None:
            respuesta = RESPUESTAS_QR.get((texto or "").strip())
            if respuesta is None:
                return self.enviar(chat, "Toca una de las opciones: llegó, no llegó o llegó incompleto.", TECLADO_QR)
            c["respuesta"] = respuesta
            return self.enviar(chat, PIDE_FOTO, TECLADO_FOTO)
        foto = None
        if "photo" in m:
            try:
                foto = self._bajar_foto(m["photo"])
            except (ErrorApi, KeyError, TypeError):
                return self.enviar(chat, "No pude bajar la foto. Mándala de nuevo o toca «" + SIN_FOTO + "».", TECLADO_FOTO)
        elif (texto or "").strip().lower() != SIN_FOTO.lower():
            return self.enviar(chat, "Manda una foto o toca «" + SIN_FOTO + "».", TECLADO_FOTO)
        self._confirmaciones.pop(chat, None)
        log.info("evento=radar_respuesta foto=%s", foto is not None)
        try:
            r = self.radar.responder(
                c["codigo"], c["respuesta"], respondente=_huella(self.c.token, "telegram", chat), foto=foto,
                llave="tg-" + _huella(self.c.token, "radar", chat, m.get("message_id"))[:40],
            )
        except ErrorApi as e:
            return self.enviar(chat, _mensaje_qr(e, foto is not None), SIN_TECLADO)
        self.enviar(chat, _recibo_qr(r, c.get("municipio")), SIN_TECLADO)

    def _bajar_foto(self, tamanos):
        """Telegram manda la foto en varios tamaños: el más grande que quepa. Ya viene re-comprimida por Telegram;
        la API igual la vuelve a codificar sin metadatos."""
        caben = [t for t in tamanos if (t.get("file_size") or 0) <= MAX_FOTO]
        elegida = (caben or sorted(tamanos, key=lambda t: t.get("file_size") or 0))[-1 if caben else 0]
        archivo = self.tg.llamar("getFile", file_id=elegida["file_id"])
        return self.tg.descargar(archivo["file_path"], MAX_FOTO)

    # ── Rendición de cuentas ──────────────────────────────
    def _resumen(self, chat, usuario, municipio):
        if not municipio:
            return self.enviar(chat, "¿De qué municipio? Por ejemplo: /resumen Pereira, Risaralda")
        if len(municipio) > 120:
            return self.enviar(chat, _mensaje_resumen(ErrorApi(400)))
        base, remoto, nombre = self.destino(usuario)
        log.info("evento=resumen destino=%s", nombre)
        listo = threading.Event()
        threading.Thread(target=self._escribiendo, args=(chat, listo), daemon=True).start()
        try:
            r = self.rendicion.pedir(base, remoto, municipio)
        except ErrorApi as e:
            return self.enviar(chat, _mensaje_resumen(e))
        finally:
            listo.set()
        self.enviar(chat, _resumen(r))
        if not r.get("audio"):
            return None
        try:
            mp3 = self.rendicion.audio(base, remoto, r["audio"])
            huella = (r.get("huella") or "")[:8]
            self.tg.subir("sendAudio", {"chat_id": chat, "title": f"Rendición de cuentas de {r.get('municipio')}",
                                        "caption": f"Huella {huella}"}, "audio", "rendicion.mp3", mp3, "audio/mpeg")
        except ErrorApi as e:
            log.warning("evento=resumen_sin_audio estado=%s", e.estado)
        return None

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
