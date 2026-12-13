"""Video de 89 s: la aplicación real, presentada por una Gioconda en pixel art. Las voces van como subtítulos.

Las pantallas (../pantallas) son capturas de la aplicación con los datos ficticios de scripts/demo.sh.
Los personajes siguen el estilo de lumak-manicita: lienzo pequeño (320x180) ampliado x6 y 10 dibujos por segundo.
  python3 animar.py                    -> referencia.mp4 y referencia.srt
  python3 animar.py CARPETA 4.5 12 ... -> un PNG por segundo pedido, en CARPETA (para revisar)
El sonido usa chip.py de lumak-manicita-social (ruta en CHIP); si no está, el video sale mudo.
"""
import math, random, subprocess, sys
from functools import lru_cache
from multiprocessing import Pool
from pathlib import Path
from PIL import Image, ImageDraw, ImageEnhance, ImageFont

AQUI = Path(__file__).resolve().parent
RAIZ = AQUI.parents[2]
CHIP = Path.home() / 'Documents/repos/lumak-manicita-social/herramientas'
OBRAS, FOTOS, PANTALLAS = RAIZ / 'apps/design-system/public/obras', AQUI.parent / 'fotos', AQUI.parent / 'pantallas'
LETRA = RAIZ / 'apps/design-system/node_modules/@fontsource/ibm-plex-sans/files/ibm-plex-sans-latin-{}-normal.woff2'
W, H, X, FPS, FIN = 320, 180, 6, 30, 89
PISO = 146
TINTA, PAPEL, CINABRO, ULTRAMAR, LAPIS, OCRE, ORO = '#0e0e0e', '#f5f5f2', '#b3321f', '#1f3a6b', '#8db4d9', '#c8912f', '#e0b35a'
PIEL, GRIS, VERDE = '#d9a07a', '#8a9198', '#4f8a5b'

# desde, hasta, quién, texto
DICEN = [
    (0.5, 3.2, 'Funcionario', 'Ochenta tanques de agua. Listo, pago.'),
    (4.3, 6.8, 'Croma', 'Quieto ahí. ¿Y sí llegaron?'),
    (7.3, 10.2, 'Croma', 'Después del sismo se firmaron 1.215 contratos.'),
    (10.4, 13.0, 'Croma', 'El 89 % de la plata, sin concurso.'),
    (13.4, 16.0, 'Croma', 'Esto es hack-croma: revisa antes de pagar.'),
    (16.3, 18.6, 'Croma', 'Cada rubro tiene un tope.'),
    (19.0, 21.2, 'Funcionario', '¿Cincuenta tanques más?'),
    (21.9, 24.6, 'Croma', 'No caben. Contrato bloqueado.'),
    (25.0, 28.0, 'Croma', 'Llega una donación, alguien la verifica'),
    (28.1, 30.8, 'Croma', 'y el tope sube.'),
    (31.2, 34.0, 'Croma', 'Esta empresa dice que tuvo diez contratos.'),
    (34.1, 36.6, 'Croma', 'Aparecen cero. A revisión.'),
    (37.0, 39.4, 'Funcionario', 'Esta factura. Y esta otra.'),
    (39.8, 42.2, 'Croma', 'Es la misma. Bloqueada.'),
    (42.6, 45.6, 'Croma', 'Y esta ya se cobró en otro contrato.'),
    (46.0, 48.2, 'Funcionario', 'Papeles en regla. ¿Ahora sí?'),
    (48.5, 50.6, 'Croma', 'Falta preguntarle a alguien.'),
    (53.6, 57.0, 'Lucía', 'Nos informan que ya entregaron los tanques de agua en Pereira.'),
    (57.1, 59.2, 'Lucía', '¿Usted recibió lo suyo?'),
    (60.0, 62.2, 'Marta', 'No. No me ha llegado nada.'),
    (65.0, 67.4, 'Croma', 'El pago se frena.'),
    (67.8, 70.4, 'Croma', 'Y decide una persona.'),
    (70.8, 73.2, 'Croma', 'Todo queda encadenado:'),
    (73.4, 76.6, 'Croma', 'si alguien cambia algo, se nota.'),
    (77.0, 79.4, 'Funcionario', '¿Qué pagos están frenados y por qué?'),
    (79.8, 82.8, 'Croma', 'Pregúntele al asistente. Le responde con los datos.'),
    (84.2, 85.8, 'Croma', 'hack-croma.'),
    (85.9, 88.6, 'Croma', 'Valida antes, no después.'),
]
FICTICIO = 'Pantallas reales de la aplicación · empresas y datos ficticios'
AVISOS = [(7, 13.2, 'Cifras: SECOP II, consulta del 12 de diciembre de 2026 · mapa: contratos reales del sismo'),
          (13.2, 31, FICTICIO), (31, 36.8, 'Empresas ficticias · registro de SECOP y RUES simulado'),
          (36.8, 45.8, 'Empresas ficticias · verificación DIAN simulada'), (45.8, 50.8, FICTICIO),
          (50.8, 64.8, 'Llamada simulada · pantalla real · datos ficticios'), (64.8, 70.6, FICTICIO),
          (70.6, 76.8, 'Prueba real: cambiamos un valor en la base de datos, por fuera del sistema'),
          (76.8, 83, FICTICIO), (84, 89, 'Complementa a SECOP, no lo reemplaza')]
