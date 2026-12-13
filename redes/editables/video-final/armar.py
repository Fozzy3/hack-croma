"""Versión 2 del video: escribe montaje.json.  bash cortes.sh && node pantallas.mjs && python3 armar.py && python3 montar.py montaje.json salida.mp4
Cada función de KUPO va en su propia pantalla (insumos/pantallas.html), con nombre, una frase y un acercamiento. Los tiempos de las dos partes deben coincidir.
Los archivos de crudo/ (tomas originales) y trabajo/ no van a git."""
import json, subprocess
from pathlib import Path

B = Path(__file__).parent
NOTA = 'crudo/Voz 261213_100749.m4a'
LIMPIA = ('highpass=f=80,arnndn=m=trabajo/sh.rnnn:mix=0.85,afftdn=nr=8:nf=-45,equalizer=f=300:t=q:w=1.2:g=-2,'
          'equalizer=f=3500:t=q:w=1:g=2,deesser=i=0.3,acompressor=threshold=-20dB:ratio=3:attack=8:release=120:makeup=2,'
          'loudnorm=I=-16:TP=-2:LRA=7')
(B / 'trabajo/voz').mkdir(parents=True, exist_ok=True)
voz, subs, video, rotulos = [], [], [], []


def lineas(en, fin, textos):
    """textos: [(segundo dentro de la frase, renglón)]."""
    for k, (t, x) in enumerate(textos):
        subs.append({'de': round(en + t, 2), 'a': round(en + (textos[k + 1][0] if k + 1 < len(textos) else fin), 2), 'texto': x})


def frase(nombre, en, desde, hasta, textos, archivo=NOTA):
    """Corta la frase entre silencios, para que no entren los «escena 4» de la grabación."""
    sal = f'trabajo/voz/{nombre}.wav'; ini = desde - .08; dura = hasta + .15 - ini
    subprocess.run(['ffmpeg', '-nostdin', '-v', 'error', '-y', '-ss', str(ini), '-t', str(dura), '-i', archivo, '-vn', '-ac', '1',
                    '-af', f'{LIMPIA},afade=t=in:d=0.03,afade=t=out:st={dura - .06}:d=0.06', '-ar', '48000', sal], cwd=B, check=True)
    voz.append({'en': round(en - .08, 2), 'archivo': sal}); lineas(en, hasta - desde + .25, textos)


def lista(nombre, en, dura, textos):
    voz.append({'en': en, 'archivo': f'insumos/voz/{nombre}.wav'}); lineas(en, dura, textos)


def clip(a, archivo, entra=0, **mas):
    """Va desde donde terminó el anterior hasta a."""
    video.append({'de': video[-1]['a'] if video else 0, 'a': a, 'archivo': archivo, 'entra': entra, **mas})


def pon(nombre, de, a):
    rotulos.append({'de': de, 'a': a, 'png': f'insumos/rotulos/{nombre}.png'})


toma = lambda n: f'trabajo/corte/{n}.mp4'
pantalla = lambda n: f'trabajo/pantallas/{n}.mp4'

