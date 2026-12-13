"""Pruebas del bot contra un servidor falso que hace de Telegram y de la API del asistente.

    cd apps/telegram && python3 -I -m unittest
"""

import json
import os
import subprocess
import sys
import tempfile
import threading
import time
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import bot

TOKEN = "123:secreto"
CODIGO = "abcdefghijklmnopqrstuvwxyz"  # 26 letras: tiene la forma de un token del QR
REAL, DEMO, OTRO = 111, 222, 333


class Falso(BaseHTTPRequestHandler):
    """Telegram en /bot<token>/ y /file/, la API real en /real y la demo en /demo."""

    def log_message(self, *a):
        pass

    def _responder(self, estado, cuerpo, tipo="application/json"):
        datos = cuerpo if isinstance(cuerpo, bytes) else json.dumps(cuerpo).encode()
        self.send_response(estado)
        self.send_header("Content-Type", tipo)
        self.send_header("Content-Length", str(len(datos)))
        self.end_headers()
        self.wfile.write(datos)

    def do_GET(self):
        s = self.server
        if self.path == f"/file/bot{TOKEN}/voice/nota.ogg":
            return self._responder(200, s.audio, "audio/ogg")
        destino, _, ruta = self.path[1:].partition("/")
        if ruta.startswith("entregas/confirmar/"):
            s.api.append({"destino": destino, "ruta": "/" + ruta, "metodo": "GET", "cabeceras": dict(self.headers)})
            if ruta.endswith(CODIGO):
                return self._responder(200, {"item": "Agua en bloque", "unidad": "unidad", "cantidad": 100,
                                             "municipio": "Pereira, Risaralda"})
            return self._responder(404, {"error": "x", "codigo": "no_encontrado"})
        if ruta.startswith("rendicion/"):
            s.api.append({"destino": destino, "ruta": "/" + ruta, "usuario": self.headers.get("Remote-User"),
                          "metodo": "GET", "cabeceras": dict(self.headers)})
            if ruta.startswith("rendicion/audio/"):
                if s.mp3 is None:
                    return self._responder(404, {"error": "x", "codigo": "no_encontrado"})
                return self._responder(200, s.mp3, "audio/mpeg")
            if s.rendicion_estado != 200:
                return self._responder(s.rendicion_estado, {"error": "x", "codigo": "y"})
            return self._responder(200, s.rendicion)
        self._responder(404, {})

    def do_POST(self):
        s = self.server
        cuerpo = self.rfile.read(int(self.headers.get("Content-Length") or 0))
        if self.path.startswith(f"/bot{TOKEN}/"):
            metodo = self.path.rsplit("/", 1)[1]
            if (self.headers.get("Content-Type") or "").startswith("multipart/form-data"):
                s.telegram.append((metodo, {"multipart": cuerpo}))
                return self._responder(200, {"ok": True, "result": True})
            params = json.loads(cuerpo or b"{}")
            s.telegram.append((metodo, params))
            if metodo == "getUpdates":
                ups, s.updates = s.updates, []
                return self._responder(200, {"ok": True, "result": ups})
            if metodo == "getFile":
                return self._responder(200, {"ok": True, "result": {"file_path": "voice/nota.ogg"}})
            if metodo == "sendMessage" and s.fallos_telegram:
                s.fallos_telegram -= 1
                return self._responder(502, {"ok": False})
            return self._responder(200, {"ok": True, "result": True})
        destino, _, ruta = self.path[1:].partition("/")
        s.api.append({
            "destino": destino,
            "ruta": "/" + ruta,
            "usuario": self.headers.get("Remote-User"),
            "tipo": self.headers.get("Content-Type"),
            "cuerpo": cuerpo,
            "cabeceras": dict(self.headers),
        })
        if s.fallos_api:
            s.fallos_api -= 1
            return self._responder(500, {"error": "x", "codigo": "error_interno"})
        if ruta.startswith("entregas/confirmar/"):
            if s.radar_estado != 201:
                return self._responder(s.radar_estado, {"error": "x", "codigo": "y"})
            pedido = json.loads(cuerpo)
            return self._responder(201, {"ticket": "RC-000007", "respuesta": pedido["respuesta"],
                                         "foto": "foto" in pedido, "huella": "ab" * 32})
        if ruta == "veeduria/reportes":
            if s.veeduria_estado != 201:
                return self._responder(s.veeduria_estado, {"error": "x", "codigo": "y"})
            s.vecinos += 1
            return self._responder(201, {"ticket": "VC-000042", "tipo": "no_llego", "tipoNombre": "No llegó",
                                         "municipio": "Pereira", "departamento": "Risaralda", "reportes": s.vecinos,
                                         "vecinos": s.vecinos, "contratos": 2, "nueva": s.vecinos == 1})
        if ruta == "asistente/voz/texto":
            return self._responder(200, {"texto": "¿cuánto cupo le queda a agua?"})
        if ruta == "asistente":
            pedido = json.loads(cuerpo)
            if "tarjeta" in pedido["texto"]:
                return self._responder(200, {"conversacion": "c-1", "respuesta": "No puedo ayudar con eso.",
                                             "bloqueado": True, "motivo": "datos_sensibles"})
            return self._responder(200, {"conversacion": f"c-{destino}", "respuesta": f"respuesta {destino}",
                                         "bloqueado": False, "motivo": None})
        self._responder(404, {})