COLOR = {'Funcionario': LAPIS, 'Croma': ORO, 'Lucía': '#a9d6b0', 'Marta': PAPEL}

# La cámara sobre las pantallas, en píxeles de una captura de 2065 de ancho: (x, y, ancho).
TODO = (0, 0, 2065)
# desde, pantalla, cámara al entrar, cámara a donde llega, marca (x, y, ancho, alto), clic (segundo, x, y)
TOMAS = [
    (7.0, '01-geovisor', TODO, (398, 600, 1320), None, None),
    (13.2, '02-cupo', TODO, TODO, None, None),
    (16.0, '02-cupo', TODO, (367, 530, 1054), (385, 598, 1020, 118), None),
    (18.8, '03-contrato', (640, 540, 1400), (640, 540, 1400), None, (21.3, 1731, 1303)),
    (21.5, '04-contrato-bloqueado', (640, 640, 1400), (1000, 900, 1040), (1470, 1166, 523, 248), None),
    (24.8, '05-donacion', (540, 610, 990), (540, 610, 990), None, (26.3, 1306, 1105)),
    (26.5, '05b-verificar', (1100, 1060, 960), (1200, 1080, 860), None, (27.95, 1520, 1390)),
    (28.1, '06-tope-sube', (367, 340, 1660), (367, 530, 1054), (385, 598, 1020, 118), None),
    (31.0, '07-proveedores', TODO, (367, 440, 1060), (385, 500, 1030, 255), None),
    (36.8, '08-factura-repetida', TODO, (640, 640, 1400), None, (39.5, 1731, 1354)),
    (39.7, '08-factura-repetida', (640, 640, 1400), (367, 350, 1080), (385, 440, 1020, 160), None),
    (42.4, '09-cobrada-en-secop', (367, 350, 1200), (367, 380, 1060), (385, 550, 770, 148), None),
    (45.8, '10-falta-llamar', TODO, (367, 1100, 1060), None, (50.5, 1260, 1463)),
    (64.8, '16-pago-frenado', (367, 1080, 1060), (367, 1080, 1060), (385, 1530, 770, 115), None),
    (67.6, '17-decide-una-persona', TODO, (600, 660, 870), None, None),
    (70.6, '18-auditoria', TODO, (367, 300, 1060), (390, 378, 390, 70), None),
    (73.3, '19-auditoria-alterada', (367, 300, 1060), (367, 340, 1240), (390, 378, 420, 70), None),
    (76.8, '20-pregunta', TODO, (1090, 1235, 975), None, (79.3, 1980, 1733)),
    (79.6, '21-asistente', TODO, (1060, 110, 1005), None, None),
]
TELEFONO = [(50.8, '11-suena'), (52.8, '12-conecta'), (53.5, '13-lucia-habla'), (59.3, '14-te-escucha'), (62.4, '15-respuesta')]


# ─── piezas ────────────────────────────────────────────
def pixelar(ruta, w, h, colores=24, brillo=1.0, caja=None):
    im = Image.open(ruta).convert('RGB')
    if caja:
        im = im.crop(caja)
    r = max(w / im.width, h / im.height)
    im = im.resize((math.ceil(im.width * r), math.ceil(im.height * r)), Image.BOX)
    x, y = (im.width - w) // 2, (im.height - h) // 2
    im = ImageEnhance.Brightness(im.crop((x, y, x + w, y + h))).enhance(brillo)
    return im.quantize(colores, dither=Image.Dither.NONE).convert('RGB')


