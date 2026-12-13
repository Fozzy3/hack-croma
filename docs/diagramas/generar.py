# /// script
# requires-python = ">=3.11"
# dependencies = ["fonttools==4.60.1", "brotli==1.1.0"]
# ///
"""Dibuja los SVG de esta carpeta y su README a partir de los .json.

    uv run docs/diagramas/generar.py [nombre ...]

Necesita las fuentes del front: `npm ci` en apps/web, o FUENTES=/ruta/a/node_modules/@fontsource.
Cada SVG queda autocontenido: los íconos y solo las letras que usa van adentro. Falla si un texto no cabe
o si una flecha cruza una caja que no es la suya.
"""
import base64, io, json, os, pathlib, sys
from html import escape

from fontTools import subset
from fontTools.ttLib import TTFont

AQUI = pathlib.Path(__file__).resolve().parent
FUENTES = pathlib.Path(os.environ.get("FUENTES", AQUI.parents[1] / "apps/web/node_modules/@fontsource"))
ORDEN = ["arquitectura", "tecnologias", "recorrido-dinero", "llamada-rutas", "modelo-datos", "despliegue"]

ANCHO = 720  # a 360 px todo se ve a la mitad: por eso ningún texto baja de 22
PAPEL, BLANCO, TINTA, NEGRO = "#f5f5f2", "#ffffff", "#0e0e0e", "#17191b"
GRIS, LINEA, TENUE = "#5b636b", "#d9dde0", "#c9ced2"
BERMELLON, OCRE, VERDE = "#a4332b", "#7d5f2f", "#2f6b4f"
COLOR = {"bloquea": BERMELLON, "retiene": OCRE, "sigue": VERDE, "nota": TINTA}

ARCHIVOS = {"sans": "ibm-plex-sans/files/ibm-plex-sans-latin-400-normal.woff2",
            "fuerte": "ibm-plex-sans/files/ibm-plex-sans-latin-600-normal.woff2",
            "mono": "jetbrains-mono/files/jetbrains-mono-latin-500-normal.woff2"}
METRICA = {}
for clave, ruta in ARCHIVOS.items():
    f = TTFont(FUENTES / ruta)
    METRICA[clave] = (f.getBestCmap(), f["hmtx"], f["head"].unitsPerEm)


def ancho(texto, clase, cuerpo):
    cmap, hmtx, em = METRICA[clase]
    faltan = {c for c in texto if ord(c) not in cmap}
    if faltan:
        sys.exit(f"la fuente no tiene {faltan} (en «{texto}»)")
    return sum(hmtx[cmap[ord(c)]][0] for c in texto) * cuerpo / em


def partir(texto, clase, cuerpo, maximo):
    lineas = [""]
    for palabra in texto.split(" "):
        junto = (lineas[-1] + " " + palabra).strip()
        if ancho(junto, clase, cuerpo) <= maximo:
            lineas[-1] = junto
        elif ancho(palabra, clase, cuerpo) > maximo:
            sys.exit(f"«{palabra}» no cabe en {maximo:.0f} px")
        else:
            lineas.append(palabra)
    return [l for l in lineas if l]


