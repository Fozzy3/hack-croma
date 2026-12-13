import posixpath
import re
from html import escape
from urllib.parse import urljoin, urlsplit

REPO = "https://github.com/Fozzy3/hack-croma/blob/main/"
IMAGEN_SVG = re.compile(r'<img\b([^>]*?)\bsrc="([^"]+\.svg)"([^>]*?)\s*/?>', re.I)
ENLACE = re.compile(r"\]\(([^)\s#]+)(#[^)\s]*)?\)")
INCLUYE = re.compile(r"^incluye:\s*(\S+)\s*$", re.M)

incluidas = {}


def on_files(files, config):
    """Qué archivo del repo muestra cada página que declara `incluye:`."""
    incluidas.clear()
    for archivo in files.documentation_pages():
        encontrado = INCLUYE.search(open(archivo.abs_src_path, encoding="utf-8").read(400))
        if encontrado:
            incluidas[encontrado.group(1)] = archivo.src_uri
    return files


def on_page_markdown(markdown, page, config, files):
    """Una página con `incluye: ruta/del/README.md` muestra ese archivo del repo.

    Los enlaces relativos del original se reescriben: a otra página del sitio si
    existe, y si no a su copia en GitHub.
    """
    origen = page.meta.get("incluye")
    if not origen:
        return markdown
    raiz = posixpath.dirname(config["config_file_path"])
    with open(posixpath.join(raiz, origen), encoding="utf-8") as archivo:
        texto = archivo.read()
    paginas = {f.src_uri for f in files.documentation_pages()}

    def reemplazo(m):
        destino, ancla = m.group(1), m.group(2) or ""
        if urlsplit(destino).scheme:
            return m.group(0)
        ruta = posixpath.normpath(posixpath.join(posixpath.dirname(origen), destino))
        if ruta.startswith("docs/") and ruta[5:] in paginas:
            return f"]({ruta[5:]}{ancla})"
        if ruta in incluidas:
            return f"]({incluidas[ruta]}{ancla})"
        return f"]({REPO}{ruta}{ancla})"

    return ENLACE.sub(reemplazo, texto)


def on_page_content(html, page, config, files):
    """Si un SVG tiene su `.drawio` al lado, el visor puede ofrecerlo para descargar."""
    site = (config.get("site_url") or "").rstrip("/")
    base = "/" + page.url

    def reemplazo(m):
        antes, src, despues = m.group(1), m.group(2), m.group(3)
        if "data-drawio" in antes + despues:
            return m.group(0)
        svg = urljoin(base, src).lstrip("/")
        fuente = files.get_file_from_path(posixpath.splitext(svg)[0] + ".drawio")
        if fuente is None:
            return m.group(0)
        relativo = posixpath.relpath("/" + fuente.url, posixpath.dirname(base))
        publico = f' data-drawio-publico="{escape(urljoin(site + "/", fuente.url))}"' if site else ""
        return f'<img{antes}src="{src}"{despues} data-drawio="{escape(relativo)}"{publico}>'

    return IMAGEN_SVG.sub(reemplazo, html)
