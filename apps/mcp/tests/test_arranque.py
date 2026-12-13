"""Arranca el servidor de verdad por stdio y le habla en JSON-RPC, con una API falsa en un puerto local."""

import json
import os
import subprocess
import sys
import threading
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[1]
HERRAMIENTAS = {"cuadre_cupo", "alertas_abiertas", "contratos_sismo", "maquina_del_tiempo", "verificar_cadena",
                "cobertura_ayuda", "reportes_ciudadanos"}


class ApiFalsa(BaseHTTPRequestHandler):
    pedidos = []

    def log_message(self, *a):
        pass

    def do_GET(self):
        ApiFalsa.pedidos.append((self.command, self.path, self.headers.get("Cookie")))
        if self.path == "/redirige":
            self.send_response(302)
            self.send_header("Location", "http://otro.ejemplo/")
            self.end_headers()
            return
        cuerpo = json.dumps({"valid": True, "blocks": 3, "brokenAt": None}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(cuerpo)))
        self.end_headers()
        self.wfile.write(cuerpo)


class Arranque(unittest.TestCase):

    @classmethod
    def setUpClass(cls):
        cls.api = ThreadingHTTPServer(("127.0.0.1", 0), ApiFalsa)
        threading.Thread(target=cls.api.serve_forever, daemon=True).start()

    @classmethod
    def tearDownClass(cls):
        cls.api.shutdown()
        cls.api.server_close()

    def test_ayuda(self):
        r = subprocess.run([sys.executable, "-m", "libro_abierto", "--help"], cwd=RAIZ, capture_output=True, text=True,
                           timeout=30)
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn("LIBRO_ABIERTO_API", r.stdout)

    def test_saludo_lista_y_llamada_por_stdio(self):
        entorno = dict(os.environ, LIBRO_ABIERTO_API=f"http://127.0.0.1:{self.api.server_port}", LIBRO_ABIERTO_DEMO="1")
        mensajes = [
            {"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {
                "protocolVersion": "2025-06-18", "capabilities": {}, "clientInfo": {"name": "prueba", "version": "0"}}},
            {"jsonrpc": "2.0", "method": "notifications/initialized"},
            {"jsonrpc": "2.0", "id": 2, "method": "tools/list"},
            {"jsonrpc": "2.0", "id": 3, "method": "tools/call", "params": {"name": "verificar_cadena", "arguments": {}}},
        ]
        proceso = subprocess.Popen([sys.executable, "-m", "libro_abierto"], cwd=RAIZ, env=entorno, text=True,
                                   stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
        respuestas = {}
        try:
            for m in mensajes:
                proceso.stdin.write(json.dumps(m) + "\n")
                proceso.stdin.flush()
                if "id" in m:
                    while True:
                        linea = proceso.stdout.readline()
                        self.assertTrue(linea, proceso.stderr.read() if proceso.poll() is not None else "sin respuesta")
                        r = json.loads(linea)
                        if r.get("id") == m["id"]:
                            respuestas[m["id"]] = r
                            break
        finally:
            proceso.stdin.close()
            proceso.wait(timeout=10)
            proceso.stdout.close()
            proceso.stderr.close()

        self.assertIn("result", respuestas[1], respuestas[1])
        herramientas = respuestas[2]["result"]["tools"]
        self.assertEqual({h["name"] for h in herramientas}, HERRAMIENTAS)
        for h in herramientas:
            self.assertTrue(h["annotations"]["readOnlyHint"], h["name"])
            self.assertFalse(h["annotations"]["destructiveHint"], h["name"])

        resultado = respuestas[3]["result"]
        self.assertFalse(resultado.get("isError"), resultado)
        texto = resultado["content"][0]["text"]
        self.assertTrue(texto.startswith("AVISO"))
        self.assertIn('"valid": true', texto)
        self.assertIn(("GET", "/ledger/verify", "hack_demo=1"), ApiFalsa.pedidos)

    def test_no_sigue_redirecciones(self):
        from libro_abierto.consultas import ErrorConsulta, leer_http
        with self.assertRaises(ErrorConsulta) as e:
            leer_http(f"http://127.0.0.1:{self.api.server_port}/redirige", {"Cookie": "hack_demo=1"})
        self.assertEqual(e.exception.estado, 302)


if __name__ == "__main__":
    unittest.main()