def caja(d, x, y, w, h, c):
    if round(x + w) > round(x) and round(y + h) > round(y):
        d.rectangle((round(x), round(y), round(x + w) - 1, round(y + h) - 1), fill=c)


def entre(t, a, b):
    """0 antes de a, 1 después de b, y suave en el medio."""
    p = min(1, max(0, (t - a) / (b - a)))
    return p * p * (3 - 2 * p)


def mezcla(a, b, p):
    return a + (b - a) * p


def habla(quien, t):
    return any(a <= t < b and q == quien for a, b, q, _ in DICEN) and int(t * FPS) % 4 < 2


def foto(n, brillo=.62):
    an, al = Image.open(FOTOS / f'{n}.jpg').size
    return pixelar(FOTOS / f'{n}.jpg', W, H, 20, brillo, (an * .06, 0, an * .94, al * .88))   # sin la fecha de la esquina


CORREDOR = foto('corredor')
COLUMNA = foto('corredor', .4).crop((0, 0, 62, H))
_a = Image.open(OBRAS / 'sistina-dettaglio.jpg')
ADAN = pixelar(OBRAS / 'sistina-dettaglio.jpg', W, H, 20, .8, (_a.width * .27, _a.height * .32, _a.width * .69, _a.height * .74))
_g = Image.open(OBRAS / 'gioconda.jpg')
CARA = pixelar(OBRAS / 'gioconda.jpg', 38, 48, 18, 1.15, (_g.width * .17, _g.height * .07, _g.width * .85, _g.height * .64))


def croma(im, x, y, t, vivo=True):
    """El retrato. (x, y) es la base del marco."""
    m = Image.new('RGBA', (50, 60))
    d = ImageDraw.Draw(m)
    caja(d, 0, 0, 50, 60, '#7d5517'); caja(d, 1, 1, 48, 58, ORO); caja(d, 3, 3, 44, 54, OCRE); caja(d, 5, 5, 40, 50, '#5c3d10')
    m.paste(CARA, (6, 6))
    if vivo and t % 3.1 < .15:                          # parpadeo
        caja(d, 20, 18, 4, 2, '#b98a4e'); caja(d, 27, 18, 4, 2, '#b98a4e')
    if vivo and habla('Croma', t):
        caja(d, 22, 26, 6, 3, '#4a1d14')
    im.paste(m, (round(x), round(y - 60)), m)


def persona(d, x, y, t, quien, brazo=None, mira=1, u=2):
    """Muñeco de bloques; (x, y) es el centro de los pies. `brazo`: punto de la mano."""
    saco, pelo = {'Funcionario': (ULTRAMAR, '#2a1b12'), 'Marta': ('#7a5a86', '#3b2417')}[quien]
    b = lambda cx, cy, w, h, c: caja(d, x + cx * u, y + cy * u, w * u, h * u, c)
    b(-5, -12, 4, 12, '#22262b'); b(1, -12, 4, 12, '#22262b')
    b(-7, -27, 14, 16, saco)
    b(-2, -27, 4, 9, PAPEL)
    if quien == 'Funcionario':
        b(-1, -26, 2, 7, CINABRO)
    b(-5, -38, 10, 11, PIEL); b(-6, -41, 12, 5, pelo)
    if quien == 'Marta':
        b(-7, -39, 2, 11, pelo); b(5, -39, 2, 11, pelo)
    o = 1 if mira > 0 else -1
    if t % 2.7 > .15:
        b(-3 + o, -34, 1, 2, TINTA); b(2 + o, -34, 1, 2, TINTA)
    if habla(quien, t):
        b(-1 + o, -30, 3, 2, '#5a1d16')
    else:
        b(-1 + o, -30, 3, 1, '#8c4a38')
    b(-8 if mira > 0 else 6, -26, 2, 12, saco)
    hx, hy = x + (6 if mira > 0 else -7) * u, y - 25 * u
    mx, my = brazo or (hx, y - 14 * u)
    d.line((hx, hy, mx, my), fill=saco, width=2 * u)
    caja(d, mx - u, my - u, 3 * u, 3 * u, PIEL)


def mano(d, x0, y0, x1, y1):
    """Brazo que sale del marco."""
    d.line((x0, y0, x1, y1), fill='#3a2c1c', width=8)
    s = 1 if x1 > x0 else -1
    caja(d, min(x1, x1 + 8 * s), y1 - 5, 9, 10, PIEL)
    for k in range(3):
        caja(d, min(x1 + 8 * s, x1 + 13 * s), y1 - 5 + k * 4, 6, 2, PIEL)


