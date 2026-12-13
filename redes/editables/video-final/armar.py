"""Recorta y limpia las frases elegidas y escribe montaje.json.  python3 armar.py && python3 montar.py montaje.json salida.mp4
Los archivos de crudo/ (tomas originales) y trabajo/proxy (copias 1080p) no van a git."""
import json, subprocess
from pathlib import Path

B = Path(__file__).parent
(B / 'trabajo/voz').mkdir(parents=True, exist_ok=True)
NOTA = 'crudo/Voz 261213_100749.m4a'
LIMPIA = ('highpass=f=80,afftdn=nr=8:nf=-45,equalizer=f=300:t=q:w=1.2:g=-2,'
          'equalizer=f=3500:t=q:w=1:g=2,deesser=i=0.3,acompressor=threshold=-20dB:ratio=3:attack=8:release=120:makeup=2,'
          'loudnorm=I=-16:TP=-2:LRA=7')

voz, subs, video, rotulos = [], [], [], []


def frase(nombre, archivo, desde, hasta, en, textos):
    """desde y hasta: primera y última palabra en el original. textos: [(segundo del original, renglón)]."""
    ini = max(0, desde - 0.15); dura = hasta + 0.25 - ini; sal = f'trabajo/voz/{nombre}.wav'
    subprocess.run(['ffmpeg', '-nostdin', '-v', 'error', '-y', '-ss', str(ini), '-t', str(dura), '-i', archivo, '-vn', '-ac', '1',
                    '-af', f'{LIMPIA},afade=t=in:d=0.01,afade=t=out:st={dura - 0.01}:d=0.01', '-ar', '48000', sal], cwd=B, check=True)
    voz.append({'en': en, 'archivo': sal})
    for k, (t, x) in enumerate(textos):
        fin = textos[k + 1][0] if k + 1 < len(textos) else hasta + 0.2
        subs.append({'de': round(en + max(t, desde) - ini, 2), 'a': round(en + fin - ini, 2), 'texto': x})


def clip(a, archivo, entra=0, **mas):
    """El clip va desde donde terminó el anterior hasta a."""
    c = {'de': video[-1]['a'] if video else 0, 'a': a, 'archivo': archivo, **mas}
    if archivo.endswith('.mp4'): c['entra'] = entra
    video.append(c)


def extra(nombre, en, duracion, lineas):
    voz.append({'en': en, 'archivo': f'insumos/voz/{nombre}.wav'})
    for i, (t, texto) in enumerate(lineas):
        fin = lineas[i+1][0] if i+1 < len(lineas) else duracion
        subs.append({'de': round(en+t,2), 'a': round(en+fin,2), 'texto': texto})


def pon(nombre, de, a):
    rotulos.append({'de': de, 'a': a, 'png': f'insumos/rotulos/{nombre}.png'})


toma = lambda h: f'crudo/20261213_{h}.mp4'
cap = lambda n: f'insumos/capturas/{n}.png'
from PIL import Image
for path in (B / '../../../docs/video/pantallas').glob('1[67]-*.webp'):
    Image.open(path).save(B / 'trabajo' / (path.stem + '.png'))
pan = lambda n: f'trabajo/{n}.png'

# 01 Una pregunta
clip(4.5, toma('094618'))
clip(12, toma('095910'), 1.0)
frase('01', NOTA, 0.0, 8.92, 1.5, [(0, 'Hay algo curioso en las emergencias:'), (2.55, 'el dinero puede estar perfectamente justificado'), (4.9, 'en los documentos… y aun así no llegar'), (7.4, 'a quienes lo necesitan.')])
# 02 Primeras pistas
clip(18, toma('100118'), 2.0)
extra('02a-sismo', 11.35, 6.11, [(0, 'Después del sismo se firmaron 1.215 contratos.'), (3, 'El 89 % del valor se contrató sin concurso.')])
clip(21.5, cap('02-contratos-reales'))
clip(25, toma('095749'), 2.0)
frase('02b', NOTA, 11.4, 18.5, 17.6, [(11.4, 'Y cuando hay tanto dinero en movimiento,'), (14.3, 'una pregunta resulta inevitable:'), (16.6, '¿cómo seguimos su rastro?')])
# 03 La herramienta
clip(28.4, toma('095434'), 4.0)
clip(34, cap('03-inicio'))
extra('03-creamos-kupo', 25.65, 6.86, [(0, 'Creamos KUPO para responder esa pregunta.'), (2.6, 'Una plataforma que permite controlar los recursos'), (4.85, 'antes de contratar y antes de pagar.')])
# 04 Sigamos el dinero
clip(36.5, toma('095749'), 4.5)
clip(38.5, cap('04a-presupuesto'))
clip(40, cap('04b-pide-de-mas'))
clip(41.4, cap('04d-tope-antes'))
clip(46.1, cap('04c-bloqueo'))
clip(49, cap('04e-tope-baja'))
frase('04a', NOTA, 21.64, 29.9, 34.2, [(21.64, 'Empecemos por el presupuesto.'), (23.9, '¿Qué pasa si alguien intenta comprometer'), (26.38, 'más dinero del disponible?'), (28.6, 'KUPO lo bloquea.')])
frase('04b', NOTA, 34.1, 37.38, 43.8, [(34.1, '¿Y si los recursos cambian?'), (36.05, 'El presupuesto se actualiza.')])
# 05 Algo no cuadra
clip(51, toma('100411'), 2.0)
for k, hasta in enumerate((52.5, 54, 55.5, 57, 58.5)):
    clip(hasta, cap(f'05-{k}-intentos'))
