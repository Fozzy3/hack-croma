"""Propuesta de 2 min en pixel art del guion redes/editables/guion-2-minutos.md, para verla antes de grabar.

Usa los personajes, los fondos y el codificador de ../referencia-2/animar.py. Las voces van como subtítulos y pitidos.
  python3 propuesta.py                    -> propuesta.mp4 y propuesta.srt
  python3 propuesta.py CARPETA 4.5 12 ... -> un PNG por segundo pedido, para revisar
"""
import math, random, subprocess, sys
from multiprocessing import get_context
from pathlib import Path
from PIL import Image, ImageDraw, ImageEnhance, ImageFont

AQUI = Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI.parent / 'referencia-2'))
import animar as m
from animar import W, H, X, TINTA, PAPEL, CINABRO, ULTRAMAR, LAPIS, OCRE, ORO, GRIS, VERDE, caja, entre, mezcla, papel, persona, croma, pixelar

# desde, hasta, quién, texto. «Croma» es la voz que narra: sale sin nombre.
m.DICEN = DICEN = [
    (.4, 2.2, 'Croma', 'Imagina que hay una emergencia.'),
    (2.4, 3.9, 'Croma', 'Se aprueba el dinero,'),
    (4.0, 5.3, 'Croma', 'se firman los contratos,'),
    (5.4, 6.7, 'Croma', 'se pagan las facturas…'),
    (6.8, 8.1, 'Croma', 'Todo parece estar en orden.'),
    (8.3, 11.2, 'Croma', 'Pero hay una pequeña pregunta: ¿la ayuda llegó?'),
    (11.8, 14.2, 'Croma', 'Después del sismo se firmaron 1.215 contratos.'),
    (14.4, 16.8, 'Croma', 'El 89 % del valor se contrató sin concurso.'),
    (17.0, 18.9, 'Croma', 'Mucho dinero, muchos contratos…'),
    (19.1, 21.2, 'Croma', '¿Y quién está vigilando?'),
    (22.2, 23.7, 'Croma', 'Para eso creamos KUPO.'),
    (23.9, 26.0, 'Croma', 'No es otro sitio para guardar documentos.'),
    (26.2, 29.6, 'Croma', 'Pone a prueba cada peso antes de que salga.'),
    (30.3, 32.4, 'Croma', '¿Quieres gastar más de lo que tienes?'),
    (32.6, 33.9, 'Croma', 'Adelante, inténtalo.'),
    (35.6, 36.8, 'Croma', 'No se puede.'),
    (37.0, 39.2, 'Croma', '¿Y si el cooperante retira sus recursos?'),
    (39.8, 41.6, 'Croma', 'El presupuesto se ajusta.'),
    (41.8, 44.8, 'Croma', 'No puedes comprometer dinero que ya no existe.'),
    (45.2, 47.2, 'Croma', 'También intentamos engañarlo de cinco maneras:'),
    (47.4, 48.8, 'Croma', 'facturas repetidas,'),
    (49.0, 50.4, 'Croma', 'empresas de papel,'),
    (50.6, 52.0, 'Croma', 'cotizaciones calcadas,'),
    (52.2, 53.6, 'Croma', 'familias que no existen'),
    (53.8, 55.4, 'Croma', 'y entregas que nunca llegaron.'),
    (55.8, 56.8, 'Croma', '¿El resultado?'),
    (57.0, 59.2, 'Croma', '178 millones y medio en riesgo…'),
    (59.5, 61.5, 'Croma', 'y cero pesos girados.'),
    (62.2, 64.6, 'Croma', 'Pero esperen. Hay algo que todavía falta.'),
    (66.6, 68.8, 'Lucía', 'Hola, estamos verificando la entrega de la ayuda.'),
    (68.9, 70.6, 'Lucía', '¿Usted recibió lo que le correspondía?'),
    (71.1, 73.2, 'Marta', 'No. A mí no me ha llegado nada.'),
    (75.2, 77.0, 'Croma', 'Los documentos dicen una cosa.'),
    (77.1, 78.7, 'Croma', 'La persona dice otra.'),
    (79.0, 81.8, 'Croma', 'El pago se frena. La decisión final la toma una persona.'),
    (82.3, 84.6, 'Croma', 'Y la familia no se queda sin opciones.'),
    (84.8, 87.0, 'Croma', 'KUPO le muestra cómo puede actuar,'),
    (87.2, 89.2, 'Croma', 'le prepara un borrador'),
    (89.4, 92.0, 'Croma', 'y le permite hacer seguimiento a su caso.'),
    (92.4, 97.2, 'Croma', 'Porque conocer sus derechos también es parte de la transparencia.'),
    (98.3, 101.2, 'Croma', 'Y si alguien intenta cambiar un dato después,'),
    (101.5, 103.0, 'Croma', 'queda registrado.'),
    (103.4, 106.4, 'Croma', 'Aquí no hay modificaciones invisibles.'),
    (107.2, 109.2, 'Croma', 'Es software libre, está documentado'),
    (109.4, 111.2, 'Croma', 'y ya puedes probarlo.'),
    (111.8, 115.0, 'Croma', 'El dinero público no solo debe cuadrar en los papeles.'),
    (115.2, 117.6, 'Croma', 'Debe llegar a las personas.'),
]
NOMBRE = {'Lucía': 'Asistente', 'Marta': 'Familia'}
FICTICIO = 'Empresas y datos ficticios'
AVISOS = [(11.5, 19, 'SECOP II, consulta del 12 de diciembre de 2026'), (30, 62, FICTICIO), (65, 74, 'Llamada simulada · datos ficticios'), (74, 82, FICTICIO),
          (82, 98, 'Orienta y prepara el borrador. La persona decide si lo presenta.'), (98, 106.8, FICTICIO), (112, 118, 'Complementa a SECOP, no lo reemplaza')]
