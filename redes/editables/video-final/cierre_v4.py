"""V4 añade el pasillo y una disolución de 20 cuadros hacia el humo."""
from pathlib import Path
import subprocess
from PIL import Image, ImageDraw, ImageFont
import montar

def preparar(m, base):
    cartel = Image.new('RGBA', (1920,1080))
    d = ImageDraw.Draw(cartel)
    fuente = ImageFont.truetype(montar.LETRA, 34)
    texto = 'Llamada simulada'
    ancho = round(d.textlength(texto, font=fuente))
    d.rectangle((1840-ancho-40,30,1840,94), fill=(14,14,14,245))
    d.text((1820-ancho/2,62), texto, font=fuente, fill='white', anchor='mm')
    cartel.save(base/'trabajo/llamada.png')
    m['rotulos']=[dict(de=66,a=73,png='trabajo/llamada.png')]
    filtro = (
        '[0:v]scale=1920:1080,setsar=1,setpts=(PTS-STARTPTS)/1.20,fps=30,'
        'format=yuv420p,trim=end_frame=105,fps=30[pasillo];'
        '[1:v]fps=30,setsar=1,format=yuv420p,fps=30[humo];'
        '[pasillo][humo]xfade=transition=fade:duration=0.666667:offset=2.7,format=yuv420p[v]'
    )
    subprocess.run([
        'ffmpeg','-v','error','-y','-threads','3','-ss','4.5','-t','4.4',
        '-i','crudo/20261213_095026.mp4','-ss','0.50','-i','trabajo/humo.mp4',
        '-filter_complex',filtro,'-map','[v]','-frames:v','205','-r','30',
        '-c:v','libx264','-preset','veryfast','-crf','16','trabajo/salida-v4.mp4'
    ],cwd=base,check=True)
    m['video'][-1]['archivo']='trabajo/salida-v4.mp4'
