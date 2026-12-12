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
        self._responder(404, {})

    def do_POST(self):
        s = self.server
        cuerpo = self.rfile.read(int(self.headers.get("Content-Length") or 0))
        if self.path.startswith(f"/bot{TOKEN}/"):
            metodo = self.path.rsplit("/", 1)[1]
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
        })
        if s.fallos_api:
            s.fallos_api -= 1
            return self._responder(500, {"error": "x", "codigo": "error_interno"})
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
        self.srv.audio = b"OggS" + b"\0" * 100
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

    def mandar(self, usuario, texto=None, voz=None, tipo="private"):
        self._id += 1
        m = {"message_id": self._id, "from": {"id": usuario}, "chat": {"id": usuario, "type": tipo}}
        if texto is not None:
            m["text"] = texto
        if voz is not None:
            m["voice"] = voz
        self.srv.updates.append({"update_id": self._id, "message": m})
        self.bot.ciclo(esperar=True)

    def enviados(self):
        return [p["text"] for m, p in self.srv.telegram if m == "sendMessage"]

    def preguntas(self):
        return [a for a in self.srv.api if a["ruta"] == "/asistente"]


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
        self.mandar(OTRO, "/rol revisor")
        self.mandar(OTRO, "hola")
        self.assertEqual(json.loads(self.preguntas()[-1]["cuerpo"])["rol"], "revisor")
        self.mandar(OTRO, "/rol jefe")
        self.assertIn("/rol coordinador", self.enviados()[-1])
        self.mandar(OTRO, "hola")
        self.assertEqual(json.loads(self.preguntas()[-1]["cuerpo"])["rol"], "revisor")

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
            self.mandar(OTRO, "/rol revisor")
        todo = "\n".join(cap.output)
        for prohibido in ("secreta", TOKEN, "secreto", "revisor"):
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