class Base(unittest.TestCase):
    def setUp(self):
        self.srv = ThreadingHTTPServer(("127.0.0.1", 0), Falso)
        self.srv.updates, self.srv.telegram, self.srv.api = [], [], []
        self.srv.fallos_api = self.srv.fallos_telegram = 0
        self.srv.veeduria_estado, self.srv.vecinos = 201, 0
        self.srv.radar_estado = 201
        self.srv.audio = b"OggS" + b"\0" * 100
        self.srv.rendicion_estado, self.srv.mp3 = 200, None
        self.srv.rendicion = {
            "municipio": "Pereira", "departamento": "Risaralda", "guion": "En la plataforma hay 1 contrato aceptado.",
            "huella": "ab" * 32, "sellado": True, "audio": None,
            "verificacion": {"fuente": "deepinfra", "cifras": [{"texto": "1"}],
                             "rechazadas": [{"frase": "Se ahorraron 500 millones.", "motivo": "x"}]},
        }
        threading.Thread(target=self.srv.serve_forever, daemon=True).start()
        url = f"http://127.0.0.1:{self.srv.server_port}"
        self.dir = tempfile.TemporaryDirectory()
        self.env = {
            "TELEGRAM_BOT_TOKEN": TOKEN,
            "TELEGRAM_IDS_REALES": f"{REAL}, 999",
            "ASISTENTE_API_REAL": url + "/real",
            "ASISTENTE_API_DEMO": url + "/demo",
            "TELEGRAM_API": url,
            "TELEGRAM_DATOS": self.dir.name,
            "VEEDURIA_TOKEN": "token-veeduria",
        }
        self.ahora = [0.0]
        self.bot = self.nuevo_bot()
        self._id = 0

    def tearDown(self):
        self.srv.shutdown()
        self.srv.server_close()
        self.dir.cleanup()

    def nuevo_bot(self):
        return bot.Bot(bot.Config(self.env), dormir=lambda s: None, reloj=lambda: self.ahora[0])

    def mandar(self, usuario, texto=None, voz=None, tipo="private", ubicacion=None, foto=None):
        self._id += 1
        m = {"message_id": self._id, "from": {"id": usuario}, "chat": {"id": usuario, "type": tipo}}
        if texto is not None:
            m["text"] = texto
        if voz is not None:
            m["voice"] = voz
        if ubicacion is not None:
            m["location"] = {"latitude": ubicacion[0], "longitude": ubicacion[1]}
        if foto is not None:
            m["photo"] = foto
        self.srv.updates.append({"update_id": self._id, "message": m})
        self.bot.ciclo(esperar=True)

    def enviados(self):
        return [p["text"] for m, p in self.srv.telegram if m == "sendMessage"]

    def preguntas(self):
        return [a for a in self.srv.api if a["ruta"] == "/asistente"]

    def reportes(self):
        return [a for a in self.srv.api if a["ruta"] == "/veeduria/reportes"]