def sello(d, x, y):
    caja(d, x - 2, y - 10, 5, 7, '#6b3d1e'); caja(d, x - 6, y - 3, 13, 5, CINABRO)


def mesa(d, x, y, w):
    caja(d, x, y, w, 5, '#7a4a26'); caja(d, x, y + 5, w, 2, '#4a2b14')
    caja(d, x + 4, y + 7, 4, PISO - y, '#4a2b14'); caja(d, x + w - 8, y + 7, 4, PISO - y, '#4a2b14')


def flash(im, t, m):
    if 0 <= t - m < .1:
        im.paste(PAPEL, (0, 0, W, H))


# ─── escenas: im, t = segundo del video ────────────────
def freno(im, t):
    im.paste(CORREDOR)
    d = ImageDraw.Draw(im)
    mesa(d, 118, 112, 96); caja(d, 152, 108, 22, 5, PAPEL)
    croma(im, 206, 113, t, vivo=t > 3.7)
    alto = mezcla(96, 66, entre(t, .4, 1.4)) if t < 3.3 else mezcla(66, 88, min(1, (t - 3.3) / .4))
    persona(d, 112, PISO, t, 'Funcionario', (156, alto))
    sello(d, 158, alto + 12)
    if t > 3.5:
        mano(d, 211, 92, mezcla(208, 170, min(1, (t - 3.5) / .2)), 90)
    flash(im, t, 3.8)
    if 3.8 < t < 4.3:                                   # congelado con borde
        d.rectangle((2, 2, W - 3, H - 3), outline=PAPEL, width=4)


@lru_cache(None)
def pantalla(n):
    return Image.open(PANTALLAS / f'{n}.webp').convert('RGB')


def aplicacion(lienzo, t):
    """La aplicación en grande; al lado, quien habla."""
    k = [k for k in TOMAS if t >= k[0]][-1]
    desde, nombre, a, b, marca, clic = k
    p = entre(t, desde + .3, desde + 1.3)
    x, y, w = (mezcla(m, n, p) for m, n in zip(a, b))
    im = pantalla(nombre); e = im.width / 2065; z = 1536 / w
    vista = im.resize((1536, 864), Image.LANCZOS, (x * e, y * e, (x + w) * e, (y + w * 9 / 16) * e))
    d = ImageDraw.Draw(vista); q = lambda px, py: ((px - x) * z, (py - y) * z)
    if marca and t > desde + 1.2:
        mx, my, mw, mh = marca
        d.rectangle((*q(mx, my), *q(mx + mw, my + mh)), outline=ORO, width=7)
    if clic:
        s, cx, cy = clic; v = entre(t, s - 1.1, s - .1); cx, cy = q(cx, cy); cx, cy = mezcla(768, cx, v), mezcla(432, cy, v)
        if t > s - .05:
            r = 14 + (t - s) * 240; d.ellipse((cx - r, cy - r, cx + r, cy + r), outline=ORO, width=7)
        for n, fila in enumerate(CURSOR):
            for m, c in enumerate(fila):
                if c != ' ': d.rectangle((cx + m * 5, cy + n * 5, cx + m * 5 + 4, cy + n * 5 + 4), fill=TINTA if c == '#' else PAPEL)
    tp = int(t * 10) / 10
    col = COLUMNA.copy(); cd = ImageDraw.Draw(col)
    croma(col, 6, 70, tp)
    persona(cd, 31, 160, tp, 'Funcionario')
    lienzo.paste(TINTA, (0, 0, 1920, 1080)); lienzo.paste(col.resize((62 * X, H * X), Image.NEAREST), (0, 0))
    lienzo.paste(vista, (378, 18)); ImageDraw.Draw(lienzo).rectangle((374, 14, 1917, 885), outline=ORO, width=4)


CURSOR = ['#', '##', '#.#', '#..#', '#...#', '#....#', '#.....#', '#......#', '#...####', '#.##.#', '## #..#', '   #..#', '    ##']


