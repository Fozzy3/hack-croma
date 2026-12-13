"""Exporta V4 en una sola generación de H.264 por toma, con audio AAC intacto."""
from pathlib import Path
import subprocess as sp
import json, os
from montar import subtitulo
os.chdir(Path(__file__).resolve().parent)
out=Path('../../entregables/video-final')
m=json.loads(Path('montaje-v4.json').read_text(encoding='utf8'))
tmp=Path('trabajo/hq')
tmp.mkdir(parents=True,exist_ok=True)
layers=[(r['de'],r['a'],r['png']) for r in m['rotulos']]
for i,s in enumerate(m['subtitulos']):
    png=tmp/f'sub{i}.png'
    subtitulo(s['texto'],png,806 if s['de']>=113 else 985)
    layers.append((s['de'],s['a'],png))
def ff(*args):
    sp.run(['ffmpeg','-nostdin','-v','error','-y',*map(str,args)],check=True)
def count(path):
    return int(sp.check_output(['ffprobe','-v','error','-select_streams','v:0','-show_entries','stream=nb_frames','-of','csv=p=0',path]).strip().strip(b','))
parts=[]
for i,c in enumerate(m['video']):
    a,b=c['de'],c['a']
    n=round((b-a)*30)
    p=tmp/f'{i:02}.mp4'
    parts.append(p)
    print(i,c['archivo'],flush=True)
    args=['-threads',4,'-ss',c.get('entra',0),'-i',c['archivo']]
    chain='[0:v]fps=30,scale=1920:1080:flags=lanczos+accurate_rnd:out_range=tv:out_color_matrix=bt709,setsar=1'
    if c.get('color'): chain+=','+c['color']
    chain+=',format=yuv420p,setparams=range=tv:colorspace=bt709:color_primaries=bt709:color_trc=bt709[v0]'
    k=0
    for start,end,png in layers:
        if end<=a or start>=b: continue
        args+=['-i',png]
        chain+=f";[v{k}][{k+1}:v]overlay=enable='gte(t,{start-a:.4f})*lt(t,{end-a:.4f})'[v{k+1}]"
        k+=1
    ff(*args,'-filter_complex_threads',4,'-filter_complex',chain,'-map',f'[v{k}]','-an','-frames:v',n,
       '-c:v','libx264','-preset','fast','-crf',14,'-pix_fmt','yuv420p','-color_primaries','bt709',
       '-color_trc','bt709','-colorspace','bt709','-video_track_timescale',90000,p)
    assert count(p)==n,p
(tmp/'lista.txt').write_text(''.join(f"file {p.name}\n" for p in parts))
ff('-f','concat','-i',tmp/'lista.txt','-i',out/'kupo-v4.mp4','-map','0:v','-map','1:a','-c','copy','-movflags','+faststart',out/'kupo-v4-hq.mp4')
assert count(out/'kupo-v4-hq.mp4')==3594