class Ruteo(Base):
    def test_lista_blanca_va_a_la_api_real(self):
        self.mandar(REAL, "¿cuánto cupo le queda a agua?")
        a = self.preguntas()[-1]
        self.assertEqual(a["destino"], "real")
        self.assertEqual(a["usuario"], f"telegram:{REAL}")
        pedido = json.loads(a["cuerpo"])
        self.assertEqual(pedido["canal"], "telegram")
        self.assertEqual(pedido["rol"], "coordinador")
        self.assertIsNone(pedido["conversacion"])
        self.assertEqual(self.enviados()[-1], "respuesta real")

    def test_fuera_de_la_lista_va_a_la_demo(self):
        self.mandar(OTRO, "hola")
        a = self.preguntas()[-1]
        self.assertEqual((a["destino"], a["usuario"]), ("demo", "demo"))
        self.assertEqual(self.enviados()[-1], "respuesta demo")

    def test_sigue_la_conversacion_y_la_persiste(self):
        self.mandar(OTRO, "uno")
        self.mandar(OTRO, "dos")
        self.assertEqual(json.loads(self.preguntas()[-1]["cuerpo"])["conversacion"], "c-demo")
        self.bot = self.nuevo_bot()  # como si el contenedor se reiniciara
        self.mandar(OTRO, "tres")
        self.assertEqual(json.loads(self.preguntas()[-1]["cuerpo"])["conversacion"], "c-demo")

    def test_bloqueado_responde_la_negativa_tal_cual(self):
        self.mandar(OTRO, "mi tarjeta es 4111")
        self.assertEqual(self.enviados()[-1], "No puedo ayudar con eso.")

    def test_grupos_se_ignoran(self):
        self.mandar(REAL, "hola", tipo="group")
        self.assertEqual(self.preguntas(), [])
        self.assertEqual(self.enviados(), [])

    def test_avisa_escribiendo(self):
        self.mandar(OTRO, "hola")
        acciones = [p for m, p in self.srv.telegram if m == "sendChatAction"]
        self.assertTrue(acciones)
        self.assertEqual(acciones[0]["action"], "typing")


class Comandos(Base):
    def test_start_dice_demo_o_real_y_el_id(self):
        self.mandar(OTRO, "/start")
        self.assertIn("demo", self.enviados()[-1])
        self.assertIn(str(OTRO), self.enviados()[-1])
        self.mandar(REAL, "/start@HackCromaBot")
        self.assertIn("datos reales", self.enviados()[-1])
        self.assertIn(str(REAL), self.enviados()[-1])
        self.assertEqual(self.preguntas(), [])

    def test_nueva_olvida_la_conversacion(self):
        self.mandar(OTRO, "uno")
        self.mandar(OTRO, "/nueva")
        self.mandar(OTRO, "dos")
        self.assertIsNone(json.loads(self.preguntas()[-1]["cuerpo"])["conversacion"])

    def test_rol(self):
        self.mandar(OTRO, "/rol supervisor")
        self.mandar(OTRO, "hola")
        self.assertEqual(json.loads(self.preguntas()[-1]["cuerpo"])["rol"], "supervisor")
        self.mandar(OTRO, "/rol jefe")
        self.assertIn("/rol coordinador", self.enviados()[-1])
        self.mandar(OTRO, "hola")
        self.assertEqual(json.loads(self.preguntas()[-1]["cuerpo"])["rol"], "supervisor")

    def test_ayuda(self):
        self.mandar(OTRO, "/ayuda")
        self.assertIn("/nueva", self.enviados()[-1])


class Robustez(Base):
    def test_limite_por_chat(self):
        for _ in range(10):
            self.mandar(OTRO, "hola")
        self.mandar(OTRO, "hola")
        self.assertEqual(len(self.preguntas()), 10)
        self.assertIn("muy rápido", self.enviados()[-1])
        self.mandar(REAL, "hola")  # otro chat no se ve afectado
        self.assertEqual(len(self.preguntas()), 11)
        self.ahora[0] += 61
        self.mandar(OTRO, "hola")
        self.assertEqual(len(self.preguntas()), 12)

    def test_texto_largo_se_rechaza(self):
        self.mandar(OTRO, "x" * 1001)
        self.assertEqual(self.preguntas(), [])
        self.assertIn("1000", self.enviados()[-1])

    def test_reintenta_si_la_api_falla(self):
        self.srv.fallos_api = 2
        self.mandar(OTRO, "hola")
        self.assertEqual(len(self.preguntas()), 3)
        self.assertEqual(self.enviados()[-1], "respuesta demo")

    def test_si_la_api_no_vuelve_avisa(self):
        self.srv.fallos_api = 5
        self.mandar(OTRO, "hola")
        self.assertIn("No pude responder", self.enviados()[-1])

    def test_reintenta_si_telegram_falla(self):
        self.srv.fallos_telegram = 1
        self.mandar(OTRO, "/ayuda")
        self.assertIn("/nueva", self.enviados()[-1])

    def test_no_registra_contenido_ni_token(self):
        with self.assertLogs("telegram", level="DEBUG") as cap:
            self.srv.fallos_api = 1
            self.mandar(REAL, "pregunta secreta sobre agua")
            self.mandar(OTRO, "/rol supervisor")
        todo = "\n".join(cap.output)
        for prohibido in ("secreta", TOKEN, "secreto", "supervisor"):
            self.assertNotIn(prohibido, todo)


