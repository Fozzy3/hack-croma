"""Video de 2 min: sátira en el Claustro. La Gioconda, una estatua, Pacioli y el Hombre de Vitruvio explican
hack-croma, y cada chiste corta a la aplicación real. Las voces van como subtítulos.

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
W, H, X, FPS, FIN = 320, 180, 6, 30, 120          # FIN: duración máxima; el montaje no la puede pasar
TRAMO = 120
PISO = 146
TINTA, PAPEL, CINABRO, ULTRAMAR, LAPIS, OCRE, ORO = '#0e0e0e', '#f5f5f2', '#b3321f', '#1f3a6b', '#8db4d9', '#c8912f', '#e0b35a'
PIEL, GRIS, VERDE = '#d9a07a', '#8a9198', '#4f8a5b'

# Todas las escenas usan su propio reloj. El montaje dice en qué orden salen y a qué velocidad: (desde, hasta, velocidad).
MONTAJE = [(0, 17.4, 1.15), (17.4, 39.6, 1.15), (39.6, 56.5, 1.15), (56.5, 65, 1.15), (65, 73.6, 1.15), (200, 207.2, 1), (210, 217.4, 1),
           (73.6, 89, 1.2), (89, 107.5, 1.1), (107.5, 120, 1.08)]


def reloj_escena(t):
    """Segundo del video -> reloj de la escena."""
    for a, b, v in MONTAJE:
        if t < (b - a) / v: return a + t * v
        t -= (b - a) / v
    return b - .001


def sale(s):
    """Reloj de la escena -> segundo del video."""
    t = 0
    for a, b, v in MONTAJE:
        if a <= s <= b: return t + (s - a) / v
        t += (b - a) / v
    raise ValueError(s)


# desde, hasta, quién, texto
DICEN = [
    (0.5, 3.2, 'Funcionario', 'Agua para ochenta familias. Listo, pago.'),
    (4.3, 6.8, 'Croma', 'Quieto ahí. ¿Y sí les llegó?'),
    (7.3, 10.0, 'Croma', 'Después del sismo se firmaron 1.215 contratos.'),
    (10.2, 12.4, 'Croma', 'El 89 % de la plata, sin concurso.'),
    (12.6, 14.2, 'Funcionario', 'Es que había afán.'),
    (14.6, 17.2, 'Croma', 'El afán no es un documento de soporte.'),
    (17.8, 21.0, 'Croma', 'Datos abiertos de SECOP, municipio por municipio.'),
    (21.8, 23.8, 'Funcionario', '¿Y si corremos el tope un poquito?'),
    (24.4, 26.0, 'Estatua', 'Yo no me muevo.'),
    (26.5, 28.1, 'Estatua', 'El tope tampoco.'),
    (29.2, 31.0, 'Funcionario', '¿Y para cincuenta familias más?'),
    (31.4, 33.7, 'Croma', 'No alcanza el cupo. Contrato bloqueado.'),
    (34.2, 36.8, 'Croma', 'Llega una donación, alguien la verifica'),
    (36.9, 39.2, 'Croma', 'y el tope sube.'),
    (40.3, 42.7, 'Estatua', 'Ah, con soporte sí me muevo.'),
    (43.4, 45.6, 'Proveedor', 'Buenas. Empresa muy seria.'),
    (45.8, 48.0, 'Proveedor', 'Diez contratos de experiencia.'),
    (48.5, 51.0, 'Croma', 'En SECOP aparecen cero. A revisión.'),
    (51.6, 53.3, 'Proveedor', 'Pero el bigote sí es mío.'),
    (54.2, 56.3, 'Croma', 'También queda en revisión.'),
    (56.9, 59.1, 'Funcionario', 'Esta factura. Y esta otra.'),
    (59.6, 61.0, 'Croma', 'Es la misma.'),
    (62.6, 64.8, 'Croma', 'Mismo CUFE. Bloqueada.'),
    (65.3, 67.2, 'Funcionario', '¿Y quién revisa todo eso?'),
    (67.6, 69.8, 'Pacioli', 'Un motor de reglas, conectado por API.'),
    (70.1, 73.2, 'Pacioli', 'Llevo quinientos años pidiendo que cuadren las cuentas.'),
    (200.2, 201.7, 'Funcionario', '¿Y con qué datos?'),
    (202.0, 204.4, 'Platón', 'SECOP, SIIF, Tienda Virtual, UNGRD…'),
    (204.6, 207.0, 'Aristóteles', 'Veinte conjuntos de datos abiertos, cruzados.'),
    (210.2, 212.0, 'Funcionario', '¿Arquitectura renacentista?'),
    (212.4, 213.5, 'Croma', 'Hexagonal.'),
    (214.0, 217.2, 'Croma', 'Spring Boot, Postgres, ClickHouse e IA, todo por API.'),
    (73.9, 75.8, 'Funcionario', '¿Y usted por qué tiene cuatro brazos?'),
    (76.2, 78.3, 'Vitruviano', 'Un motor, cuatro puertas.'),
    (78.6, 80.8, 'Vitruviano', 'La web y Telegram, hoy.'),
    (81.1, 83.6, 'Vitruviano', 'La extensión y WhatsApp, en camino.'),
    (84.0, 85.9, 'Funcionario', '¿Y si pregunto por las cuatro?'),
    (86.3, 88.6, 'Vitruviano', 'Le digo que no cuatro veces.'),
    (89.3, 92.3, 'Croma', 'La IA explica cada freno. No decide.'),
    (92.8, 94.4, 'Funcionario', 'Papeles en regla. ¿Ahora sí?'),
    (94.6, 96.2, 'Croma', 'Falta preguntarle a la gente.'),
    (99.0, 102.0, 'Lucía', 'Nos informan que ya entregaron el agua en Pereira.'),
    (102.1, 103.7, 'Lucía', '¿Usted recibió lo suyo?'),
    (104.3, 106.2, 'Marta', 'No. No me ha llegado nada.'),
    (107.8, 110.8, 'Croma', 'El pago se frena. Y decide una persona.'),
    (111.2, 112.9, 'Funcionario', '¿Y si cambio un detallito?'),
    (113.7, 116.3, 'Croma', 'Usamos blockchain: si alguien cambia algo, se nota.'),
    (117.0, 118.0, 'Croma', 'hack-croma.'),
    (118.1, 119.8, 'Croma', 'Valida antes, no después.'),
]
FICTICIO = 'Pantallas reales de la aplicación · empresas y datos ficticios'
AVISOS = [(7, 17.4, 'Cifras: SECOP II, consulta del 12 de diciembre de 2026'), (17.4, 21.4, 'Mapa: contratos reales del sismo, SECOP I y II'),
          (29, 39.6, FICTICIO), (43, 56.5, 'Empresas ficticias · registro de SECOP y RUES simulado'),
          (62.2, 65, 'Empresas ficticias · verificación DIAN simulada'),
          (200, 207.2, 'Fuente: datos.gov.co, descarga del 12 de diciembre de 2026'),
          (78.6, 89, 'Funcionan hoy: web y Telegram · en camino: extensión para SECOP y WhatsApp'),
          (89, 96.4, FICTICIO), (96.4, 107.5, 'Llamada simulada · pantalla real · datos ficticios'), (107.5, 111, FICTICIO),
          (113.6, 116.4, 'Prueba real: cambiamos un valor en la base de datos, por fuera del sistema'),
          (117, 120, 'Complementa a SECOP, no lo reemplaza')]
COLOR = {'Funcionario': LAPIS, 'Croma': ORO, 'Lucía': '#a9d6b0', 'Marta': PAPEL,
         'Estatua': '#9fb3ad', 'Proveedor': '#c9c46a', 'Pacioli': '#9db0c4', 'Vitruviano': '#e8c48a', 'Platón': '#e0a07a', 'Aristóteles': '#8fb8c9'}

# La cámara sobre las pantallas, en píxeles de una captura de 2065 de ancho: (x, y, ancho).
TODO = (0, 0, 2065)
# desde, pantalla, cámara al entrar, cámara a donde llega, marca (x, y, ancho, alto), clic (segundo, x, y)
TOMAS = [
    (17.4, '01-geovisor', TODO, (398, 600, 1320), None, None),
    (29.0, '03-contrato', (640, 540, 1400), (640, 540, 1400), None, (30.9, 1731, 1303)),
    (31.1, '04-contrato-bloqueado', (640, 640, 1400), (1000, 900, 1040), (1470, 1166, 523, 248), None),
    (34.0, '05b-verificar', (1100, 1060, 960), (1200, 1080, 860), None, (36.5, 1520, 1390)),
    (36.7, '06-tope-sube', (367, 340, 1660), (367, 530, 1054), (385, 598, 1020, 118), None),
    (48.2, '07-proveedores', TODO, (367, 440, 1060), (385, 500, 1030, 255), None),
    (62.2, '08-factura-repetida', (640, 640, 1400), (367, 350, 1080), (385, 440, 1020, 160), None),
    (89.0, '21-asistente', TODO, (1060, 110, 1005), None, None),
    (92.6, '10-falta-llamar', TODO, (367, 1100, 1060), None, (96.2, 1260, 1463)),
    (107.5, '16-pago-frenado', (367, 1080, 1060), (367, 1080, 1060), (385, 1530, 770, 115), None),
    (113.6, '19-auditoria-alterada', TODO, (367, 300, 1060), (390, 378, 420, 70), None),
]
TELEFONO = [(96.4, '11-suena'), (98.2, '12-conecta'), (98.9, '13-lucia-habla'), (103.8, '14-te-escucha'), (106.5, '15-respuesta')]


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


def bigote(d, x, y, u=1):
    for a, b, w, h in ((-5, 0, 10, 2), (-6, -1, 2, 2), (4, -1, 2, 2)):
        caja(d, x + a * u, y + b * u, w * u, h * u, TINTA)


def croma(im, x, y, t, vivo=True, pelos=False, escala=1, patas=False):
    """El retrato. (x, y) es la base del marco."""
    m = Image.new('RGBA', (50, 60))
    d = ImageDraw.Draw(m)
    caja(d, 0, 0, 50, 60, '#7d5517'); caja(d, 1, 1, 48, 58, ORO); caja(d, 3, 3, 44, 54, OCRE); caja(d, 5, 5, 40, 50, '#5c3d10')
    m.paste(CARA, (6, 6))
    if vivo and t % 3.1 < .15:                          # parpadeo
        caja(d, 20, 18, 4, 2, '#b98a4e'); caja(d, 27, 18, 4, 2, '#b98a4e')
    if vivo and habla('Croma', t):
        caja(d, 22, 26, 6, 3, '#4a1d14')
    if pelos:
        bigote(d, 25, 24)
    if patas:                                           # el marco camina
        l = ImageDraw.Draw(im); paso = int(t * 5) % 2
        for k, px in enumerate((15, 29)):
            alza = 3 * escala if k == paso else 0
            caja(l, x + px * escala, y - 2, 5 * escala, 16 * escala - alza, '#3a2c1c')
            caja(l, x + (px - 1) * escala, y + 13 * escala - alza, 8 * escala, 3 * escala, TINTA)
    m = m.resize((50 * escala, 60 * escala), Image.NEAREST)
    im.paste(m, (round(x), round(y - 60 * escala)), m)


def persona(d, x, y, t, quien, brazo=None, mira=1, u=2, pelos=False):
    """Muñeco de bloques; (x, y) es el centro de los pies. `brazo`: punto de la mano."""
    saco, pelo = {'Funcionario': (ULTRAMAR, '#2a1b12'), 'Marta': ('#7a5a86', '#3b2417'), 'Proveedor': ('#6b6a35', '#17120e')}[quien]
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
    if pelos:
        bigote(d, x + (o + .5) * u, y - 32 * u, u)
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


def papel(d, x, y, c=PAPEL):
    caja(d, x, y, 14, 18, c)
    for k in range(4): caja(d, x + 2, y + 3 + k * 3, 10 if k < 3 else 6, 1, GRIS)


def avion(d, x, y):
    d.polygon([(x - 12, y), (x + 10, y - 8), (x + 6, y + 5)], fill=PAPEL); d.line((x - 12, y, x + 8, y - 2), fill=GRIS)


@lru_cache(4)
def pasillo(k):
    """El corredor se aleja: la cámara camina hacia atrás."""
    an, al = Image.open(FOTOS / 'corredor.jpg').size; z = mezcla(.5, .84, k / 110); w = an * z; h = min(al * .88, w * 9 / 16)
    return pixelar(FOTOS / 'corredor.jpg', W, H, 20, .62, (round((an - w) / 2), round((al * .88 - h) / 2), round((an + w) / 2), round((al * .88 + h) / 2)))


def caminata(im, t):
    """Croma camina hacia la cámara; detrás, al funcionario se le caen los papeles."""
    s = t - 7; im.paste(pasillo(int(s * 10))); d = ImageDraw.Draw(im); salto = int(t * 5) % 2 * 2
    for k in range(9):                                  # papeles que caen
        v = s - .6 - k * 1.05
        if v > 0: papel(d, 66 + k * 37 % 60 + math.sin(v * 5 + k) * 8, 74 + v * 46, PAPEL if k % 2 else '#dcd8cc')
    persona(d, 78, 146 + salto, t, 'Funcionario', (100, 98 - salto), u=2)
    for k in range(max(0, 5 - int(s / 2))): papel(d, 94 + k, 92 - k * 3 - salto, PAPEL if k % 2 else '#dcd8cc')
    croma(im, 140, 120 - salto, t, escala=2, patas=True)


PATIO = pixelar(FOTOS / 'patio.jpg', W, H, 26, .85, (240, 470, 720, 740))
_s = PATIO.crop((122, 16, 184, 154))
ESTATUA = (_s, _s.convert('L').point(lambda v: 255 if v < 88 else 0))


def patio(im, t):
    """La estatua es el tope: no se mueve hasta que hay soporte."""
    im.paste(PATIO); d = ImageDraw.Draw(im)
    sube = round(12 * entre(t, 41, 41.8)) if t > 39 else 0
    if sube:
        im.paste(ESTATUA[0], (122, 16 - sube), ESTATUA[1]); caja(d, 134, 154 - sube, 48, sube + 1, '#8f8b80')
    if habla('Estatua', t): caja(d, 151, 30 - sube, 5, 3, '#e8e4da')
    for x in range(0, W, 10): caja(d, x, 14 - sube, 6, 2, CINABRO)      # la raya del tope
    empuja = 23.9 < t < 24.4
    persona(d, 78 + (int(t * 10) % 2 * 2 if empuja else 0), 196, t, 'Funcionario', (126 if t < 29 and t > 22 else 104, 112 if t < 29 else 150), u=3)


ESCALERA = foto('escalera', .8)


def escalera(im, t):
    """El proveedor y su bigote."""
    im.paste(ESCALERA); d = ImageDraw.Draw(im)
    x = mezcla(20, 128, min(1, (t - 43) / 1.6)) if t < 48.2 else 128; y = 146 - (int(t * 6) % 2 * 2 if t < 44.6 else 0)
    quitado = t >= 53.6
    persona(d, x, y, t, 'Proveedor', (x + 26, y - 34) if t < 48.2 else None, pelos=not quitado)
    if t < 48.2: caja(d, x + 18, y - 34, 20, 14, '#7a4a26'); caja(d, x + 25, y - 37, 6, 3, '#4a2b14')
    croma(im, 226, 130, t, patas=False); caja(d, 236, 130, 5, 16, '#3a2c1c'); caja(d, 260, 130, 5, 16, '#3a2c1c')
    if t > 53.3:
        a = mezcla(226, 146, min(1, (t - 53.3) / .25)) if t < 53.7 else mezcla(146, 196, min(1, (t - 53.7) / .4))
        mano(d, 230, 100, a, 84)
        if quitado: bigote(d, a - 14, 84, 2)
    flash(im, t, 53.6)


def facturas(im, t):
    """Dos facturas iguales. La segunda vuelve hecha un avión."""
    im.paste(CORREDOR); d = ImageDraw.Draw(im); mesa(d, 118, 112, 136)
    en = lambda a: 0 if t < a else min(1, (t - a) / .6)
    for a in (57.3, 58.5):
        if a - .5 < t < a + .6: papel(d, mezcla(128, 216, en(a)), 78)
    persona(d, 104 - (4 if 61.5 < t < 61.8 else 0), PISO, t, 'Funcionario', (134, 88) if t < 59.1 else None)
    croma(im, 206, 113, t)
    if t > 60.8:
        p = min(1, (t - 60.8) / .7)
        if p < 1: avion(d, mezcla(212, 118, p), 84 - math.sin(p * math.pi) * 34)
        else: avion(d, 112, 70 + min(70, (t - 61.5) * 150))


PACIOLI = pixelar(OBRAS / 'pacioli.jpg', W, H, 28, .95, (200, 60, 1400, 735))


def motor(im, t):
    """Pacioli, padre de la contabilidad, revisa las facturas que pasan por una banda."""
    im.paste(PACIOLI); d = ImageDraw.Draw(im)
    if habla('Pacioli', t): caja(d, 139, 65, 9, 4, '#4a1d14')
    caja(d, 0, 139, W, 11, '#3a2c1c')
    for x in range(-12, W, 12): caja(d, x + int(t * 40) % 12, 141, 6, 2, OCRE)
    for k in range(12):
        x = (t - 65) * 40 - k * 46 + 190
        if -20 < x < W:
            papel(d, x, 120)
            if x > 148:
                c = CINABRO if k % 3 == 1 else VERDE
                d.rectangle((x - 1, 119, x + 14, 138), outline=c, width=2)
                if k % 3 == 1: d.line((x + 3, 124, x + 10, 133), fill=c, width=2); d.line((x + 10, 124, x + 3, 133), fill=c, width=2)
                else: d.line((x + 3, 129, x + 6, 133, x + 11, 124), fill=c, width=2)
    caja(d, 146, 108, 4, 31, ORO); caja(d, 168, 108, 4, 31, ORO); caja(d, 146, 106, 26, 4, ORO)


VITRUVIO = pixelar(OBRAS / 'vitruviano.jpg', W, H, 20, .95, (100, 180, 1400, 911))


def puerta(d, cual, x, y, hoy):
    """Ícono de 28x28 de cada canal; gris y con borde partido si aún no existe."""
    caja(d, x - 2, y - 2, 32, 32, TINTA); caja(d, x, y, 28, 28, PAPEL if hoy else '#b9b1a2')
    q = lambda c: c if hoy else '#6f6a60'
    if cual == 'web':
        caja(d, x + 3, y + 5, 22, 18, q(ULTRAMAR)); caja(d, x + 5, y + 10, 18, 11, PAPEL); [caja(d, x + 5 + k * 3, y + 7, 2, 2, PAPEL) for k in range(3)]
        caja(d, x + 7, y + 12, 9, 2, q(CINABRO)); caja(d, x + 7, y + 16, 13, 2, GRIS)
    elif cual == 'telegram':
        d.ellipse((x + 2, y + 2, x + 25, y + 25), fill=q('#2a9fd8')); d.polygon([(x + 6, y + 13), (x + 21, y + 7), (x + 18, y + 20), (x + 12, y + 16)], fill=PAPEL); d.line((x + 12, y + 16, x + 20, y + 8), fill=q('#2a9fd8'))
    elif cual == 'extension':
        caja(d, x + 5, y + 9, 15, 14, q(OCRE)); caja(d, x + 10, y + 5, 5, 5, q(OCRE)); caja(d, x + 20, y + 13, 4, 5, q(OCRE)); caja(d, x + 5, y + 14, 3, 4, '#b9b1a2')
    else:
        d.ellipse((x + 3, y + 2, x + 25, y + 24), fill=q(VERDE)); d.polygon([(x + 4, y + 25), (x + 5, y + 17), (x + 11, y + 23)], fill=q(VERDE))
        d.line((x + 10, y + 9, x + 12, y + 14, x + 18, y + 17), fill=PAPEL, width=3)
    if not hoy:
        for k in range(0, 28, 8): [caja(d, *c, OCRE) for c in ((x + k, y - 2, 4, 2), (x + k, y + 28, 4, 2), (x - 2, y + k, 2, 4), (x + 28, y + k, 2, 4))]


PUERTAS = [('web', 18, 34, 78.8, True), ('telegram', 274, 34, 79.8, True), ('extension', 4, 112, 81.3, False), ('whatsapp', 288, 112, 82.3, False)]


def puertas(im, t):
    """El Hombre de Vitruvio: un motor, cuatro brazos, cuatro puertas."""
    im.paste(VITRUVIO); d = ImageDraw.Draw(im)
    if habla('Vitruviano', t): caja(d, 152, 91, 7, 4, '#4a2b14')
    for k, (cual, x, y, desde, hoy) in enumerate(PUERTAS):
        if t >= desde:
            salto = round(6 * (1 - entre(t, desde, desde + .25)))
            no = t > 87 and int((t - 87) / .35) >= k
            puerta(d, cual, x, y - salto, hoy)
            if no: d.line((x, y, x + 27, y + 27), fill=CINABRO, width=4); d.line((x + 27, y, x, y + 27), fill=CINABRO, width=4)
    persona(d, 106, 198, t, 'Funcionario', u=2)


ATENAS = pixelar(OBRAS / 'atene.jpg', W, H, 28, .8, (500, 600, 1560, 1196))
LETRERO = ImageFont.truetype(str(LETRA).format(600), 34)


def letrero(d, x, y, texto, borde):
    """Etiqueta centrada en (x, y)."""
    w = d.textlength(texto, LETRERO) / 2 + 20
    d.rectangle((x - w, y - 32, x + w, y + 32), fill=TINTA, outline=borde, width=5); d.text((x, y), texto, PAPEL, LETRERO, anchor='mm')


FUENTES = [(250, 90, 'SECOP I y II', 202.0), (610, 190, 'SIIF', 202.5), (1330, 190, 'Tienda Virtual', 203.0), (1680, 90, 'UNGRD', 203.5),
           (250, 300, 'APC Colombia', 204.6), (1660, 300, 'Fondo Adaptación', 205.0)]


def atenas(im, t):
    """La escuela de Atenas: las fuentes de datos, por fin de acuerdo."""
    im.paste(ATENAS); d = ImageDraw.Draw(im)
    for quien, x, y in (('Platón', 148, 31), ('Aristóteles', 171, 31)):
        if habla(quien, t): caja(d, x - 2, y, 5, 3, '#4a1d14')
    persona(d, 70, 196, t, 'Funcionario', u=2)


def letreros_atenas(d, t):
    for x, y, texto, desde in FUENTES:
        if t >= desde: letrero(d, x, y - 24 * (1 - entre(t, desde, desde + .2)), texto, OCRE)


def _ciudad():
    """La ciudad ideal, con más cielo y más piso para llenar el cuadro."""
    c = pixelar(OBRAS / 'citta-ideale.jpg', W, 90, 26, .8, (25, 22, 1975, 570)); im = Image.new('RGB', (W, H), c.getpixel((110, 2)))
    im.paste(c.crop((0, 89, W, 90)).resize((1, 1), Image.BOX).resize((W, 50)), (0, 130)); im.paste(c, (0, 42))
    return im


CIUDAD = _ciudad()
MOTOR = (960, 400)
PIEZAS = [(960, 400, 'Spring Boot 4 · motor de reglas', 212.4, CINABRO), (300, 90, 'Angular 22 · Telegram', 214.0, '#5b86c9'),
          (1620, 90, 'Postgres · PostGIS', 214.6, LAPIS), (1560, 250, 'ClickHouse Cloud', 215.1, OCRE),
          (360, 250, 'IA: DeepInfra · Whisper', 215.6, VERDE), (960, 720, 'Blockchain · SHA-256', 216.1, ORO)]


def arquitectura(im, t):
    im.paste(CIUDAD); d = ImageDraw.Draw(im)
    persona(d, 62, 146, t, 'Funcionario', u=2); croma(im, 226, 132, t)
    caja(d, 238, 132, 5, 14, '#3a2c1c'); caja(d, 259, 132, 5, 14, '#3a2c1c')


def letreros_arquitectura(d, t):
    """Cada pieza en su edificio, unida al motor; los puntos son los datos que viajan."""
    visibles = [p for p in PIEZAS if t >= p[3]]
    for x, y, _, _, c in visibles[1:]:
        d.line((x, y, *MOTOR), fill=c, width=8)
        for k in range(3):
            p = (t * .9 + k / 3) % 1; px, py = mezcla(x, MOTOR[0], p), mezcla(y, MOTOR[1], p); d.rectangle((px - 9, py - 9, px + 9, py + 9), fill=PAPEL)
    for x, y, texto, _, c in visibles: letrero(d, x, y, texto, c)


def detallito(im, t):
    """Le pinta bigote a la Gioconda. Se nota."""
    im.paste(CORREDOR); d = ImageDraw.Draw(im); mesa(d, 118, 112, 136)
    p = entre(t, 111.6, 112.6); puesto = t >= 112.6
    croma(im, 206, 113, t, pelos=puesto)
    x = mezcla(150, 182, p) if not puesto else mezcla(182, 120, min(1, (t - 112.6) / .4)); h = (x + 38, mezcla(96, 79, p) + 4) if not puesto else (x + 20, 100)
    persona(d, x, PISO, t, 'Funcionario', h)
    if not puesto: bigote(d, h[0] + 4, h[1] - 3)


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
    croma(col, 6, 70, tp, pelos=t > 113)
    persona(cd, 31, 160, tp, 'Funcionario')
    lienzo.paste(TINTA, (0, 0, 1920, 1080)); lienzo.paste(col.resize((62 * X, H * X), Image.NEAREST), (0, 0))
    lienzo.paste(vista, (378, 18)); ImageDraw.Draw(lienzo).rectangle((374, 14, 1917, 885), outline=ORO, width=4)


CURSOR = ['#', '##', '#.#', '#..#', '#...#', '#....#', '#.....#', '#......#', '#...####', '#.##.#', '## #..#', '   #..#', '    ##']


def llamada(lienzo, t):
    """Marta: sin marco y sin chistes. La pantalla de su teléfono es la de la aplicación."""
    tp = int(t * 10) / 10
    im = Image.new('RGB', (W, H), '#d8d3c8'); d = ImageDraw.Draw(im)
    caja(d, 0, PISO, W, 40, '#b9b1a2'); caja(d, 20, 24, 38, 46, '#f2efe6'); caja(d, 38, 24, 2, 46, '#b9b1a2')
    oreja = tp > 98.8; cerca = tp > 104; u = 4 if cerca else 3; px, py = 92, 252 if cerca else 178
    m = (px + 8 * u, py - 33 * u) if oreja else (px + 13 * u, py - 18 * u)
    persona(d, px, py, tp, 'Marta', m, u=u)
    tiembla = int(tp * 10) % 2 * 2 if tp < 98.1 else 0
    caja(d, m[0] - u + tiembla, m[1] - 4 * u, 3 * u, 6 * u, TINTA); caja(d, m[0] - u + tiembla + 1, m[1] - 4 * u + 1, 3 * u - 2, 4 * u, LAPIS)
    if tp < 98.1 and int(tp * 5) % 2: [d.arc((m[0] - r, m[1] - 12 - r, m[0] + r, m[1] - 12 + r), 200, 340, fill=CINABRO, width=2) for r in (14, 21)]
    lienzo.paste(im.resize((W * X, H * X), Image.NEAREST), (0, 0))
    tel = pantalla([n for s, n in TELEFONO if t >= s][-1]); e = tel.width / 420
    tel = tel.crop((0, round(125 * e), tel.width, round(605 * e))).resize((734, 839), Image.LANCZOS)
    x = round(mezcla(1920, 1120, entre(t, 96.4, 96.8))); d = ImageDraw.Draw(lienzo)
    d.rectangle((x - 18, 14, x + 752, 889), fill=TINTA); lienzo.paste(tel, (x, 32))
    if any(a <= t < b and q == 'Lucía' for a, b, q, _ in DICEN):
        for k in range(9): h = 12 + abs(math.sin(tp * 9 + k * 1.3)) * 70; d.rectangle((x + 260 + k * 24, 800 - h / 2, x + 275 + k * 24, 800 + h / 2), fill=VERDE)


def cierre(lienzo, t):
    """La creación de Adán."""
    p = entre(t, 116.4, 117); im = Image.new('RGB', (W, H), TINTA); a, b = ADAN.load(), im.load()
    for y in range(H):
        for x in range(W):
            if (x * 7 + y * 13) % 16 < p * 16: b[x, y] = a[x, y]
    lienzo.paste(im.resize((W * X, H * X), Image.NEAREST), (0, 0))


def pixel(escena, encima=None):
    """Escena en lienzo pequeño, a 10 dibujos por segundo; `encima` pinta letreros en grande."""
    def pinta(lienzo, t):
        im = Image.new('RGB', (W, H)); escena(im, int(t * 10 + 1e-6) / 10)
        lienzo.paste(im.resize((W * X, H * X), Image.NEAREST), (0, 0))
        if encima: encima(ImageDraw.Draw(lienzo), t)
    return pinta


ESCENAS = [(0, pixel(freno)), (7, pixel(caminata)), (17.4, aplicacion), (21.4, pixel(patio)), (29, aplicacion), (39.6, pixel(patio)),
           (43, pixel(escalera)), (48.2, aplicacion), (51.4, pixel(escalera)), (56.5, pixel(facturas)), (62.2, aplicacion), (65, pixel(motor)),
           (73.6, pixel(puertas)), (89, aplicacion), (96.4, llamada), (107.5, aplicacion), (111, pixel(detallito)), (113.6, aplicacion), (116.4, cierre), (200, pixel(atenas, letreros_atenas)), (210, pixel(arquitectura, letreros_arquitectura))]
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
    p = Pista(bpm=120, compases=60)
    acordes = [('A2', 'A4', 'C5', 'E5'), ('E2', 'G#4', 'B4', 'E5'), ('A2', 'A4', 'C5', 'E5'), ('G2', 'G4', 'B4', 'D5'),
               ('C3', 'G4', 'C5', 'E5'), ('D3', 'A4', 'D5', 'F5'), ('E2', 'G#4', 'B4', 'E5'), ('A2', 'A4', 'C5', 'E5')]
    timbre, final = sale(96.4), sale(116.4)
    for c in range(60):
        seg = c * 2
        if not (4 <= seg < timbre - .5 or seg >= sale(107.5)): continue
        bajo, *n = acordes[c % 8]
        for k in range(16 if seg < final else 8):
            paso = 2 / (16 if seg < final else 8)
            p.pulso(seg + k * paso, n[(0, 1, 2, 1)[k % 4]], .16, vol=.05, duty=.125, caida=.07, pan=-.3)
        for k in (0, 1): p.triangulo(seg + k, bajo, .4, vol=.2, caida=.3, sostiene=.2)
        if 8 <= seg < timbre - .5 or sale(110) <= seg < final: [p.bombo(seg + k, .3) for k in (0, 1)]; [p.charles(seg + .5 + k, .05) for k in (0, 1)]
    tono = {'Funcionario': 57, 'Croma': 64, 'Lucía': 71, 'Marta': 67, 'Estatua': 41, 'Proveedor': 60, 'Pacioli': 48, 'Vitruviano': 53, 'Platón': 50, 'Aristóteles': 55}
    for a, b, quien, texto in DICEN:
        a, b = sale(a), sale(b)
        silabas = max(2, round(len(texto) / 2.6)); paso = min(.15, (b - a - .2) / silabas); r = random.Random(texto)
        for k in range(silabas):
            m = tono[quien] + r.choice((-2, 0, 0, 2, 3))
            p.pulso(a + k * paso, m, .07, vol=.1, duty=.5, caida=.04)
    golpe = lambda s: (p.ruido(s, .2, vol=.3, tasa=5000, caida=.06), p.tom(s, 'E2', .5))
    for s in (3.7, 41.8, 53.6, 61.5, 112.6): golpe(sale(s))
    for s in (28.2, 42.8, 56.4, 73.3, 88.7, 213.6): s = sale(s); p.bombo(s, .4); p.bombo(s + .12, .4); p.ruido(s + .28, .25, vol=.2, tasa=9000, caida=.1)   # remate
    p.pulso(sale(60.8), 'C5', .7, vol=.1, slide=-14, caida=.5)                                        # avión
    for s in [x[3] for x in (*PUERTAS, *FUENTES, *PIEZAS)]: p.pulso(sale(s), 'G5', .15, vol=.14)
    for k in range(4): p.pulso(sale(87 + k * .35), 'C3', .2, vol=.18, duty=.5)                       # cuatro veces no
    for *_, clic in TOMAS:
        if clic: p.ruido(sale(clic[0]), .04, vol=.25, tasa=9000, caida=.02)
    for s in (31.2, 48.6, 59.6, 62.4, 113.7): p.pulso(sale(s), 'C3', .25, vol=.15, duty=.5)            # bloqueos y avisos
    for k, n in enumerate(('C5', 'E5', 'G5', 'C6')): p.pulso(sale(37 + k * .12), n, .2, vol=.12)     # el tope sube
    for s in (96.6, 97.5): [p.arpegio(sale(s) + k * .25, ('E6', 'G6'), .2, vol=.12) for k in (0, 1)]   # timbra
    p.triangulo(sale(107.5), 'E3', 1, vol=.4, slide=-14, caida=.6, sostiene=.1)
    p.escribir(str(wav), dur=FIN)


def tramo(a):
    """Codifica TRAMO cuadros desde `a` en su propio archivo."""
    sal = AQUI / f'tramo-{a:05}.ts'
    ff = subprocess.Popen(['ffmpeg', '-v', 'error', '-y', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', '1920x1080', '-r', str(FPS), '-i', '-', '-c:v', 'libx264',
                           '-threads', '1', '-preset', 'medium', '-crf', '22', '-pix_fmt', 'yuv420p', str(sal)], stdin=subprocess.PIPE)
    for f in range(a, min(a + TRAMO, FIN * FPS)): ff.stdin.write(cuadro(reloj_escena(f / FPS)).tobytes())
    ff.stdin.close()
    assert ff.wait() == 0, sal
    return sal


def reloj(s):
    return f'{int(s) // 3600:02}:{int(s) // 60 % 60:02}:{int(s) % 60:02},{round(s % 1 * 1000):03}'


if __name__ == '__main__':
    assert sum((b - a) / v for a, b, v in MONTAJE) <= FIN, 'el montaje pasa de dos minutos'
    for (a, b, *_), (c, *_) in zip(DICEN, DICEN[1:]):
        assert sale(a) < sale(b) <= sale(c) + 1e-6, f'subtítulos encimados en {a}'
    if sys.argv[1:]:
        (sal := Path(sys.argv[1])).mkdir(exist_ok=True)
        for s in sys.argv[2:]: cuadro(float(s)).save(sal / f'{float(s):05.1f}.png')
        sys.exit()
    (AQUI / 'referencia.srt').write_text('\n'.join(f'{i}\n{reloj(sale(a))} --> {reloj(sale(b))}\n{q}: {x}\n' for i, (a, b, q, x) in enumerate(DICEN, 1)))
    wav = AQUI / 'sonido.wav'
    con = CHIP.exists()
    if con: sonido(wav)
    with Pool() as obreros:
        partes = obreros.map(tramo, range(0, FIN * FPS, TRAMO), 1)
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', 'concat:' + '|'.join(map(str, partes)), *(['-i', str(wav), '-c:a', 'aac', '-b:a', '160k'] if con else []),
                    '-c:v', 'copy', '-movflags', '+faststart', str(AQUI / 'referencia.mp4')], check=True)
    for p in (*partes, wav): p.unlink(missing_ok=True)