# El problema
clip(4.3, toma('puerta')); clip(9, toma('cuadro')); clip(15.5, pantalla('cifras')); clip(22.1, toma('escaleras'))
frase('01', .8, .85, 8.9, [(0, 'Hay algo curioso en las emergencias:'), (2.1, 'el dinero puede estar perfectamente justificado'), (4.4, 'en los documentos… y aun así no llegar'), (6.5, 'a quienes lo necesitan.')])
lista('02a-sismo', 9.2, 6.1, [(0, 'Después del sismo se firmaron 1.215 contratos.'), (3, 'El 89 % del valor se contrató sin concurso.')])
frase('02b', 15.6, 12.1, 18.35, [(0, 'Y cuando hay tanto dinero en movimiento,'), (2.3, 'una pregunta resulta inevitable:'), (4.5, '¿cómo seguimos su rastro?')])
# La herramienta
clip(25, toma('arcos')); clip(30, pantalla('vista'))
lista('03-creamos-kupo', 22.3, 6.9, [(0, 'Creamos KUPO para responder esa pregunta.'), (2.6, 'Una plataforma que permite controlar los recursos'), (4.9, 'antes de contratar y antes de pagar.')])
# 1. Presupuesto
clip(43.3, pantalla('presupuesto'))
frase('04a', 30.1, 22.1, 29.95, [(0, 'Empecemos por el presupuesto.'), (2.15, '¿Qué pasa si alguien intenta comprometer'), (4.3, 'más dinero del disponible?'), (6.95, 'KUPO lo bloquea.')])
frase('04b', 38.9, 34.3, 37.3, [(0, '¿Y si los recursos cambian?'), (1.75, 'El presupuesto se actualiza.')])
# 2. Prueba de fraudes
clip(45.5, toma('portatil')); clip(58.9, pantalla('fraudes'))
frase('05a', 43.4, 44, 49.5, [(0, 'Después vienen las pruebas.'), (2.2, 'Cinco formas de intentar desviar los recursos.')])
frase('05b', 51, 53.25, 54.65, [(0, 'Cinco intentos detectados.')])
frase('05c', 52.8, 56.85, 62.55, [(0, '178 millones y medio en juego.'), (3.6, 'Cero pesos girados.')])
# 3. Llamada a la familia
clip(61.3, toma('telefono')); clip(64, toma('contesta')); clip(75.5, pantalla('llamada'))
lista('06-asistente', 59.3, 1.9, [(0, '—¿Usted recibió la ayuda?')]); lista('06-familia', 61.5, 2.1, [(0, '—No. No me ha llegado nada.')])
frase('06a', 64.1, 65.9, 72.65, [(0, 'Entonces aparece una contradicción.'), (2.2, 'Los documentos dicen que la entrega se hizo.'), (4, 'Y la familia dice que nunca recibió nada.')])
frase('06b', 71.2, 83.95, 87.1, [(0, 'El pago se detiene.'), (1.35, 'Una persona debe revisar y decidir.')])
# 4. Reclamo ciudadano
clip(78.3, toma('banca')); clip(88.4, pantalla('reclamo'))
lista('07a-ciudadania', 75.6, 4.9, [(0, 'Pero la investigación no termina ahí.'), (2.5, 'La ciudadanía también puede actuar.')])
frase('07b', 80.9, 89.35, 96.35, [(0, 'KUPO explica las alternativas,'), (2.1, 'prepara un borrador y permite hacer seguimiento.'), (4.6, 'La decisión siempre es de la persona.')])
# 5. Auditoría
clip(95, pantalla('auditoria'))
frase('08', 88.6, 98.8, 104.65, [(0, 'Y si alguien intenta alterar la información,'), (3, 'queda registrado.'), (4.35, 'Cada movimiento deja una huella.')])
# La solución: la toma a cámara empieza en el 2.8 del original y lleva su propia voz
clip(99.1, toma('camara')); clip(102.5, 'insumos/conexiones-09.mp4', 2.6)
frase('09', 95.4, 3.2, 6.58, [(0, 'Software libre. Código documentado.'), (1.96, 'Una solución que ya funciona.')], 'crudo/20261213_094818.mp4')
# Cierre
clip(105.6, toma('pasillo')); clip(109.5, toma('pasillo'), 3.1, color='eq=brightness=-0.42:saturation=0.6')
frase('10', 102.9, 107.15, 109.6, [(0, 'Porque seguir el dinero no debería ser un misterio.')])

pon('aviso-llamada', 58.9, 64); pon('cierre', 105.6, 109.5)
m = {'video': video, 'voz': voz, 'rotulos': rotulos, 'subtitulos': sorted(subs, key=lambda s: s['de'])}
if (B / 'trabajo/musica.mp3').exists(): m['musica'] = {'archivo': 'trabajo/musica.mp3', 'vol': .25}
json.dump(m, open(B / 'montaje.json', 'w'), ensure_ascii=False, indent=1)