class Voz(Base):
    def test_nota_de_voz(self):
        self.mandar(REAL, voz={"file_id": "f1", "file_size": 104, "duration": 2})
        self.assertIn(("getFile", {"file_id": "f1"}), self.srv.telegram)
        stt, pregunta = self.srv.api[-2], self.srv.api[-1]
        self.assertEqual(stt["ruta"], "/asistente/voz/texto")
        self.assertEqual(stt["tipo"], "audio/ogg")
        self.assertEqual(stt["cuerpo"], self.srv.audio)
        self.assertEqual(stt["usuario"], f"telegram:{REAL}")
        self.assertEqual(json.loads(pregunta["cuerpo"])["texto"], "¿cuánto cupo le queda a agua?")
        self.assertEqual(self.enviados()[-2:], ["🎙️ Entendí: ¿cuánto cupo le queda a agua?", "respuesta real"])

    def test_nota_grande_se_rechaza_sin_bajarla(self):
        self.mandar(OTRO, voz={"file_id": "f1", "file_size": 3 * 1024 * 1024})
        self.assertNotIn("getFile", [m for m, _ in self.srv.telegram])
        self.assertIn("2 MB", self.enviados()[-1])

    def test_nota_que_miente_el_tamano_se_corta(self):
        self.srv.audio = b"\0" * (bot.MAX_AUDIO + 10)
        self.mandar(OTRO, voz={"file_id": "f1"})
        self.assertEqual(self.srv.api, [])
        self.assertIn("2 MB", self.enviados()[-1])


class Radar(Base):
    """/start <código>: la comunidad responde el QR de una orden de entrega, con foto opcional."""

    def confirmaciones(self):
        return [a for a in self.srv.api if a["ruta"].startswith("/entregas/confirmar/") and a.get("metodo") != "GET"]

    def test_responde_no_llego_con_foto_sin_mandar_el_id(self):
        self.mandar(OTRO, f"/start {CODIGO}")
        self.assertIn("Agua en bloque", self.enviados()[-1])
        self.assertIn("Pereira, Risaralda", self.enviados()[-1])
        teclado = [f[0]["text"] for f in self.srv.telegram[-1][1]["reply_markup"]["keyboard"]]
        self.assertIn("❌ No llegó", teclado)
        self.mandar(OTRO, "❌ No llegó")
        self.assertIn("foto", self.enviados()[-1])
        self.mandar(OTRO, foto=[{"file_id": "chica", "file_size": 1000}, {"file_id": "grande", "file_size": 90_000},
                                {"file_id": "enorme", "file_size": 5_000_000}])
        self.assertEqual([p["file_id"] for m, p in self.srv.telegram if m == "getFile"], ["grande"])
        r = self.confirmaciones()[-1]
        self.assertEqual(r["destino"], "real")
        cuerpo = json.loads(r["cuerpo"])
        self.assertEqual(cuerpo["respuesta"], "no_llego")
        self.assertRegex(cuerpo["respondente"], "^[0-9a-f]{64}$")
        self.assertTrue(cuerpo["foto"])
        self.assertEqual(r["cabeceras"]["X-Veeduria-Token"], "token-veeduria")
        self.assertEqual(set(cuerpo), {"respuesta", "respondente", "foto"})  # nada más: ni el chat ni el usuario
        self.assertNotIn(str(OTRO), json.dumps(r["cabeceras"]))
        self.assertIn("RC-000007", self.enviados()[-1])
        self.assertIn("sin verificar", self.enviados()[-1])
        self.assertIn("Personería de Pereira", self.enviados()[-1])
        # La huella es la misma de la veeduría para ese chat: la API no la cuenta dos veces.
        self.mandar(OTRO, "/reportar no llegó nada")
        self.mandar(OTRO, ubicacion=(4.8, -75.7))
        self.assertEqual(json.loads(self.reportes()[-1]["cuerpo"])["reportante"], cuerpo["respondente"])

    def test_sin_foto_y_ya_respondido(self):
        self.mandar(OTRO, f"/start {CODIGO.upper()}")
        self.mandar(OTRO, "no sé")
        self.assertIn("Toca una de las opciones", self.enviados()[-1])
        self.mandar(OTRO, "✅ Llegó")
        self.mandar(OTRO, "Sin foto")
        cuerpo = json.loads(self.confirmaciones()[-1]["cuerpo"])
        self.assertEqual(cuerpo["respuesta"], "llego")
        self.assertNotIn("foto", cuerpo)
        self.assertNotIn("Personería", self.enviados()[-1])
        self.srv.radar_estado = 409
        self.mandar(OTRO, f"/start {CODIGO}")
        self.mandar(OTRO, "⚠️ Llegó incompleto")
        self.mandar(OTRO, "Sin foto")
        self.assertIn("Ya habías respondido", self.enviados()[-1])

    def test_codigo_que_no_existe_y_cancelar(self):
        self.mandar(OTRO, "/start " + "z" * 26)
        self.assertIn("no existe", self.enviados()[-1])
        self.assertEqual(self.confirmaciones(), [])
        self.mandar(OTRO, f"/start {CODIGO}")
        self.mandar(OTRO, "Cancelar")
        self.assertIn("no enviamos nada", self.enviados()[-1])
        self.mandar(OTRO, "❌ No llegó")
        self.assertEqual(self.confirmaciones(), [])
        # /start sin código sigue siendo el saludo.
        self.mandar(OTRO, "/start")
        self.assertIn("Soy el asistente", self.enviados()[-1])


