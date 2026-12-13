from pathlib import Path
import json
import montar

base=Path(__file__).resolve().parent
dest=base.parents[1]/'entregables/video-final'
m=json.loads((base/'montaje.json').read_text(encoding='utf8'))
clips=m['video']
def pantalla(i,inicio,fin,duracion):
    p=next((dest/'pantallas').glob(f'{i:02}-*.mp4'))
    return dict(de=inicio,a=fin,archivo='../../entregables/video-final/pantallas/'+p.name,
                color=f'setpts={(fin-inicio)/duracion:.8f}*PTS,fps=30,tpad=stop_mode=clone:stop_duration=0.25')
def toma(t):
    return next(c for c in clips if c['de']==t)

m['video']=[toma(0),toma(4.5),pantalla(1,12,18.5,6.6),
            dict(toma(21.5),de=18.5,entra=1),toma(25),
            pantalla(2,28.4,34,5.1),pantalla(3,34,49,13.4),
            toma(49),pantalla(4,51,66,13.5),toma(66),toma(69),
            pantalla(5,73,86,11.6),dict(toma(86),a=89),
            pantalla(6,89,99,10.2),pantalla(7,99,106,6.7),
            toma(106),toma(109.8),dict(de=113,a=119.8,archivo='trabajo/humo.mp4')]
m['rotulos']=[r for r in m['rotulos'] if 'aviso-llamada' in r['png']]
m['musica']=dict(archivo='insumos/USAFB-Czardas.ogg',vol=.285)
m['mezcla_v3']=True
import sys
version='v3'
if '--v4' in sys.argv:
    from cierre_v4 import preparar
    preparar(m,base)
    version='v4'
plan=base/f'montaje-{version}.json'
plan.write_text(json.dumps(m,ensure_ascii=False,indent=1),encoding='utf8')
montar.main(plan,dest/f'kupo-{version}.mp4',False)
