"""Qué consulta cada herramienta y cómo. Solo GET, solo a rutas de una lista fija.

La capa HTTP es una función (`Lector`) para poder cambiarla en las pruebas. La de verdad usa la
biblioteca estándar: sin redirecciones (para no mandar la cookie a otro sitio), con tiempo y tamaño
máximos.
"""

from __future__ import annotations

import json
import os
import re
import urllib.error
import urllib.parse
import urllib.request
from collections.abc import Callable
from dataclasses import dataclass, field
from typing import Any

from .saneo import empaquetar, limpiar_texto

API_POR_DEFECTO = "https://api.hack.lumak.co"
TIEMPO_MAXIMO = 40          # /analisis/contrafactual puede tardar la primera vez por fecha
TAMANO_MAXIMO = 5_000_000
AGENTE = "hack-croma-libro-abierto-mcp/0.1"

RUTAS = frozenset({
    "/cuadre", "/alertas", "/analisis/sismo", "/analisis/contrafactual", "/ledger/verify",
    "/beneficiarios/cobertura", "/veeduria/municipios", "/veeduria/alertas",
})
"""Las únicas rutas que se consultan. No hay herramienta que escriba."""

TIPOS_AYUDA = ("mercado", "kit", "agua", "techo", "subsidio", "albergue", "otro")
FECHA = re.compile(r"\d{4}-\d{2}-\d{2}")
TEXTO_CORTO = re.compile(r"[\w .\-áéíóúüñÁÉÍÓÚÜÑ]{1,60}")


class ErrorConsulta(Exception):
    """Algo que el modelo debe ver como resultado (400, 401, caída), no como excepción del servidor."""

    def __init__(self, estado: int | None, cuerpo: Any):
        super().__init__(f"HTTP {estado}")
        self.estado = estado
        self.cuerpo = cuerpo


Lector = Callable[[str, dict[str, str]], Any]
"""(url, encabezados) -> JSON ya leído. Lanza ErrorConsulta."""


class _SinRedirecciones(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):  # noqa: D401
        return None


_ABRIDOR = urllib.request.build_opener(_SinRedirecciones)


def leer_http(url: str, encabezados: dict[str, str]) -> Any:
    pedido = urllib.request.Request(url, headers=encabezados, method="GET")
    try:
        with _ABRIDOR.open(pedido, timeout=TIEMPO_MAXIMO) as r:
            crudo = r.read(TAMANO_MAXIMO + 1)
            estado = r.status
    except urllib.error.HTTPError as e:
        crudo, estado = e.read(TAMANO_MAXIMO + 1), e.code
    except (urllib.error.URLError, TimeoutError, OSError) as e:
        raise ErrorConsulta(None, {"error": f"no se pudo conectar: {e}"}) from None
    if len(crudo) > TAMANO_MAXIMO:
        raise ErrorConsulta(estado, {"error": "la respuesta pasa de 5 MB"})
    try:
        cuerpo = json.loads(crudo.decode("utf-8")) if crudo else None
    except (UnicodeDecodeError, json.JSONDecodeError):
        cuerpo = {"error": "la respuesta no es JSON", "inicio": crudo[:200].decode("utf-8", "replace")}
        if 200 <= estado < 300:
            raise ErrorConsulta(estado, cuerpo) from None
    if not 200 <= estado < 300:
        raise ErrorConsulta(estado, cuerpo)
    return cuerpo


@dataclass
class Config:
    api: str = API_POR_DEFECTO
    cookie: str | None = None
    token: str | None = None
    lector: Lector = field(default=leer_http, repr=False)

    @staticmethod
    def desde_entorno(entorno: dict[str, str] | None = None) -> Config:
        e = os.environ if entorno is None else entorno
        api = (e.get("LIBRO_ABIERTO_API") or API_POR_DEFECTO).strip().rstrip("/")
        partes = urllib.parse.urlsplit(api)
        if partes.scheme not in ("http", "https") or not partes.netloc or partes.query or partes.fragment:
            raise ValueError("LIBRO_ABIERTO_API debe ser una URL http(s) sin consulta, p. ej. https://api.hack.lumak.co")
        cookie = (e.get("LIBRO_ABIERTO_COOKIE") or "").strip() or None
        if cookie is None and (e.get("LIBRO_ABIERTO_DEMO") or "").strip().lower() in ("1", "true", "si", "sí"):
            cookie = "hack_demo=1"
        token = (e.get("LIBRO_ABIERTO_TOKEN") or "").strip() or None
        for nombre, valor in (("LIBRO_ABIERTO_COOKIE", cookie), ("LIBRO_ABIERTO_TOKEN", token)):
            if valor and any(c in valor for c in "\r\n"):
                raise ValueError(f"{nombre} no puede tener saltos de línea")
        return Config(api=api, cookie=cookie, token=token)

    def encabezados(self) -> dict[str, str]:
        h = {"Accept": "application/json", "User-Agent": AGENTE}
        if self.cookie:
            h["Cookie"] = self.cookie
        if self.token:
            h["X-Api-Token"] = self.token
        return h