class Veeduria(Base):
    """/reportar: abierto a todos, separado de la lista blanca del asistente, y sin IDs hacia la API."""

    def envios(self):
        return [p for m, p in self.srv.telegram if m == "sendMessage"]

    def test_reportar_pide_ubicacion_con_boton_y_luego_el_texto(self):
        self.mandar(OTRO, "/reportar")
        pedido = self.envios()[-1]
        boton = pedido["reply_markup"]["keyboard"][0][0]
        self.assertTrue(boton["request_location"])
        self.mandar(OTRO, ubicacion=(4.80123, -75.72345))
        self.assertIn("qué pasó", self.enviados()[-1])
        self.assertEqual(self.reportes(), [])
        self.mandar(OTRO, "En mi vereda no llegó nada")
        r = self.reportes()[-1]
        self.assertEqual(r["destino"], "real")  # la veeduría va a la API real aunque no esté en la lista
        cuerpo = json.loads(r["cuerpo"])
        self.assertEqual(cuerpo["texto"], "En mi vereda no llegó nada")
        self.assertEqual((cuerpo["lat"], cuerpo["lon"], cuerpo["canal"]), (4.80123, -75.72345, "telegram"))
        self.assertEqual(r["cabeceras"]["X-Veeduria-Token"], "token-veeduria")
        self.assertTrue(r["cabeceras"]["Idempotency-Key"].startswith("tg-"))
        self.assertNotIn("Remote-User", r["cabeceras"])
        respuesta = self.enviados()[-1]
        self.assertIn("VC-000042", respuesta)
        self.assertIn("sin verificar", respuesta)
        self.assertIn("Pereira, Risaralda", respuesta)
        self.assertIn("primera persona", respuesta)
        self.assertEqual(self.envios()[-1]["reply_markup"], {"remove_keyboard": True})
        self.assertEqual(self.preguntas(), [])  # nada de esto pasó por el asistente

    def test_si_no_llego_orienta_a_que_entidad_acudir(self):
        r = {"ticket": "VC-1", "tipo": "no_llego", "municipio": "Pereira", "departamento": "Risaralda", "vecinos": 1}
        texto = bot._recibo(r)
        self.assertIn("Personería de Pereira", texto)
        for sitio in ("www.contraloria.gov.co", "www.procuraduria.gov.co", "www.fiscalia.gov.co"):
            self.assertIn(sitio, texto)
        self.assertIn("no enviamos la queja", texto)
        self.assertNotIn("Personería", bot._recibo({**r, "tipo": "mala_calidad"}))

    def test_no_manda_el_id_del_chat_a_la_api(self):
        self.mandar(REAL, "/reportar no llegó nada")
        self.mandar(REAL, ubicacion=(4.8, -75.7))
        r = self.reportes()[-1]
        crudo = r["cuerpo"].decode() + json.dumps(r["cabeceras"])
        self.assertNotIn(str(REAL), crudo)
        self.assertRegex(json.loads(r["cuerpo"])["reportante"], "^[0-9a-f]{64}$")
        # El mismo chat da la misma huella (para el límite); otro chat, otra.
        self.mandar(REAL, "/reportar otra vez no llegó")
        self.mandar(REAL, ubicacion=(4.8, -75.7))
        self.mandar(OTRO, "/reportar no llegó")
        self.mandar(OTRO, ubicacion=(4.8, -75.7))
        huellas = [json.loads(x["cuerpo"])["reportante"] for x in self.reportes()]
        self.assertEqual(huellas[0], huellas[1])
        self.assertNotEqual(huellas[0], huellas[2])

    def test_ubicacion_sin_comando_abre_el_reporte_y_cuenta_vecinos(self):
        self.mandar(OTRO, ubicacion=(4.8, -75.7))
        self.mandar(OTRO, "nos cobraron el mercado")
        self.mandar(DEMO, "/reportar")
        self.mandar(DEMO, ubicacion=(4.8, -75.7))
        self.mandar(DEMO, "a mí también me cobraron")
        self.assertEqual(len(self.reportes()), 2)
        self.assertIn("1 vecino más lo reportó", self.enviados()[-1])

    def test_municipio_escrito_en_vez_de_ubicacion(self):
        self.mandar(OTRO, "/reportar")
        self.mandar(OTRO, "Pereira, Risaralda")
        self.mandar(OTRO, "llegó incompleto")
        cuerpo = json.loads(self.reportes()[-1]["cuerpo"])
        self.assertEqual(cuerpo["municipio"], "Pereira, Risaralda")
        self.assertIsNone(cuerpo["lat"])
        self.assertEqual(cuerpo["texto"], "llegó incompleto")

    def test_cancelar_y_vencer(self):
        self.mandar(OTRO, "/reportar")
        self.mandar(OTRO, "Cancelar")
        self.mandar(OTRO, "hola")  # ya no es parte del reporte: va al asistente
        self.assertEqual(self.reportes(), [])
        self.assertEqual(len(self.preguntas()), 1)
        self.mandar(OTRO, "/reportar")
        self.ahora[0] += bot.FLUJO_VENCE + 1
        self.mandar(OTRO, "hola de nuevo")
        self.assertEqual(self.reportes(), [])
        self.assertEqual(len(self.preguntas()), 2)

    def test_errores_de_la_api(self):
        self.srv.veeduria_estado = 429
        self.mandar(OTRO, "/reportar no llegó")
        self.mandar(OTRO, ubicacion=(4.8, -75.7))
        self.assertIn("última hora", self.enviados()[-1])
        self.assertEqual(len(self.reportes()), 1)  # un 429 no se reintenta
        self.srv.veeduria_estado = 400
        self.mandar(OTRO, "/reportar no llegó")
        self.mandar(OTRO, ubicacion=(0.0, -30.0))
        self.assertIn("No pude ubicar", self.enviados()[-1])

    def test_sin_token_no_llama_a_la_api(self):
        self.env["VEEDURIA_TOKEN"] = ""
        self.bot = self.nuevo_bot()
        self.mandar(OTRO, "/reportar no llegó")
        self.mandar(OTRO, ubicacion=(4.8, -75.7))
        self.assertEqual(self.reportes(), [])
        self.assertIn("no está activa", self.enviados()[-1])

    def test_no_registra_texto_ni_ubicacion(self):
        with self.assertLogs("telegram", level="DEBUG") as cap:
            self.mandar(OTRO, "/reportar")
            self.mandar(OTRO, ubicacion=(4.80123, -75.72345))
            self.mandar(OTRO, "secreto de la vereda")
        todo = "\n".join(cap.output)
        for prohibido in ("secreto de la vereda", "4.80123", "75.72345", str(OTRO), "token-veeduria"):
            self.assertNotIn(prohibido, todo)

    def test_ayuda_lo_menciona(self):
        self.mandar(OTRO, "/ayuda")
        self.assertIn("/reportar", self.enviados()[-1])