m.MONTAJE, m.FIN, m.AQUI = [(0, 118, 1)], 118, AQUI
FONDO, ROJO_OSCURO = '#14181c', '#3a1510'


def letra(tam, peso=600):
    return ImageFont.truetype(str(m.LETRA).format(peso), tam)


def rotulo(d, x, y, texto, tam, c=PAPEL, fondo=None, ancla='mm'):
    """Letra sin suavizar en el lienzo pequeño: al ampliar queda en píxeles."""
    d.fontmode = '1'; f = letra(tam)
    if fondo:
        a, b, e, g = d.textbbox((x, y), texto, f, anchor=ancla); caja(d, a - 4, b - 3, e - a + 8, g - b + 6, fondo)
    d.text((x, y), texto, c, f, anchor=ancla)


def estampa(im, x, y, texto, t, desde, c=CINABRO, tam=22):
    """Sello que cae sobre el cuadro."""
    if t < desde: return
    s = 1.7 - .7 * min(1, (t - desde) / .15)
    f = letra(round(tam * s)); w = int(f.getlength(texto)) + 16; h = round(tam * s * 1.35)
    p = Image.new('RGBA', (w, h)); d = ImageDraw.Draw(p); d.fontmode = '1'
    d.rectangle((0, 0, w - 1, h - 1), fill=TINTA, outline=c, width=2); d.text((w / 2, h / 2), texto, c, f, anchor='mm')
    p = p.rotate(6, Image.NEAREST, expand=True); im.paste(p, (round(x - p.width / 2), round(y - p.height / 2)), p)


def moneda(d, x, y, r=8, c=ORO):
    d.ellipse((x - r, y - r, x + r, y + r), fill=OCRE); d.ellipse((x - r + 2, y - r + 1, x + r - 1, y + r - 2), fill=c); rotulo(d, x + 1, y, '$', r + 4, '#5c3d10')


def arco(d, x, y, u, c=PAPEL, p=1.0):
    """El isotipo de KUPO: arco y tres barras que suben."""
    d.arc((x - 8 * u, y - 18 * u, x + 8 * u, y - 2 * u), 180, 180 + 180 * p, fill=c, width=max(2, round(1.6 * u)))
    g = max(2, round(1.6 * u))
    if p >= 1: caja(d, x - 8 * u, y - 10 * u, g, 10 * u, c); caja(d, x + 8 * u - g + 1, y - 10 * u, g, 10 * u, c)
    for k, al in ((-4, 6), (0, 9), (4, 4)): caja(d, x + k * u - g / 2, y - al * u * p, g, al * u * p, c)


_g = Image.open(m.OBRAS / 'gioconda.jpg').convert('RGB'); _r = pixelar(m.OBRAS / 'gioconda.jpg', 170, H, 30, 1.0, (0, int(_g.height * .03), _g.width, int(_g.height * .74)))
RETRATO = Image.new('RGB', (W, H), FONDO); RETRATO.paste(_r, (75, 0))
ATARDECER = Image.blend(m.PATIO, Image.new('RGB', (W, H), '#b3541f'), .28)
NOCHE = ImageEnhance.Brightness(m.CORREDOR).enhance(.45)


