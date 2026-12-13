"""Hoja de rodaje de «Sigue el rastro»: python3 hacer.py GUION.docx -> hoja-de-rodaje.pdf y .docx. Falla si una frase no es literal."""
import re, subprocess, sys
from pathlib import Path
CAM, OFF = 'A CÁMARA', 'VOZ EN OFF'
V = {  # frases literales del guion aprobado
 '01': ['Hay algo curioso en las emergencias: el dinero puede estar perfectamente justificado en los documentos... y aun así no llegar a quienes lo necesitan'],
 '02': ['Después del sismo se firmaron 1.215 contratos. El 89 % del valor se contrató sin concurso', 'Y cuando hay tanto dinero en movimiento, una pregunta resulta inevitable: ¿cómo seguimos su rastro?'],
 '03': ['Creamos KUPO para responder esa pregunta. Una plataforma que permite controlar los recursos antes de contratar y antes de pagar'],
 '04': ['Empecemos por el presupuesto. ¿Qué pasa si alguien intenta comprometer más dinero del disponible? KUPO lo bloquea', '¿Y si los recursos cambian? El presupuesto se actualiza'],
 '05': ['Después vienen las pruebas. Cinco formas de intentar desviar los recursos', 'Cinco intentos detectados', '178 millones y medio en juego. Cero pesos girados'],
 '06': ['Entonces aparece una contradicción. Los documentos dicen que la entrega se hizo. La familia dice que nunca recibió nada', 'El pago se detiene. Una persona debe revisar y decidir'],
 '07': ['Pero la investigación no termina ahí. La ciudadanía también puede actuar', 'KUPO explica las alternativas, prepara un borrador y permite hacer seguimiento al caso. La decisión siempre es de la persona'],
 '08': ['Y si alguien intenta alterar la información, queda registrado. Cada movimiento deja una huella'],
 '09': ['Software libre. Código documentado. Una solución que ya funciona'],
 '10': ['Porque seguir el dinero no debería ser un misterio']}
ASIS, FAM = '¿Usted recibió la ayuda?', 'No. No me ha llegado nada'
# parada, [(escena, nombre, dónde, [acciones], qué se dice allí: lista de (quién, frase) o None)]
P = [
 ('PASILLO', [
  ('01', 'Una pregunta', 'En la mitad del pasillo, de espaldas a la cámara, con un papel en la mano.', ['Camina despacio, alejándote.', 'Detente.', 'Mira el papel 5 segundos. No mires a la cámara.'], None),
  ('09', 'La solución', 'De pie, con la pared limpia detrás. Cámara en trípode, de la cintura hacia arriba.', ['Mira al lente.', 'Espera 2 segundos, di la frase y quédate quieto 2 segundos más.'], [(CAM, V['09'][0])]),
  ('10', 'Cierre', 'Al comienzo del pasillo largo.', ['Camina alejándote hasta el fondo. No voltees.', 'La cámara no se mueve.'], None)]),
 ('PATIO CENTRAL', [
  ('03', 'La herramienta', 'De pie, con los arcos detrás. Cámara en trípode, de la cintura hacia arriba.', ['Llega caminando y detente.', 'Mira al lente por primera vez.', 'Di la frase con calma.'], [(CAM, V['03'][0])]),
  ('07', 'La siguiente pista', 'Al fondo del patio, de frente a la cámara.', ['Camina hacia la cámara.', 'Di la frase mientras caminas.', 'Sigue de largo y sal del cuadro.'], [(CAM, V['07'][0])])]),
 ('ESCALERAS', [
  ('04', 'Sigamos el dinero', 'Abajo, con una mano en la baranda.', ['Sube a paso normal. Luego baja.', 'Graba una vez desde abajo y otra desde arriba.', 'Graba de cerca los pies y la mano en la baranda.'], None)]),
 ('PINTURAS Y ESTATUA', [
  ('08', 'Sin borrar el rastro', 'De perfil, frente a una pintura, con el celular o un papel en la mano.', ['Mira la pintura 5 segundos.', 'Baja la mirada al celular o al papel 5 segundos.'], None)]),
 ('SALÓN', [
  ('02', 'Las primeras pistas', 'De pie, un poco a un lado del cuadro. Deja espacio libre para poner las cifras.', ['Mira al lente.', 'Di la frase sin afán.'], [(CAM, V['02'][0])]),
  ('05', 'Algo no cuadra', 'En la mesa, con el portátil y unos papeles. Solo se ven las manos.', ['Pasa las hojas.', 'Escribe en el portátil y haz clic.'], None),
  ('06', 'La pieza que faltaba', 'Sentado, en un rincón callado y con fondo sencillo. Celular en la mano.', ['Contesta y escucha.', 'Después del «no», quédate callado 5 segundos. Sin exagerar.', 'Graba de cerca la cara y luego el celular.'], [('ASISTENTE', ASIS), ('FAMILIA', FAM)])])]