clip(66, cap('05-5-intentos'))
frase('05a', NOTA, 43.96, 49.71, 49.55, [(43.96, 'Después vienen las pruebas.'), (46.05, 'Cinco formas de intentar desviar los recursos.')])
frase('05b', NOTA, 53.05, 54.88, 56.48, [(53.05, 'Cinco intentos detectados.')])
frase('05c', NOTA, 56.82, 62.72, 59.48, [(56.82, '178 millones y medio en juego.'), (61.39, 'Cero pesos girados.')])
# 06 La pieza que faltaba
clip(69, toma('100520'), 0.0)
clip(73, toma('100520'), 9.0)
extra('06-asistente', 67, 1.86, [(0, '¿Usted recibió la ayuda?')])
extra('06-familia', 69.65, 2.06, [(0, 'No. No me ha llegado nada.')])
clip(76, cap('06a-contratos'))
clip(80.4, cap('06b-contrato-en-regla'))
clip(84.8, pan('16-pago-frenado'))
clip(86, pan('17-decide-una-persona'))
frase('06a', NOTA, 65.78, 72.85, 73.0, [(65.78, 'Entonces aparece una contradicción.'), (68.0, 'Los documentos dicen que la entrega se hizo.'), (70.78, 'La familia dice que nunca recibió nada.')])
frase('06b', NOTA, 83.64, 87.14, 80.9, [(83.64, 'El pago se detiene.'), (84.98, 'Una persona debe revisar y decidir.')])
# 07 La siguiente pista
clip(91, toma('095526'), 0.0)
extra('07a-ciudadania', 86, 4.91, [(0, 'Pero la investigación no termina ahí.'), (2.5, 'La ciudadanía también puede actuar.')])
clip(93.6, cap('07c-alternativas'))
clip(96, cap('07d-borrador'))
clip(99, cap('07e-seguimiento'))
frase('07b', NOTA, 89.26, 96.24, 91.0, [(89.26, 'KUPO explica las alternativas,'), (91.06, 'prepara un borrador y permite hacer seguimiento.'), (93.86, 'La decisión siempre es de la persona.')])
# 08 Sin borrar el rastro
clip(101.8, toma('095910'), 7.5)
clip(104, cap('08a-auditoria'))
clip(106, cap('08b-huella'))
frase('08', NOTA, 98.76, 104.78, 99.2, [(98.76, 'Y si alguien intenta alterar la información,'), (101.38, 'queda registrado.'), (102.66, 'Cada movimiento deja una huella.')])
# 09 La solución: toma a cámara con su propio audio, sincronizada
clip(109.8, toma('094818'), 3.05)
clip(113, 'insumos/conexiones-09.mp4', 2.73)
frase('09', toma('094818'), 3.2, 6.58, 106.0, [(3.2, 'Software libre. Código documentado.'), (5.16, 'Una solución que ya funciona.')])
# 10 Cierre
clip(115.5, toma('095026'), 4.5)
clip(119.8, toma('095026'), 7.0, color='eq=brightness=-0.42:saturation=0.6')
frase('10', NOTA, 106.7, 109.59, 113.2, [(106.7, 'Porque seguir el dinero no debería ser un misterio.')])

pon('cifra-contratos', 14, 15.5); pon('cifra-sin-concurso', 15.5, 18); pon('aviso-secop', 14, 21.5); pon('logo', 28.4, 33.6)
for de, a in [(28.4, 34), (36.5, 49), (51, 66), (73, 86), (91, 99), (101.8, 106)]:
    pon('aviso-ficticios', de, a)
pon('cifra-intentos', 56.7, 59.5); pon('cifra-en-juego', 59.6, 64); pon('cifra-girados', 64, 66)
pon('aviso-llamada', 66, 73); pon('cierre', 115.5, 120)

json.dump({'video': video, 'voz': voz, 'rotulos': rotulos, 'subtitulos': sorted(subs, key=lambda s: s['de'])},
          open(B / 'montaje.json', 'w'), ensure_ascii=False, indent=1)