def humo(im, t, p):
    """Velo de humo por tramas: p=1 tapa todo, p=0 despeja."""
    q = im.load(); tonos = [(20, 24, 28), (34, 39, 44), (52, 58, 64)]
    for y in range(0, H, 2):
        for x in range(0, W, 2):
            v = math.sin(x * .035 + t * 1.1 + math.sin(y * .05 - t)) + math.sin(y * .06 - t * .8 + x * .012); r = math.hypot((x - 160) / 150, (y - 80) / 110)
            if v / 4 + .5 + r * .55 < p * 1.9 - .1 + ((x // 2 * 7 + y // 2 * 13) % 16) / 40:
                c = tonos[min(2, int((v + 2) * .75))]
                for a, b in ((0, 0), (1, 0), (0, 1), (1, 1)): q[x + a, y + b] = c


def gancho(im, t):
    d = ImageDraw.Draw(im)
    if t < 2.4 or t >= 8.2:
        im.paste(RETRATO)
        if m.habla('Croma', t): caja(d, 149, 59, 10, 3, '#4a1d14')
        humo(im, t, 1 - entre(t, 0, 2.2) * .8 if t < 2.4 else .02)
        if t >= 9.7: rotulo(d, 160, 125, '¿LA AYUDA LLEGÓ?', 22, PAPEL, TINTA)
        return
    im.paste(NOCHE); m.mesa(d, 50, 112, 220)
    if t < 4:
        for k in range(14):
            c = min(1, max(0, (t - 2.4 - k * .08) / .3)); moneda(d, 90 + k % 7 * 23, mezcla(-10, 102 - k // 7 * 14, c * c))
        estampa(im, 160, 50, 'APROBADO', t, 3.2, VERDE)
    elif t < 5.4:
        caja(d, 110, 22, 100, 88, PAPEL); rotulo(d, 160, 33, 'CONTRATO', 13, TINTA)
        for k in range(5): caja(d, 120, 46 + k * 8, 80 - k % 2 * 18, 2, GRIS)
        p = min(1, (t - 4.2) / .7); pts = [(125 + k * 1.3, 97 + math.sin(k * .8) * 5) for k in range(max(2, int(40 * p)))]; d.line(pts, fill=ULTRAMAR, width=2)
        caja(d, pts[-1][0], pts[-1][1] - 14, 4, 14, OCRE)
    else:
        for k in range(5):
            if t > 5.4 + k * .16:
                x = 62 + k * 42; caja(d, x, 56, 32, 46, PAPEL); [caja(d, x + 4, 62 + j * 6, 24 - j % 2 * 8, 2, GRIS) for j in range(4)]; caja(d, x + 4, 88, 24, 9, VERDE)
                d.line((x + 11, 92, x + 14, 95, x + 21, 89), fill=PAPEL, width=2)
        estampa(im, 160, 38, 'TODO EN ORDEN', t, 6.9, VERDE, 20)


def problema(im, t):
    im.paste(ATARDECER); d = ImageDraw.Draw(im)
    for k in range(34):                                 # contratos que llueven y se apilan
        v = t - 11.8 - k * .13; x = 8 + k * 53 % 292
        if v > 0: papel(d, x, min(156 - k // 12 * 9, -20 + v * 130), PAPEL if k % 3 else '#dcd8cc')
    if t < 14.3:
        if t > 12.4: rotulo(d, 160, 54, '1.215', 62, PAPEL, TINTA); rotulo(d, 160, 103, 'CONTRATOS', 20, ORO, TINTA)
    elif t < 19: rotulo(d, 160, 54, '89 %', 62, PAPEL, CINABRO); rotulo(d, 160, 103, 'SIN CONCURSO', 20, ORO, TINTA)
    else:
        rotulo(d, 160, 40, '¿QUIÉN VIGILA?', 30, PAPEL, TINTA)
        persona(d, 60 + (t - 19) * 45, 150, t, 'Funcionario', u=2, mira=1 if int(t * 2) % 2 else -1)


def presenta(im, t):
    im.paste(FONDO, (0, 0, W, H)); d = ImageDraw.Draw(im)
    if t < 26.1:
        arco(d, 84, 118, 5, PAPEL, entre(t, 22, 22.9))
        for k, l in enumerate('KUPO'):
            if t > 22.7 + k * .12: rotulo(d, 152 + k * 38, 82 - 10 * (1 - min(1, (t - 22.7 - k * .12) / .12)), l, 52)
        return
    caja(d, 0, 132, W, 4, OCRE); arco(d, 160, 132, 7, PAPEL)
    for k in range(7):                                  # cada peso pasa por el arco: verde sigue, rojo se devuelve
        v = (t - 26 - k * .5) * 95; malo = k % 3 == 2
        if v < 0: continue
        x = v if not malo or v < 150 else 300 - v; y = 123 if not malo or v < 150 else 123 - abs(math.sin((v - 150) / 22)) * 18
        if -10 < x < W + 10: moneda(d, x, y, 8, ORO if v < 150 else ('#9fd0a8' if not malo else '#e0705c'))
    for x, y in ((40, 34), (280, 34)): caja(d, x - 18, y - 12, 36, 24, '#20262b')
    malo = int((t - 27.6) / .5) % 3 == 2 and t > 27.6; rotulo(d, 280, 34, 'NO' if malo else 'SÍ', 16, '#e0705c' if malo else '#9fd0a8'); rotulo(d, 40, 34, '¿?', 16, ORO)


def tope(im, t):
    """El cupo del agua, como barra de energía. Las mismas cifras de la portada: 280 de 300, pide 60, y 210 tras el retiro."""
    im.paste(NOCHE); d = ImageDraw.Draw(im); rojo = 34.5 < t < 37 or t > 40
    rotulo(d, 20, 16, 'AGUA', 18, PAPEL, None, 'lm'); z = 280 / 360
    T = mezcla(300, 210, entre(t, 39.3, 40)); pide = 60 * entre(t, 33.6, 34.4) if t < 36.9 else 60 * (1 - entre(t, 36.9, 37.2))
    caja(d, 18, 30, 284, 28, PAPEL); caja(d, 20, 32, 280, 24, '#20262b')
    for k in range(0, int((280 + pide) * z), 7): caja(d, 20 + k, 32, 6, 24, CINABRO if k > T * z - 3 else LAPIS)
    caja(d, 20 + T * z, 24, 3, 40, ORO); rotulo(d, 20 + T * z, 72, f'TOPE ${round(T)} M', 13, ORO)
    if 33.5 < t < 37: rotulo(d, 300, 16, '+ $60 M', 18, '#e0705c', None, 'rm')
    if t > 40: rotulo(d, 300, 16, 'EXCEDIDO $70 M', 16, '#e0705c', None, 'rm')
    empuja = 33.4 < t < 34.6
    if t < 37.2: persona(d, 84 + (3 if empuja and int(t * 10) % 2 else 0), 152, t, 'Funcionario', (116, 84) if t > 32.6 else None)
    else:                                               # el cooperante se lleva su parte
        x = mezcla(120, -30, entre(t, 38.6, 41.6)); persona(d, x, 152, t, 'Proveedor', mira=-1); caja(d, x - 30, 112, 20, 22, OCRE); rotulo(d, x - 20, 123, '$', 16, '#5c3d10')
    croma(im, 232, 148, t)
    estampa(im, 150, 108, 'BLOQUEADO', t, 34.7, '#e0705c') if t < 36.9 else None


FRAUDES = [(47.4, 'FACTURA REPETIDA', 22), (49.0, 'EMPRESA DE PAPEL', 33), (50.6, 'COTIZACIONES CALCADAS', 27.5), (52.2, 'FAMILIAS QUE NO EXISTEN', 48), (53.8, 'NUNCA LLEGÓ', 48)]


def pesos(v):
    return f'${v:g} M'.replace('.', ',')


def fraudes(im, t):
    im.paste(FONDO, (0, 0, W, H)); d = ImageDraw.Draw(im)
    for x in range(0, W, 16): caja(d, x, 138, 15, 5, '#2a3138')
    if t < 47.4:
        rotulo(d, 160, 30, '5 INTENTOS', 38, ORO); persona(d, 70, 138, t, 'Proveedor', pelos=True); persona(d, 250, 138, t, 'Funcionario', mira=-1)
        if int(t * 4) % 2: rotulo(d, 160, 104, 'LISTOS…', 16)
        return
    if t >= 55.6:
        r = min(1, max(0, (t - 56.9) / 1.2)); rotulo(d, 160, 26, 'EN RIESGO', 15, GRIS); rotulo(d, 160, 52, '$' + f'{178.5 * r:.1f}'.replace('.', ',') + ' M', 34, '#e0705c')
        if t > 59.4: rotulo(d, 160, 84, 'GIRADOS', 15, GRIS); rotulo(d, 160, 114, '$0', 46 if t > 59.6 else 60, '#9fd0a8')
        return
    k = [k for k, f in enumerate(FRAUDES) if t >= f[0]][-1]; a, nombre, v = FRAUDES[k]; s = t - a
    rotulo(d, 10, 12, f'INTENTO {k + 1}/5', 13, ORO, None, 'lm'); rotulo(d, 310, 12, pesos(v), 13, PAPEL, None, 'rm'); rotulo(d, 160, 32, nombre, 16)
    if k == 0:
        for j in range(2): x = 104 + j * 62; caja(d, x, 54, 50, 72, PAPEL); rotulo(d, x + 25, 66, 'TQ-101', 11, TINTA); [caja(d, x + 7, 78 + n * 8, 36 - n % 2 * 10, 2, GRIS) for n in range(5)]
    elif k == 1:                                        # fachada de papel que se dobla
        b = 14 * max(0, math.sin(s * 9)) * (s > .3); d.polygon([(110 + b, 56), (210 + b, 56), (210, 134), (110, 134)], fill='#e9e4d6'); rotulo(d, 160 + b / 2, 70, 'S.A.S.', 16, TINTA)
        for j in range(3): caja(d, 122 + j * 28 + b / 3, 88, 16, 16, LAPIS)
        caja(d, 152, 112, 16, 22, '#7a4a26'); caja(d, 226, 70, 4, 64, '#7a4a26')
    elif k == 2:
        for j in range(3): x = 72 + j * 62; caja(d, x, 56, 52, 70, PAPEL); rotulo(d, x + 26, 74, '$27,5', 13, TINTA); [caja(d, x + 8, 88 + n * 8, 36, 2, GRIS) for n in range(4)]
    elif k == 3:                                        # siluetas que parpadean
        for j in range(6):
            x = 62 + j * 40
            if (int(s * 8) + j) % 3: c = '#4a545d'; caja(d, x - 7, 64, 14, 15, c); caja(d, x - 11, 81, 22, 32, c); caja(d, x - 8, 113, 6, 20, c); caja(d, x + 2, 113, 6, 20, c); rotulo(d, x, 96, '?', 16, ORO)
    else:
        x = mezcla(-70, 120, min(1, s / .5)); caja(d, x, 76, 70, 46, OCRE); caja(d, x + 70, 92, 26, 30, CINABRO); caja(d, x + 78, 96, 14, 10, LAPIS); [d.ellipse((x + q, 116, x + q + 18, 134), fill='#3b444c') for q in (10, 72)]
        if s > .45: caja(d, x + 5, 81, 60, 36, TINTA); rotulo(d, x + 35, 99, 'VACÍO', 14, '#e0705c')
    estampa(im, 160, 92, 'FRENADO', t, a + .75, '#e0705c', 28)


def falta(im, t):
    im.paste(TINTA, (0, 0, W, H)); d = ImageDraw.Draw(im)
    tel = int(t * 10) % 2 * 2 if t > 63.4 else 0
    caja(d, 146 + tel, 56, 28, 50, '#2a3138'); caja(d, 149 + tel, 61, 22, 36, LAPIS if t > 63.4 else '#171b1f'); caja(d, 157 + tel, 100, 6, 3, GRIS)
    if t > 63.4 and int(t * 5) % 2: [d.arc((160 - r, 80 - r, 160 + r, 80 + r), a, a + 60, fill=ORO, width=2) for r in (36, 48) for a in (150, -30)]


def llamada(im, t):
    """Sin chistes: Marta y su teléfono."""
    im.paste('#d8d3c8', (0, 0, W, H)); d = ImageDraw.Draw(im)
    caja(d, 0, 146, W, 40, '#b9b1a2'); caja(d, 14, 20, 40, 48, '#f2efe6'); caja(d, 17, 23, 34, 42, '#9fbdd6'); caja(d, 33, 20, 2, 48, '#b9b1a2')
    cerca = t > 70.9; u = 4 if cerca else 3; px, py = 100, 246 if cerca else 178; mx, my = (px + 8 * u, py - 33 * u) if t > 66.2 else (px + 13 * u, py - 18 * u)
    persona(d, px, py, t, 'Marta', (mx, my), u=u); caja(d, mx - u, my - 4 * u, 3 * u, 6 * u, TINTA); caja(d, mx - u + 1, my - 4 * u + 1, 3 * u - 2, 4 * u, LAPIS)
    caja(d, 198, 12, 100, 132, TINTA); caja(d, 203, 18, 90, 118, '#f5f5f2'); rotulo(d, 248, 32, 'KUPO', 14, TINTA); rotulo(d, 248, 48, 'VERIFICACIÓN', 11, GRIS)
    if t < 66.2:
        rotulo(d, 248, 78, 'LLAMANDO…' if int(t * 3) % 2 else 'LLAMANDO', 12, TINTA)
    elif t < 71:
        for k in range(11): h = 4 + (abs(math.sin(t * 9 + k * 1.3)) * 34 if m.habla('Lucía', t) or int(t * 10) % 3 else 4); caja(d, 212 + k * 7, 82 - h / 2, 4, h, VERDE)
    else:
        rotulo(d, 248, 72, '¿LA RECIBIÓ?', 12, TINTA)
        if t > 71.4: rotulo(d, 248, 98, 'NO', 34, CINABRO)
    caja(d, 222, 120, 52, 11, CINABRO); rotulo(d, 248, 126, 'COLGAR', 10)


def silencio(im, t):
    """Dos segundos callados; después, lo que dice el papel contra lo que dice la persona."""
    im.paste(TINTA, (0, 0, W, H)); d = ImageDraw.Draw(im); p = entre(t, 73.4, 74)
    if t < 79:
        caja(d, 130, 24, 60, 84, '#c65a49' if t > 73.9 else PAPEL); rotulo(d, 160, 38, 'IN-412', 12, TINTA); [caja(d, 138, 50 + n * 9, 44 - n % 2 * 12, 2, ROJO_OSCURO if t > 73.9 else GRIS) for n in range(6)]
        if t > 74.4: rotulo(d, 252, 56, '16', 60); rotulo(d, 252, 100, 'DICE EL PAPEL', 11, GRIS)
        if t > 74.8: rotulo(d, 66, 56, '0', 60, '#e0705c'); rotulo(d, 66, 100, 'DICE LA FAMILIA', 11, GRIS)
        return
    im.paste(NOCHE); m.mesa(d, 110, 112, 100); papel(d, 150, 92, '#e0705c'); persona(d, 84, 146, t, 'Funcionario', (124, 100)); croma(im, 226, 130, t); caja(d, 236, 130, 5, 16, '#3a2c1c'); caja(d, 260, 130, 5, 16, '#3a2c1c')
    estampa(im, 160, 46, 'PAGO FRENADO', t, 79.2, '#e0705c', 24)


RUTAS = [('PETICIÓN', 60, LAPIS), ('VEEDURÍA', 160, ORO), ('TUTELA', 260, '#a9d6b0')]


def rutas(im, t):
    im.paste(FONDO, (0, 0, W, H)); d = ImageDraw.Draw(im); caja(d, 0, 138, W, 42, '#20262b')
    if t < 87.1 or t >= 92.2:
        for k, (n, x, c) in enumerate(RUTAS):
            if t < 82.6 + k * .5: continue
            d.pieslice((x - 26, 28, x + 26, 80), 180, 360, fill=c); caja(d, x - 26, 54, 53, 84, c); d.pieslice((x - 20, 34, x + 20, 74), 180, 360, fill=PAPEL if t > 85 or t > 92 else '#171b1f'); caja(d, x - 20, 54, 41, 84, PAPEL if t > 85 else '#171b1f')
            rotulo(d, x, 18, n, 13, c)
        x = mezcla(-20, 110, min(1, (t - 82.2) / 3)) if t < 87.1 else mezcla(110, 160, entre(t, 92.2, 94))
        persona(d, x, 160 - (int(t * 6) % 2 * 2 if t < 85.2 or 92.2 < t < 94 else 0), t, 'Marta')
        return
    persona(d, 62, 160, t, 'Marta', (98, 92)); p = min(1, (t - 87.2) / 1.2); caja(d, 130, 28, 160, 12, '#3b444c'); h = 98 * p
    caja(d, 146, 38, 128, h, PAPEL)
    if h > 18: rotulo(d, 210, 50, 'BORRADOR', 14, TINTA)
    for n in range(5):
        if h > 30 + n * 9: caja(d, 156, 62 + n * 8, 108 - n % 3 * 22, 2, GRIS)
    if t > 89.5: caja(d, 152, 106, 116, 24, ULTRAMAR); rotulo(d, 210, 118, 'CASO 0412', 16)


def cadena(im, t):
    """Le quitan un cero a la factura: se rompe ese eslabón y todos los que siguen."""
    im.paste(FONDO, (0, 0, W, H)); d = ImageDraw.Draw(im)
    for k, (n, v) in enumerate((('CONTRATO', '$22.000.000'), ('FACTURA', '$2.200.000' if t > 100.6 else '$22.000.000'), ('PAGO', '$22.000.000'))):
        x = 8 + k * 106; malo = k > 0 and t > 101.4 + (k - 1) * .35; tz = int(t * 12) % 2 if malo and t < 102.4 else 0
        if k: [caja(d, x - 16 + j * 6, 62 + tz, 4, 5, '#e0705c' if malo else ORO) for j in range(3) if not malo or j != 1]
        caja(d, x, 34 + tz, 92, 62, '#e0705c' if malo else ORO); caja(d, x + 3, 37 + tz, 86, 56, ROJO_OSCURO if malo else '#20262b'); rotulo(d, x + 46, 49 + tz, n, 13); rotulo(d, x + 46, 67 + tz, v, 13, ORO)
        r = random.Random(f'{n}{malo}{int(t * 8) if malo and t < 102.4 else 0}'); rotulo(d, x + 46, 84 + tz, ''.join(r.choice('0123456789abcdef') for _ in range(9)), 11, GRIS)
    if t < 103: x = mezcla(20, 110, entre(t, 98.4, 100)); persona(d, x, 190, t, 'Funcionario', (mezcla(x + 20, 176, entre(t, 100, 100.5)), 78 if 100 < t < 101.4 else 130))
    estampa(im, 160, 122, 'TE VIMOS', t, 102.6, '#e0705c', 30)


PIEZAS = [(160, 22, 'WEB · ANGULAR', 107.2, LAPIS), (160, 52, 'API · SPRING BOOT', 107.6, '#e0705c'), (66, 84, 'POSTGRES', 108.0, '#a9d6b0'), (246, 84, 'AUDITORÍA SHA-256', 108.4, ORO)]


def detras(im, t):
    im.paste(m.CIUDAD); d = ImageDraw.Draw(im)
    if t < 109.3:
        for a, b in ((0, 1), (1, 2), (1, 3)):
            if t > PIEZAS[b][3]:
                (x, y, *_), (x2, y2, *_) = PIEZAS[a], PIEZAS[b]; d.line((x, y, x2, y2), fill=PAPEL, width=2); q = (t * 1.6) % 1; caja(d, mezcla(x, x2, q) - 2, mezcla(y, y2, q) - 2, 5, 5, ORO)
        for x, y, n, a, c in PIEZAS:
            if t >= a: rotulo(d, x, y, n, 14, c, TINTA)
        return
    for k, n in enumerate(('CÓDIGO ABIERTO', 'DOCUMENTACIÓN', 'GUÍA VISUAL')):
        if t > 109.3 + k * .3: caja(d, 84 + k * 8, 22 + k * 34, 136, 26, TINTA); caja(d, 86 + k * 8, 24 + k * 34, 132, 22, PAPEL); rotulo(d, 152 + k * 8, 35 + k * 34, n, 14, TINTA)


def cierre(im, t):
    p = entre(t, 111.4, 112.2); a, b = m.ADAN.load(), im.load()
    for y in range(H):
        for x in range(W):
            if (x * 7 + y * 13) % 16 < p * 16: b[x, y] = a[x, y]
    if t > 114.9:
        d = ImageDraw.Draw(im); caja(d, 58, 34, 204, 84, TINTA); arco(d, 94, 88, 2.4); rotulo(d, 184, 66, 'KUPO', 42); rotulo(d, 160, 105, 'kupo.lumak.co', 16, ORO)


ESCENAS = [(0, gancho), (11.5, problema), (21.8, presenta), (30, tope), (45, fraudes), (62, falta), (65, llamada), (73.4, silencio), (82, rutas), (98, cadena), (106.8, detras), (111.4, cierre)]


def cuadro(t):
    im = Image.new('RGB', (W, H), TINTA); tp = int(t * 10 + 1e-6) / 10
    [e for a, e in ESCENAS if tp >= a][-1](im, tp)
    im = im.resize((W * X, H * X), Image.NEAREST); d = ImageDraw.Draw(im)
    for a, b, quien, texto in DICEN:
        if a <= t < b:
            q = f'{NOMBRE[quien]}: ' if quien in NOMBRE else ''; f = m.NEGRA
            if (w := d.textlength(q + texto, f)) > 1780: f = letra(int(58 * 1780 / w)); w = d.textlength(q + texto, f)
            x = (1920 - w) / 2; d.rectangle((x - 28, 902, x + w + 28, 994), fill=TINTA)
            d.text((x, 946), q, m.COLOR[quien], f, anchor='lm'); d.text((x + d.textlength(q, f), 946), texto, PAPEL, f, anchor='lm')
    for a, b, texto in AVISOS:
        if a <= t < b: w = d.textlength(texto, m.FINA); d.rectangle((960 - w / 2 - 16, 1008, 960 + w / 2 + 16, 1054), fill=TINTA); d.text((960, 1030), texto, '#c9ced2', m.FINA, anchor='mm')
    return im


m.cuadro = cuadro


def sonido(wav):
    """Chip: arranca suave, corre en las pruebas, calla en la llamada y vuelve con las rutas."""
    sys.path.insert(0, str(m.CHIP))
    from chip import Pista
    p = Pista(bpm=120, compases=60)
    acordes = [('A2', 'A4', 'C5', 'E5'), ('F2', 'A4', 'C5', 'F5'), ('C3', 'G4', 'C5', 'E5'), ('G2', 'G4', 'B4', 'D5')]
    for c in range(59):
        s = c * 2
        if 60 < s < 82: continue
        bajo, *n = acordes[c % 4]; rapido = 30 <= s < 62 or 98 <= s < 112; pasos = 16 if rapido else 8
        for k in range(pasos): p.pulso(s + k * 2 / pasos, n[(0, 1, 2, 1)[k % 4]], .16, vol=.05, duty=.125, caida=.09, pan=-.3)
        for k in (0, 1): p.triangulo(s + k, bajo, .4, vol=.2, caida=.3, sostiene=.2)
        if rapido: [p.bombo(s + k, .3) for k in (0, 1)]; [p.charles(s + .5 + k, .05) for k in (0, 1)]
    for a, b, quien, texto in DICEN:
        n = max(2, round(len(texto) / 2.6)); paso = min(.15, (b - a - .2) / n); r = random.Random(texto)
        for k in range(n): p.pulso(a + k * paso, {'Croma': 64, 'Lucía': 71, 'Marta': 67}[quien] + r.choice((-2, 0, 0, 2, 3)), .07, vol=.09, duty=.5, caida=.04)
    for s in (3.2, 6.9, 12.4, 14.3, 34.7, *(f[0] + .75 for f in FRAUDES), 59.5, 79.2, 102.6): p.ruido(s, .2, vol=.3, tasa=5000, caida=.06); p.tom(s, 'E2', .5)
    for s in (22.7, 22.82, 22.94, 23.06, *(82.6 + k * .5 for k in range(3)), 89.5, *(x[3] for x in PIEZAS), 114.9): p.pulso(s, 'G5', .15, vol=.13)
    for s in (39.3, 101.4): p.pulso(s, 'C4', .6, vol=.14, slide=-12, caida=.5)
    for s in (63.4, 64.2, 65.1): [p.arpegio(s + k * .25, ('E6', 'G6'), .2, vol=.12) for k in (0, 1)]
    p.triangulo(73.5, 'E3', 1, vol=.4, slide=-14, caida=.6, sostiene=.1)
    p.escribir(str(wav), dur=m.FIN)


if __name__ == '__main__':
    for (a, b, *_), (c, *_) in zip(DICEN, DICEN[1:]): assert a < b <= c, f'subtítulos encimados en {a}'
    if sys.argv[1:]:
        (sal := Path(sys.argv[1])).mkdir(exist_ok=True)
        for s in sys.argv[2:]: cuadro(float(s)).save(sal / f'{float(s):05.1f}.png')
        sys.exit()
    (AQUI / 'propuesta.srt').write_text('\n'.join(f'{i}\n{m.reloj(a)} --> {m.reloj(b)}\n{NOMBRE[q] + ": " if q in NOMBRE else ""}{x}\n' for i, (a, b, q, x) in enumerate(DICEN, 1)))
    sonido(wav := AQUI / 'sonido.wav')
    with get_context('fork').Pool() as obreros: partes = obreros.map(m.tramo, range(0, m.FIN * m.FPS, m.TRAMO), 1)
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', 'concat:' + '|'.join(map(str, partes)), '-i', str(wav), '-c:a', 'aac', '-b:a', '160k', '-c:v', 'copy', '-movflags', '+faststart', str(AQUI / 'propuesta.mp4')], check=True)
    for p in (*partes, wav): p.unlink()