A_CAMARA = {V['09'][0], V['03'][0], V['07'][0], V['02'][0]}
PANT = [('02', 'Máquina del tiempo', '/contrafactual', 'Los contratos reales de SECOP II.'), ('03', 'Inicio', '/inicio', 'El logo y la primera pantalla.'), ('04', 'Presupuesto', '/cupo', 'Pedir más de lo disponible, el bloqueo y el tope que cambia.'),
 ('05', 'Poner a prueba', '/ataca', 'Los cinco intentos, cada uno con su resultado.'), ('06', 'Contratos', '/contratos', 'Contrato, factura y recibido; el «no» de la familia; pago frenado.'),
 ('07', 'Ciudadanía', '/ciudadania', 'Las alternativas, el borrador y el seguimiento.'), ('08', 'Auditoría', '/cadena', 'La cadena de movimientos y su verificación.')]

guion = subprocess.run(['pandoc', sys.argv[1], '-t', 'plain', '--wrap=none'], capture_output=True, text=True, check=True).stdout
norma = lambda s: re.sub(r'\s+', ' ', s.replace('…', '...').replace('\xa0', ' '))
frases = [f for v in V.values() for f in v] + [ASIS, FAM]
for f in frases: assert norma(f) in norma(guion), f'no es literal: {f}'
n = len(re.findall('«', norma(guion).split('3. Guion aprobado')[1].split('4. Storyboard')[0])); assert n == len(frases), (n, len(frases))

h = ['<h1>KUPO · Sigue el rastro</h1><p><b>Hoja de rodaje.</b> Se graba por lugares, no en el orden del video.</p><ul><li>Celular horizontal. Cada toma, dos veces.</li><li>Misma ropa en todas las escenas.</li><li>Cuenta 3 segundos antes y después de cada acción.</li><li>En cada lugar, graba 10 segundos vacío y en silencio.</li></ul><p><b>Frente a la cámara solo hay cuatro frases.</b> Las demás se graban al final, solo con audio.</p>']
for i, (lugar, escenas) in enumerate(P, 1):
    h.append(f'<h1 class="lugar">{i}. {lugar}</h1>')
    for num, nombre, donde, haz, di in escenas:
        dice = ''.join(f'<p class="di"><b>{q}:</b> «{f}».</p>' if not f.endswith('?') else f'<p class="di"><b>{q}:</b> «{f}»</p>' for q, f in di) if di else '<p><b>Nada.</b> La voz se pone después.</p>'
        h.append(f'<div class="escena"><h2>Escena {num} · {nombre}</h2><h3>Dónde</h3><p>{donde}</p><h3>Qué haces</h3><ol>{"".join(f"<li>{x}</li>" for x in haz)}</ol><h3>Qué se dice</h3>{dice}</div>')
h.append('<h1 class="lugar">6. VOZ EN OFF</h1><p>En un cuarto callado, con el celular cerca de la boca. Graba cada frase dos veces, con una pausa entre ellas.</p>')
for num, v in V.items():
    for f in v:
        if f not in A_CAMARA: h.append(f'<p class="di"><b>Escena {num}:</b> «{f}{"" if f.endswith("?") else chr(0)}»</p>'.replace('\0»', '».'))
h.append('<h1 class="lugar">7. PANTALLAS DE KUPO</h1><p>Graba la pantalla del computador, no la filmes. Entra primero a <b>kupo.lumak.co/demo</b>.</p><table><tr><th>Escena</th><th>Pantalla</th><th>Qué se debe ver</th></tr>' + ''.join(f'<tr><td>{a}</td><td><b>{b}</b><br>{c}</td><td>{d}</td></tr>' for a, b, c, d in PANT) + '</table><p>Escena 09: animación de las conexiones de KUPO. Escena 10: logo y kupo.lumak.co.</p>')
h.append('<h1>Antes de irte de cada lugar</h1><ul><li>¿Se ve enfocado y se oye bien?</li><li>¿Hay dos tomas de cada escena?</li><li>¿Salió alguien que no dio permiso, o un papel con datos personales?</li></ul>')
CSS = 'body{font:17px/1.45 "IBM Plex Sans",Arial,sans-serif;color:#0e0e0e;margin:0}h1{font-size:27px;margin:0 0 10px}h1.lugar{break-before:page;background:#0e0e0e;color:#fff;padding:12px 14px}h2{font-size:21px;margin:0 0 6px;color:#1f3a6b}h3{font-size:15px;margin:10px 0 2px;color:#555}p,ol,ul{margin:0 0 8px}ol,ul{padding-left:24px}.escena{break-inside:avoid;border-bottom:2px solid #0e0e0e;padding:12px 0}.di{font-size:20px;line-height:1.4;break-inside:avoid;margin-bottom:12px}table{border-collapse:collapse;width:100%}td,th{border-bottom:1px solid #999;padding:7px 8px 7px 0;text-align:left;vertical-align:top}@page{size:148mm 210mm;margin:11mm}'
html = Path('hoja-de-rodaje.html'); html.write_text(f'<!doctype html><html lang="es"><meta charset="utf-8"><title>KUPO: hoja de rodaje</title><style>{CSS}</style>{"".join(h)}</html>')
subprocess.run(['google-chrome', '--headless', '--no-pdf-header-footer', f'--print-to-pdf={Path("hoja-de-rodaje.pdf").resolve()}', html.resolve().as_uri()], check=True, stderr=subprocess.DEVNULL, timeout=60)
subprocess.run(['pandoc', str(html), '-o', 'hoja-de-rodaje.docx'], check=True); html.unlink()
print(len(frases), 'frases literales')