class Resumen(Base):
    def rendiciones(self):
        return [a for a in self.srv.api if a["ruta"].startswith("/rendicion/")]

    def test_texto_con_verificacion_y_huella(self):
        self.mandar(OTRO, "/resumen Pereira, Risaralda")
        a = self.rendiciones()[-1]
        self.assertEqual((a["destino"], a["ruta"], a["usuario"]), ("demo", "/rendicion/Pereira%2C%20Risaralda", "demo"))
        texto = self.enviados()[-1]
        self.assertIn("Rendición de cuentas de Pereira, Risaralda", texto)
        self.assertIn("En la plataforma hay 1 contrato aceptado.", texto)
        self.assertIn("1 cifra, todas en los datos", texto)
        self.assertIn("Se descartó 1 frase", texto)
        self.assertIn("Huella: " + "ab" * 32 + " (sellada en la cadena)", texto)
        self.assertNotIn("sendAudio", [m for m, _ in self.srv.telegram])

    def test_lista_blanca_va_a_la_api_real(self):
        self.mandar(REAL, "/resumen 66001")
        a = self.rendiciones()[-1]
        self.assertEqual((a["destino"], a["ruta"], a["usuario"]), ("real", "/rendicion/66001", f"telegram:{REAL}"))

    def test_con_mp3_manda_el_audio(self):
        self.srv.mp3 = b"ID3" + b"\0" * 50
        self.srv.rendicion = dict(self.srv.rendicion, audio="/rendicion/audio/" + "ab" * 32)
        self.mandar(OTRO, "/resumen Pereira")
        self.assertEqual(self.rendiciones()[-1]["ruta"], "/rendicion/audio/" + "ab" * 32)
        audios = [p for m, p in self.srv.telegram if m == "sendAudio"]
        self.assertEqual(len(audios), 1)
        cuerpo = audios[0]["multipart"]
        self.assertIn(self.srv.mp3, cuerpo)
        self.assertIn(f'name="chat_id"\r\n\r\n{OTRO}'.encode(), cuerpo)
        self.assertIn(b"Huella abababab", cuerpo)
        self.assertIn(b'filename="rendicion.mp3"', cuerpo)

    def test_si_el_audio_falla_queda_el_texto(self):
        self.srv.rendicion = dict(self.srv.rendicion, audio="/rendicion/audio/" + "cd" * 32)
        self.mandar(OTRO, "/resumen Pereira")
        self.assertIn("Huella:", self.enviados()[-1])
        self.assertNotIn("sendAudio", [m for m, _ in self.srv.telegram])

    def test_sin_municipio_pide_uno(self):
        self.mandar(OTRO, "/resumen")
        self.assertIn("¿De qué municipio?", self.enviados()[-1])
        self.assertEqual(self.rendiciones(), [])

    def test_municipio_desconocido(self):
        self.srv.rendicion_estado = 404
        self.mandar(OTRO, "/resumen Ciudad Gótica")
        self.assertIn("No reconozco ese municipio", self.enviados()[-1])
        self.assertEqual(len(self.rendiciones()), 1)  # un 404 no se reintenta

    def test_reintenta_si_la_api_falla(self):
        self.srv.rendicion_estado = 500
        self.mandar(OTRO, "/resumen Pereira")
        self.assertEqual(len(self.rendiciones()), bot.INTENTOS)
        self.assertIn("No pude preparar", self.enviados()[-1])

    def test_ayuda_lo_menciona(self):
        self.mandar(OTRO, "/ayuda")
        self.assertIn("/resumen", self.enviados()[-1])


class SinToken(unittest.TestCase):
    def test_main_se_duerme(self):
        llamado = []
        bot.main(env={}, quieto=lambda: llamado.append(True))
        self.assertEqual(llamado, [True])

    def test_el_proceso_no_sale(self):
        env = {k: v for k, v in os.environ.items() if not k.startswith("TELEGRAM")}
        p = subprocess.Popen([sys.executable, "-I", bot.__file__], env=env,
                             stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        try:
            time.sleep(1.5)
            self.assertIsNone(p.poll(), "el proceso salió")
            p.terminate()  # SIGTERM: debe salir limpio
            salida, _ = p.communicate(timeout=10)
            self.assertEqual(p.returncode, 0)
            self.assertIn(b"sin TELEGRAM_BOT_TOKEN", salida)
        finally:
            if p.poll() is None:
                p.kill()


if __name__ == "__main__":
    unittest.main()