def llamada(lienzo, t):
    """Marta: sin marco y sin chistes. La pantalla de su teléfono es la de la aplicación."""
    tp = int(t * 10) / 10
    im = Image.new('RGB', (W, H), '#d8d3c8'); d = ImageDraw.Draw(im)
    caja(d, 0, PISO, W, 40, '#b9b1a2'); caja(d, 20, 24, 38, 46, '#f2efe6'); caja(d, 38, 24, 2, 46, '#b9b1a2')
    oreja = tp > 53.4; cerca = tp > 59.6; u = 4 if cerca else 3; px, py = 92, 252 if cerca else 178
    m = (px + 8 * u, py - 33 * u) if oreja else (px + 13 * u, py - 18 * u)
    persona(d, px, py, tp, 'Marta', m, u=u)
    tiembla = int(tp * 10) % 2 * 2 if tp < 52.7 else 0
    caja(d, m[0] - u + tiembla, m[1] - 4 * u, 3 * u, 6 * u, TINTA); caja(d, m[0] - u + tiembla + 1, m[1] - 4 * u + 1, 3 * u - 2, 4 * u, LAPIS)
    if tp < 52.7 and int(tp * 5) % 2: [d.arc((m[0] - r, m[1] - 12 - r, m[0] + r, m[1] - 12 + r), 200, 340, fill=CINABRO, width=2) for r in (14, 21)]
    lienzo.paste(im.resize((W * X, H * X), Image.NEAREST), (0, 0))
    tel = pantalla([n for s, n in TELEFONO if t >= s][-1]); e = tel.width / 420
    tel = tel.crop((0, round(125 * e), tel.width, round(605 * e))).resize((734, 839), Image.LANCZOS)
    x = round(mezcla(1920, 1120, entre(t, 50.8, 51.2))); d = ImageDraw.Draw(lienzo)
    d.rectangle((x - 18, 14, x + 752, 889), fill=TINTA); lienzo.paste(tel, (x, 32))
    if any(a <= t < b and q == 'Lucía' for a, b, q, _ in DICEN):
        for k in range(9): h = 12 + abs(math.sin(tp * 9 + k * 1.3)) * 70; d.rectangle((x + 260 + k * 24, 800 - h / 2, x + 275 + k * 24, 800 + h / 2), fill=VERDE)


def cierre(lienzo, t):
    """La creación de Adán."""
    p = entre(t, 83, 83.8); im = Image.new('RGB', (W, H), TINTA); a, b = ADAN.load(), im.load()
    for y in range(H):
        for x in range(W):
            if (x * 7 + y * 13) % 16 < p * 16: b[x, y] = a[x, y]
    lienzo.paste(im.resize((W * X, H * X), Image.NEAREST), (0, 0))


def apertura(lienzo, t):
    im = Image.new('RGB', (W, H)); freno(im, int(t * 10) / 10)
    lienzo.paste(im.resize((W * X, H * X), Image.NEAREST), (0, 0))


ESCENAS = [(0, apertura), (7, aplicacion), (50.8, llamada), (64.8, aplicacion), (83, cierre)]
NEGRA, FINA = ImageFont.truetype(str(LETRA).format(600), 58), ImageFont.truetype(str(LETRA).format(400), 30)


def cuadro(t):
    im = Image.new('RGB', (W * X, H * X))
    [e for desde, e in ESCENAS if t >= desde][-1](im, t)
    d = ImageDraw.Draw(im)
    for a, b, quien, texto in DICEN:
        if a <= t < b:
            q = quien + ': '; w0, w = d.textlength(q, NEGRA), d.textlength(q + texto, NEGRA)
            f = NEGRA
            if w > 1780:
                f = ImageFont.truetype(str(LETRA).format(600), int(58 * 1780 / w)); w0, w = d.textlength(q, f), d.textlength(q + texto, f)
            x = (1920 - w) / 2
            d.rectangle((x - 28, 902, x + w + 28, 994), fill=TINTA)
            d.text((x, 946), q, COLOR[quien], f, anchor='lm'); d.text((x + w0, 946), texto, PAPEL, f, anchor='lm')
    for a, b, texto in AVISOS:
        if a <= t < b:
            w = d.textlength(texto, FINA); d.rectangle((960 - w / 2 - 16, 1008, 960 + w / 2 + 16, 1054), fill=TINTA); d.text((960, 1030), texto, '#c9ced2', FINA, anchor='mm')
    return im