class Diagrama:
    def __init__(self, datos):
        self.d, self.id = datos, datos["id"]
        self.nodos = {n["id"]: n for n in datos["nodos"]}
        self.capas = {c["id"]: c for c in datos.get("capas", [])}
        self.caja = {}        # id -> (x, y, w, h)
        self.fondo, self.medio, self.frente = [], [], []
        self.letras = {k: set(" ") for k in ARCHIVOS}
        self.iconos = {}
        self.rotulos = []     # títulos de grupo

    # --- piezas
    def texto(self, x, y, t, clase="sans", cuerpo=24, color=TINTA, ancla="start", donde=None):
        if cuerpo < 22:
            sys.exit(f"texto muy pequeño: {t}")
        self.letras[clase].update(t)
        a = "" if ancla == "start" else f' text-anchor="{ancla}"'
        (self.medio if donde is None else donde).append(
            f'<text class="{clase}" x="{x:g}" y="{y:g}" font-size="{cuerpo}" fill="{color}"{a}>{escape(t)}</text>')

    def icono(self, nombre, x, y, lado, sello=True):
        crudo = (AQUI / "iconos" / f"{nombre}.svg").read_bytes()
        self.iconos[nombre] = f"data:image/svg+xml;base64,{base64.b64encode(crudo).decode()}"
        if sello:
            self.medio.append(f'<rect x="{x}" y="{y}" width="{lado}" height="{lado}" rx="10" fill="{BLANCO}" stroke="{LINEA}"/>')
        m = lado * 0.19 if sello else 0
        self.medio.append(f'<use href="#{self.id}-i-{nombre}" x="{x + m:g}" y="{y + m:g}" width="{lado - 2 * m:g}" height="{lado - 2 * m:g}"/>')

    # --- nodos: con y=None solo mide
    def nodo(self, nid, x, y, w, h=None):
        n = self.nodos[nid]
        pinta, tipo, pad = y is not None, n.get("tipo", "tarjeta"), 18
        y0 = y or 0
        negro = tipo == "sistema"
        cy, partes = y0 + pad, []
        fuerte, suave = (BLANCO, "#d9dde0") if negro else (TINTA, GRIS)

        if tipo == "tabla":
            filas, cols = n["columnas"], n.get("en", 1)
            por = -(-len(filas) // cols)
            alto = 46 + por * 38 + 8
            if pinta:
                self.medio.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h or alto}" fill="{BLANCO}" stroke="{TINTA}" stroke-width="1.5"/>'
                                  f'<rect x="{x}" y="{y}" width="{w}" height="46" fill="{TINTA}"/>')
                if ancho(n["nombre"], "fuerte", 24) > w - 24:
                    sys.exit(f"nombre de tabla muy largo: {n['nombre']}")
                self.texto(x + 14, y + 31, n["nombre"], "fuerte", 24, BLANCO)
                if cols > 1:
                    self.medio.append(f'<path d="M{x + w / 2:g} {y + 46}V{y + (h or alto)}" stroke="#e3e6e8"/>')
                for i, (llave, col) in enumerate(filas):
                    cx, fy = x + 14 + (i // por) * w / cols, y + 46 + (i % por) * 38
                    if i % por:
                        self.medio.append(f'<path d="M{x + (i // por) * w / cols:g} {fy}h{w / cols:g}" stroke="#e3e6e8"/>')
                    self.texto(cx, fy + 27, llave, "mono", 22, {"PK": OCRE, "FK": VERDE}.get(llave, GRIS))
                    if ancho(col, "mono", 22) > w / cols - 58:
                        sys.exit(f"columna muy larga: {nid}.{col}")
                    self.texto(cx + 38, fy + 27, col, "mono", 22, TINTA if llave else "#3d434a")
            return alto

        util = w - 2 * pad
        ic = n.get("icono")
        compacta = tipo == "pieza"
        lado = 48 if compacta else 56
        al_lado = bool(ic) and (w >= 330 or compacta)
        tx = x + pad + (lado + 16 if al_lado else 0)
        tw = util - (lado + 16 if al_lado else 0)
        if compacta:
            cy = y0 + 13
        if ic and not al_lado:
            if pinta:
                self.icono(ic, x + pad, cy, 52)
            if n.get("rotulo"):
                for i, l in enumerate(partir(n["rotulo"], "mono", 22, util - 64)):
                    partes.append((x + pad + 64, cy + 34 + i * 26, l, "mono", 22, suave))
            cy += 52 + 10
        elif n.get("rotulo"):
            for l in partir(n["rotulo"], "mono", 22, tw):
                partes.append((tx, cy + 20, l, "mono", 22, suave))
                cy += 28
        if al_lado and pinta:
            self.icono(ic, x + pad, y0 + (13 if compacta else pad), lado)
        for l in partir(n["nombre"], "fuerte", 25 if compacta else 28, tw):
            partes.append((tx, cy + 25, l, "fuerte", 25 if compacta else 28, fuerte))
            cy += 31 if compacta else 34
        for t in ([n["texto"]] if isinstance(n.get("texto"), str) else n.get("texto", [])):
            for l in partir(t, "sans", 22 if compacta else 24, tw):
                partes.append((tx, cy + 22, l, "sans", 22 if compacta else 24, suave))
                cy += 28 if compacta else 31
        if al_lado:
            cy = max(cy, y0 + (13 if compacta else pad) + lado)
        for titulo, tipo_regla, filas in n.get("reglas", []):
            color = COLOR[tipo_regla]
            cy += 14
            if pinta:
                self.medio.append(f'<path d="M{x + pad} {cy}h{util}" stroke="{LINEA}"/>')
            for l in partir(titulo, "mono", 22, util):
                partes.append((x + pad, cy + 30, l, "mono", 22, color))
                cy += 28
            cy += 12
            sangria = max([ancho(c, "mono", 22) for c, _ in filas] + [0])
            sangria = sangria + 14 if sangria else 0
            aparte = sangria > util * 0.35   # códigos largos: cada uno en su renglón
            sangria = 0 if aparte else sangria
            for codigo, t in filas:
                if codigo:
                    partes.append((x + pad, cy + 23, codigo, "mono", 22, color))
                    cy += 28 if aparte else 0
                for l in partir(t, "sans", 23, util - sangria):
                    partes.append((x + pad + sangria, cy + 23, l, "sans", 23, TINTA))
                    cy += 30
                cy += 5
        alto = cy - y0 + (13 if compacta else pad)
        if pinta:
            alto = h or alto
            trazo = {"persona": (TINTA, 2, ""), "condicional": ("#8b9299", 2, ' stroke-dasharray="3 5"'),
                     "sistema": (NEGRO, 2, ""), "nota": ("#e3c97a", 1.5, "")}.get(tipo, (LINEA, 1.5, ""))
            relleno = {"sistema": NEGRO, "nota": "#fff6d9"}.get(tipo, BLANCO)
            # La caja va antes que el ícono ya pintado.
            marca = f'<rect x="{x}" y="{y}" width="{w}" height="{alto:g}" rx="8" fill="{relleno}" stroke="{trazo[0]}" stroke-width="{trazo[1]}"{trazo[2]}/>'
            self.medio.insert(self.inicio, marca)
            for p in partes:
                self.texto(*p)
        return alto

    def poner(self, nid, x, y, w, h=None):
        n = self.nodos[nid]
        alto = h or self.nodo(nid, x, None, w)
        previo = self.medio
        self.medio, self.inicio = [], 0
        self.nodo(nid, x, y, w, alto)
        if n.get("numero"):
            cx = max(x + 2, 22)
            self.medio.append(f'<circle cx="{cx}" cy="{y + 2}" r="19" fill="{TINTA}"/>')
            self.texto(cx, y + 10, str(n["numero"]), "fuerte", 23, BLANCO, "middle")
        dentro = "".join(self.medio)
        detalle = n.get("descripcion") or ""
        ayuda = f"<title>{escape(n['nombre'])}{': ' + escape(detalle) if detalle else ''}</title>"
        self.medio = previo + [f'<g id="{nid}">{ayuda}{dentro}</g>']
        self.caja[nid] = (x, y, w, alto)
        return alto

    # --- bloques: cada uno devuelve la y donde termina
    def bloques(self, lista, x, y, w):
        for i, b in enumerate(lista):
            if i or "antes" in b:
                y += b.get("antes", 76)
            if "fila" in b:
                hueco = b.get("hueco", 24)
                partes = b.get("anchos", [1] * len(b["fila"]))
                unidad = (w - hueco * (len(partes) - 1)) / sum(partes)
                alto = max(self.nodo(n, 0, None, round(unidad * p)) for n, p in zip(b["fila"], partes))
                cx = x
                for n, p in zip(b["fila"], partes):
                    self.poner(n, round(cx), y, round(unidad * p), alto)
                    cx += unidad * p + hueco
                y += alto
            elif "columnas" in b:
                hueco = b.get("hueco", 24)
                cw = (w - hueco * (len(b["columnas"]) - 1)) / len(b["columnas"])
                fin = y
                for i2, columna in enumerate(b["columnas"]):
                    cy = y
                    for n in columna:
                        cy += self.poner(n, round(x + i2 * (cw + hueco)), cy, round(cw)) + b.get("salto", 44)
                    fin = max(fin, cy - b.get("salto", 44))
                y = fin
            elif "titulo" in b:
                for l in partir(b["titulo"], "fuerte", 30, w):
                    self.texto(x, y + 28, l, "fuerte", 30)
                    y += 38
                for l in partir(b.get("texto", ""), "sans", 24, w) if b.get("texto") else []:
                    self.texto(x, y + 24, l, "sans", 24, GRIS)
                    y += 31
            else:
                y = self.grupo(b, x, y, w)
        return y

    def grupo(self, b, x, y, w):
        c = self.capas[b["capa"]]
        pad = c.get("relleno", 20)
        sitio = len(self.fondo)
        cy = y + 14
        ic = 44 if c.get("icono") else 0
        color = c.get("color", GRIS)
        previo, self.medio = self.medio, []
        for i, l in enumerate(partir(c["nombre"], "mono", 22, w - 2 * pad - ic)):
            self.texto(x + pad + ic, cy + 24, l, "mono", 22, color)
            cy += 29
        if ic:
            self.icono(c["icono"], x + pad, y + 14, 32, sello=False)
        for l in partir(c["texto"], "sans", 23, w - 2 * pad) if c.get("texto") else []:
            self.texto(x + pad, cy + 24, l, "sans", 23, GRIS)
            cy += 30
        self.rotulos.append((c["nombre"], x + pad, y + 14, ic + max(ancho(l, "mono", 22) for l in partir(c["nombre"], "mono", 22, w - 2 * pad - ic)), cy - y - 14))
        cabeza, self.medio = self.medio, previo
        self.medio += cabeza
        fin = self.bloques(b["cuerpo"], x + pad, cy + c.get("aire", 14), w - 2 * pad) + pad
        raya = "" if c.get("icono") == "gcp" else ' stroke-dasharray="6 5"'
        self.fondo.insert(sitio, f'<rect id="{c["id"]}" x="{x}" y="{y}" width="{w}" height="{fin - y:g}" rx="10" fill="none" '
                                 f'stroke="{color if not raya else "#8b9299"}" stroke-width="{1.5 if raya else 2}"{raya}/>')
        self.caja[c["id"]] = (x, y, w, fin - y)
        return fin

    # --- flechas
    def arista(self, a):
        ax, ay, aw, ah = self.caja[a["de"]]
        bx, by, bw, bh = self.caja[a["a"]]
        carril, quiebre = a.get("carril"), None
        if carril is not None:   # sale por un lado, corre por el margen y entra por el mismo lado
            der = carril > ax + aw / 2
            y1 = ay + a.get("sale", ah / 2)
            y2 = by + a.get("entra", bh / 2)
            p = [(ax + aw if der else ax, y1), (carril, y1), (carril, y2)]
            der_b = carril > bx + bw / 2
            p.append((bx + bw if der_b else bx, y2))
            if a.get("baja"):   # termina en el borde de arriba de la caja
                p = p[:2] + [(carril, by)]
        elif min(ay + ah, by + bh) - max(ay, by) > 20:   # misma fila
            y1 = a.get("y", 0) + max(ay, by) + (min(ay + ah, by + bh) - max(ay, by)) / 2
            p = [(ax + aw, y1), (bx, y1)] if ax < bx else [(ax, y1), (bx + bw, y1)]
        else:
            izq, der = max(ax, bx), min(ax + aw, bx + bw)
            x1 = a.get("x", (izq + der) / 2 if der > izq else ax + aw / 2)
            x2 = a.get("x2", x1 if der > izq else bx + bw / 2)
            y1, y2 = (ay + ah, by) if ay < by else (ay, by + bh)
            quiebre = (y1 + y2) / 2 + a.get("codo", 0)
            p = [(x1, y1), (x2, y2)] if x1 == x2 else [(x1, y1), (x1, quiebre), (x2, quiebre), (x2, y2)]
        tipo = a.get("tipo", "principal")
        color = {"principal": TINTA, "apoyo": GRIS, "fk": TINTA, "freno": BERMELLON, "sigue": VERDE}[tipo]
        fk = tipo == "fk"

        def recorte(desde, hacia, cuanto):
            dx, dy = hacia[0] - desde[0], hacia[1] - desde[1]
            largo = max(abs(dx), abs(dy)) or 1
            return (desde[0] + dx / largo * cuanto, desde[1] + dy / largo * cuanto)

        self.cruces(a, p)
        q = p if fk else [recorte(p[0], p[1], 3)] + p[1:-1] + [recorte(p[-1], p[-2], 13)]
        camino = f"M{q[0][0]:g} {q[0][1]:g}"
        for i in range(1, len(q) - 1):   # esquinas de 10 px
            r = 10
            e, s = recorte(q[i], q[i - 1], r), recorte(q[i], q[i + 1], r)
            camino += f"L{e[0]:g} {e[1]:g}Q{q[i][0]:g} {q[i][1]:g} {s[0]:g} {s[1]:g}"
        camino += f"L{q[-1][0]:g} {q[-1][1]:g}"
        raya = "" if fk else ' stroke-dasharray="9 7"'
        s = f'<path class="linea" d="{camino}" fill="none" stroke="{color}" stroke-width="2.2"{raya}/>'
        if fk:
            s += self.patas(p[0], p[1], a.get("desde", "uno"), color) + self.patas(p[-1], p[-2], a.get("muchos", "muchos"), color)
        else:
            (hx, hy), (kx, ky) = p[-1], p[-2]
            ux, uy = (hx - kx) / (max(abs(hx - kx), abs(hy - ky)) or 1), (hy - ky) / (max(abs(hx - kx), abs(hy - ky)) or 1)
            bx0, by0 = hx - ux * 15, hy - uy * 15
            s += f'<path class="punta" d="M{hx:g} {hy:g}L{bx0 - uy * 7:g} {by0 + ux * 7:g}L{bx0 + uy * 7:g} {by0 - ux * 7:g}Z" fill="{color}"/>'
        previo, self.frente_txt = self.medio, []
        if a.get("etiqueta"):
            self.medio = []
            if carril is not None:
                sys.exit("las flechas de carril no llevan etiqueta")
            lado = a.get("lado")
            lx = p[0][0] if len(p) == 2 else (p[1][0] + p[2][0]) / 2
            ly = (p[0][1] + p[-1][1]) / 2 if len(p) == 2 else quiebre
            if a.get("ly"):   # a esta distancia del arranque
                ly = p[0][1] + a["ly"]
            t = ancho(a["etiqueta"], "sans", 22)
            if lado == "derecha":
                x0, ancla = p[0][0] + 14, "start"
            elif lado == "izquierda":
                x0, ancla = p[0][0] - 14, "end"
            else:
                x0, ancla = min(max(lx, 24 + t / 2), ANCHO - 24 - t / 2), "middle"
                self.medio.append(f'<rect x="{x0 - t / 2 - 7:g}" y="{ly - 16:g}" width="{t + 14:g}" height="31" fill="{PAPEL}"/>')
            self.texto(x0, ly + 8, a["etiqueta"], "sans", 22, TINTA if tipo == "principal" else color, ancla)
            izq = x0 - {"start": 0, "middle": t / 2, "end": t}[ancla]
            if izq < 4 or izq + t > ANCHO - 4:
                sys.exit(f"etiqueta fuera del lienzo: {a['etiqueta']}")
            for n, (cx, cy, cw, ch) in self.caja.items():
                if n in self.nodos and izq < cx + cw and izq + t > cx and ly - 14 < cy + ch and ly + 14 > cy:
                    sys.exit(f"{self.id}: la etiqueta «{a['etiqueta']}» pisa {n}")
            s += "".join(self.medio)
        self.medio = previo
        ident = a.get("id") or f'arista-{a["de"].removeprefix("nodo-")}-{a["a"].removeprefix("nodo-")}'
        self.frente.append(f'<g id="{ident}">{s}</g>')

    def cruces(self, a, p):
        for (x1, y1), (x2, y2) in zip(p, p[1:]):
            for n, (x, y, w, h) in self.caja.items():
                if n in (a["de"], a["a"]) or n in self.capas:
                    continue
                if min(x1, x2) < x + w - 1 and max(x1, x2) > x + 1 and min(y1, y2) < y + h - 1 and max(y1, y2) > y + 1:
                    sys.exit(f"{self.id}: la flecha {a['de']} -> {a['a']} cruza {n}")

            for n, x, y, w, h in self.rotulos:
                if min(x1, x2) < x + w and max(x1, x2) > x and min(y1, y2) < y + h and max(y1, y2) > y:
                    sys.exit(f"{self.id}: la flecha {a['de']} -> {a['a']} pisa el título «{n}»")

    @staticmethod
    def patas(fin, antes, clase, color):
        dx, dy = antes[0] - fin[0], antes[1] - fin[1]
        largo = max(abs(dx), abs(dy))
        ux, uy = dx / largo, dy / largo
        px, py = -uy, ux
        pt = lambda l, s: f"{fin[0] + ux * l + px * s:g} {fin[1] + uy * l + py * s:g}"
        if clase == "uno":
            d = f"M{pt(9, -8)}L{pt(9, 8)}M{pt(15, -8)}L{pt(15, 8)}"
            return f'<path d="{d}" fill="none" stroke="{color}" stroke-width="2"/>'
        d = f"M{pt(0, -9)}L{pt(14, 0)}L{pt(0, 9)}" if clase == "muchos" else f"M{pt(7, -8)}L{pt(7, 8)}"
        c = pt(19, 0).split(" ")
        return (f'<path d="{d}" fill="none" stroke="{color}" stroke-width="2"/>'
                f'<circle cx="{c[0]}" cy="{c[1]}" r="5" fill="{PAPEL}" stroke="{color}" stroke-width="2"/>')

    def leyenda(self, y):
        for tipo, t in self.d.get("leyenda", []):
            m = y + 16
            if tipo in ("principal", "apoyo"):
                c = TINTA if tipo == "principal" else GRIS
                self.medio.append(f'<path d="M24 {m}H62" stroke="{c}" stroke-width="2.2" stroke-dasharray="9 7"/><path d="M76 {m}l-15 -7v14z" fill="{c}"/>')
            elif tipo == "condicional":
                self.medio.append(f'<rect x="28" y="{m - 13}" width="44" height="26" rx="5" fill="{BLANCO}" stroke="#8b9299" stroke-width="2" stroke-dasharray="3 5"/>')
            elif tipo == "fk":
                self.medio.append(f'<path d="M24 {m}H76" stroke="{TINTA}" stroke-width="2.2"/>' + self.patas((24, m), (76, m), "uno", TINTA) + self.patas((76, m), (24, m), "muchos", TINTA))
            else:
                self.texto(24, m + 8, {"PK": "PK", "FK": "FK"}.get(tipo, "Aa"), "mono", 22, {"PK": OCRE, "FK": VERDE}.get(tipo) or COLOR[tipo])
            for l in partir(t, "sans", 23, ANCHO - 24 - 92):
                self.texto(92, y + 24, l, "sans", 23, GRIS)
                y += 31
            y += 6
        return y

    def svg(self):
        d = self.d
        y = 40
        for l in partir("KUPO / " + d["antetitulo"].upper(), "mono", 22, ANCHO - 48):
            self.texto(24, y + 16, l, "mono", 22, GRIS)
            y += 30
        y += 8
        for l in partir(d["titulo"], "fuerte", 42, ANCHO - 48):
            self.texto(24, y + 38, l, "fuerte", 42)
            y += 50
        y += 6
        for l in partir(d["subtitulo"], "sans", 25, ANCHO - 48):
            self.texto(24, y + 24, l, "sans", 25, GRIS)
            y += 34
        izq, der = d.get("margenes", [16, 16])
        y = self.bloques(d["cuerpo"], izq, y + 28, ANCHO - izq - der)
        for a in d.get("aristas", []):
            if a.get("dibujada", True):
                self.arista(a)
        y = self.leyenda(y + 36) if d.get("leyenda") else y
        y = round(y + 28)

        i = self.id
        fuentes = "".join(
            f"@font-face{{font-family:'{familia}';font-weight:{peso};src:url(data:font/woff2;base64,{self.recortar(c)}) format('woff2')}}"
            for c, familia, peso in (("sans", "KUPO Sans", 400), ("fuerte", "KUPO Sans", 600), ("mono", "KUPO Mono", 500)))
        estilo = (f"{fuentes}#{i} .sans,#{i} .fuerte{{font-family:'KUPO Sans','IBM Plex Sans',system-ui,sans-serif}}"
                  f"#{i} .fuerte{{font-weight:600}}#{i} .mono{{font-family:'KUPO Mono','JetBrains Mono',ui-monospace,monospace;font-weight:500}}")
        simbolos = "".join(f'<symbol id="{i}-i-{n}" viewBox="0 0 100 100"><image width="100" height="100" href="{u}"/></symbol>'
                           for n, u in sorted(self.iconos.items()))
        return (f'<svg xmlns="http://www.w3.org/2000/svg" id="{i}" width="{ANCHO}" height="{y}" viewBox="0 0 {ANCHO} {y}" '
                f'role="img" aria-labelledby="{i}-titulo {i}-desc">\n'
                f'<title id="{i}-titulo">{escape(d["titulo"])}</title>\n<desc id="{i}-desc">{escape(d["alternativo"])}</desc>\n'
                f"<defs><style>{estilo}</style>{simbolos}</defs>\n"
                f'<rect width="{ANCHO}" height="{y}" fill="{PAPEL}"/>\n' + "\n".join(self.fondo + self.frente + self.medio) + "\n</svg>\n")

    def recortar(self, clase):
        o = subset.Options(flavor="woff2", layout_features=["kern"], hinting=False, notdef_outline=True)
        f = subset.load_font(str(FUENTES / ARCHIVOS[clase]), o)
        s = subset.Subsetter(o)
        s.populate(text="".join(sorted(self.letras[clase])))
        s.subset(f)
        b = io.BytesIO()
        subset.save_font(f, b, o)
        return base64.b64encode(b.getvalue()).decode()


def cargar(nombre):
    """Lee la fuente. `"estado": "previsto"` basta para dibujar el nodo punteado, rotularlo y decirlo en el texto alternativo."""
    d = json.loads((AQUI / f"{nombre}.json").read_text())
    previstos = [n for n in d["nodos"] if n.get("estado") == "previsto"]
    for n in previstos:
        n.update(tipo="condicional", rotulo="Previsto")
    if previstos:
        d["alternativo"] += " Previsto, sin comprobar en producción: " + ", ".join(n["nombre"].lower() for n in previstos) + "."
        for l in d["leyenda"]:
            if l[0] == "condicional":
                l[1] = "Previsto, o " + l[1].lower()
    return d


def leame():
    partes = ["""# Diagramas

Salen del código, de `despliegue/compose.yml`, del `Caddyfile` y de los flujos de GitHub Actions, no de memoria. Este archivo lo escribe `generar.py`: se edita el `.json` y se vuelve a generar.

| Diagrama | Final | Fuente editable |
|---|---|---|
"""]
    detalle = []
    for n in ORDEN:
        d = cargar(n)
        partes.append(f"| [{d['antetitulo']}](#{n}) | [`{n}.svg`]({n}.svg) | [`{n}.json`]({n}.json) |\n")
        detalle.append(f"\n<a id=\"{n}\"></a>\n\n## {d['antetitulo']}\n\n![{d['titulo']}]({n}.svg)\n\n"
                       f"**Texto alternativo.** {d['alternativo']}\n\n**Sale de:** " + ", ".join(f"`{f}`" for f in d["fuentes"]) + ".\n")
    partes.append("""
## Cómo se editan

1. Cambiar el texto, los nodos o las flechas en el `.json`. No hay que mover coordenadas: las cajas crecen con el texto.
2. Generar, desde la raíz del repo:

```bash
npm ci --prefix apps/web                 # una vez: de ahí salen las fuentes
uv run docs/diagramas/generar.py         # todos, y este README
uv run docs/diagramas/generar.py despliegue   # uno solo
```

`generar.py` se detiene si un texto no cabe, si una flecha cruza una caja ajena o pisa el título de un grupo, o si una etiqueta tapa algo. Aun así hay que mirar el resultado a 390 y a 1440 px.

## Cómo se usan

- Cada SVG es autocontenido: lleva adentro los íconos y solo las letras que usa. Sin script ni archivos remotos.
- Mide 720 px de ancho. A 360 px ningún texto baja de 11 px.
- Llevan `role="img"`, `<title>` y `<desc>`. En un `<img>` hay que poner además el `alt`: es el texto alternativo de abajo.
- El borde punteado significa «previsto» o «solo si está configurado».

**Para animar la arquitectura**, el SVG se pone dentro de la página. Cada nodo, capa y flecha es un elemento con `id` fijo (`nodo-web`, `capa-vm`, `arista-web-api-real`); dentro de cada flecha, la línea es `.linea` y la punta, `.punta`. [`arquitectura.json`](arquitectura.json) es la única fuente: nodos con su `capa`, `estado` y `descripcion`, capas y aristas. Las aristas con `"dibujada": false` son relaciones ciertas que no se dibujan para no llenar el diagrama; no tienen elemento en el SVG. Una arista sin `id` en el JSON usa `arista-<de>-<a>`, sin el prefijo `nodo-`.

**Cuando algo previsto llega a producción**, se cambia `"estado": "previsto"` por `"estado": "en producción"` en su nodo y se genera otra vez. El borde punteado, el rótulo «Previsto», la leyenda y el texto alternativo salen de ahí. Hoy solo está previsto `nodo-sello`.

## Créditos

Logos de [svgl](https://svgl.app), [devicon](https://devicon.dev) y [gilbarbara/logos](https://github.com/gilbarbara/logos), y el de Caddy, de su sitio; son marcas de sus dueños. Los demás íconos son de [Lucide](https://lucide.dev) (ISC). Letras: IBM Plex Sans y JetBrains Mono (SIL OFL 1.1).
""")
    return "".join(partes + detalle)


def main():
    for n in sys.argv[1:] or ORDEN:
        salida = Diagrama(cargar(n)).svg()
        (AQUI / f"{n}.svg").write_text(salida)
        print(f"{n}.svg  {len(salida) // 1024} KB")
    (AQUI / "README.md").write_text(leame())


if __name__ == "__main__":
    main()