def url(config: Config, ruta: str, parametros: dict[str, Any] | None = None) -> str:
    if ruta not in RUTAS:
        raise ValueError(f"ruta no permitida: {ruta}")
    limpios = {k: v for k, v in (parametros or {}).items() if v is not None and v != ""}
    consulta = urllib.parse.urlencode(limpios)
    return config.api + ruta + ("?" + consulta if consulta else "")


def consultar(config: Config, ruta: str, parametros: dict[str, Any] | None = None,
              recortar: Callable[[Any], Any] | None = None) -> str:
    """Hace el GET y devuelve el texto empaquetado, también cuando la API responde un error."""
    destino = url(config, ruta, parametros)
    fuente = destino.removeprefix(config.api)
    try:
        dato = config.lector(destino, config.encabezados())
    except ErrorConsulta as e:
        error = {"http": e.estado, "respuesta": e.cuerpo}
        if e.estado == 401:
            error["pista"] = ("La API pide sesión. Define LIBRO_ABIERTO_DEMO=1 para leer la base de la demo, "
                              "o LIBRO_ABIERTO_COOKIE con una sesión válida.")
        return empaquetar({"error": error}, fuente)
    return empaquetar(recortar(dato) if recortar else dato, fuente)


def _texto(valor: str | None, nombre: str) -> str | None:
    if valor is None or not valor.strip():
        return None
    valor = limpiar_texto(valor, 60)
    if not TEXTO_CORTO.fullmatch(valor):
        raise ValueError(f"{nombre}: solo letras, números, espacios, puntos y guiones (máximo 60)")
    return valor


# ── Herramientas: una función por herramienta, sin nada de MCP ──

def cuadre_cupo(config: Config) -> str:
    return consultar(config, "/cuadre")


def alertas_abiertas(config: Config, tipo: str | None = None) -> str:
    tipo = _texto(tipo, "tipo")

    def filtrar(alertas: Any) -> Any:
        if not isinstance(alertas, list):
            return alertas
        abiertas = [a for a in alertas if isinstance(a, dict) and a.get("estado") == "abierta"
                    and (tipo is None or a.get("tipo") == tipo)]
        return {"abiertas": len(abiertas), "tipo": tipo, "alertas": abiertas}

    return consultar(config, "/alertas", recortar=filtrar)


NIT_EMPRESA = re.compile(r"[89]\d{8}")
"""Como en Croma: NIT de empresa, 9 dígitos que empiezan por 8 o 9. Lo demás puede ser una cédula."""


def ocultar_personas(dato: Any) -> Any:
    """SECOP trae contratistas personas naturales (cédula y nombre). No salen de aquí: docs/legal.md."""
    if isinstance(dato, dict) and isinstance(dato.get("contratos"), list):
        for c in dato["contratos"]:
            if isinstance(c, dict) and "doc_proveedor" in c:
                doc = re.sub(r"\D", "", str(c.get("doc_proveedor") or "").split("-")[0])   # sin dígito de verificación
                if not NIT_EMPRESA.fullmatch(doc):
                    c["doc_proveedor"] = "[persona natural u otro documento: oculto]"
                    c["proveedor"] = "[oculto]"
    return dato


def contratos_sismo(config: Config, departamento: str | None = None, limit: int = 20) -> str:
    limite = max(1, min(int(limit), 200))
    return consultar(config, "/analisis/sismo", {"departamento": _texto(departamento, "departamento"), "limit": limite},
                     recortar=ocultar_personas)


def maquina_del_tiempo(config: Config, corte: str | None = None) -> str:
    if corte is not None and corte.strip():
        corte = corte.strip()
        if not FECHA.fullmatch(corte):
            raise ValueError("corte va como AAAA-MM-DD, desde 2026-08-10 hasta hoy")
    else:
        corte = None
    return consultar(config, "/analisis/contrafactual", {"corte": corte})


def verificar_cadena(config: Config) -> str:
    return consultar(config, "/ledger/verify")


def cobertura_ayuda(config: Config, tipo: str | None = None) -> str:
    if tipo is not None and tipo.strip():
        tipo = tipo.strip().lower()
        if tipo not in TIPOS_AYUDA:
            raise ValueError("tipo debe ser uno de " + ", ".join(TIPOS_AYUDA))
    else:
        tipo = None
    return consultar(config, "/beneficiarios/cobertura", {"tipo": tipo})


def reportes_ciudadanos(config: Config, detalle: bool = False) -> str:
    if detalle:
        return consultar(config, "/veeduria/alertas")
    return consultar(config, "/veeduria/municipios")