def sonido(wav):
    """Clavecín de videojuego; se corta cuando timbra el celular y vuelve al cierre. Las voces son pitidos."""
    sys.path.insert(0, str(CHIP))
    from chip import Pista
    p = Pista(bpm=120, compases=45)
    acordes = [('A2', 'A4', 'C5', 'E5'), ('E2', 'G#4', 'B4', 'E5'), ('A2', 'A4', 'C5', 'E5'), ('G2', 'G4', 'B4', 'D5'),
               ('C3', 'G4', 'C5', 'E5'), ('D3', 'A4', 'D5', 'F5'), ('E2', 'G#4', 'B4', 'E5'), ('A2', 'A4', 'C5', 'E5')]
    for c in range(45):
        seg = c * 2
        if not (4 <= seg < 50 or seg >= 66): continue
        bajo, *n = acordes[c % 8]
        for k in range(16 if seg < 84 else 8):
            paso = 2 / (16 if seg < 84 else 8)
            p.pulso(seg + k * paso, n[(0, 1, 2, 1)[k % 4]], .16, vol=.05, duty=.125, caida=.07, pan=-.3)
        for k in (0, 1): p.triangulo(seg + k, bajo, .4, vol=.2, caida=.3, sostiene=.2)
        if 8 <= seg < 50 or 70 <= seg < 84: [p.bombo(seg + k, .3) for k in (0, 1)]; [p.charles(seg + .5 + k, .05) for k in (0, 1)]
    tono = {'Funcionario': 'A3', 'Croma': 'E4', 'Lucía': 'B4', 'Marta': 'G4'}
    from chip import hz
    for a, b, quien, texto in DICEN:
        silabas = max(2, round(len(texto) / 2.6)); paso = min(.15, (b - a - .2) / silabas); r = random.Random(texto)
        for k in range(silabas):
            m = {'A3': 57, 'E4': 64, 'B4': 71, 'G4': 67}[tono[quien]] + r.choice((-2, 0, 0, 2, 3))
            p.pulso(a + k * paso, m, .07, vol=.1, duty=.5, caida=.04)
    golpe = lambda s: (p.ruido(s, .2, vol=.3, tasa=5000, caida=.06), p.tom(s, 'E2', .5))
    golpe(3.7)
    for *_, clic in TOMAS:
        if clic: p.ruido(clic[0], .04, vol=.25, tasa=9000, caida=.02)
    for s in (21.6, 34.1, 39.8, 42.6, 73.4): p.pulso(s, 'C3', .25, vol=.15, duty=.5)            # bloqueos y avisos
    for k, n in enumerate(('C5', 'E5', 'G5', 'C6')): p.pulso(28.6 + k * .12, n, .2, vol=.12)     # el tope sube
    for s in (51.0, 52.0): [p.arpegio(s + k * .25, ('E6', 'G6'), .2, vol=.12) for k in (0, 1)]   # timbra
    p.triangulo(64.8, 'E3', 1, vol=.4, slide=-14, caida=.6, sostiene=.1)
    p.escribir(str(wav), dur=FIN)


def crudo(f):
    return cuadro(f / FPS).tobytes()


def reloj(s):
    return f'{int(s) // 3600:02}:{int(s) // 60 % 60:02}:{int(s) % 60:02},{round(s % 1 * 1000):03}'


if __name__ == '__main__':
    for (a, b, *_), (c, *_) in zip(DICEN, DICEN[1:]):
        assert a < b <= c, f'subtítulos encimados en {a}'
    if sys.argv[1:]:
        (sal := Path(sys.argv[1])).mkdir(exist_ok=True)
        for s in sys.argv[2:]: cuadro(float(s)).save(sal / f'{float(s):05.1f}.png')
        sys.exit()
    (AQUI / 'referencia.srt').write_text('\n'.join(f'{i}\n{reloj(a)} --> {reloj(b)}\n{q}: {x}\n' for i, (a, b, q, x) in enumerate(DICEN, 1)))
    wav = AQUI / 'sonido.wav'
    con = CHIP.exists()
    if con: sonido(wav)
    ff = subprocess.Popen(['ffmpeg', '-v', 'error', '-y', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', '1920x1080', '-r', str(FPS), '-i', '-',
                           *(['-i', str(wav), '-c:a', 'aac', '-b:a', '160k'] if con else []), '-r', '30', '-c:v', 'libx264', '-preset', 'medium',
                           '-crf', '22', '-pix_fmt', 'yuv420p', '-movflags', '+faststart', str(AQUI / 'referencia.mp4')], stdin=subprocess.PIPE)
    with Pool() as obreros:
        for im in obreros.imap(crudo, range(FIN * FPS), 8): ff.stdin.write(im)
    ff.stdin.close()
    codigo = ff.wait()
    wav.unlink(missing_ok=True)
    sys.exit(codigo)
