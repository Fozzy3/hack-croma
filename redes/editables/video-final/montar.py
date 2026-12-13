"""Arma el video desde montaje.json.  python3 montar.py montaje.json salida.mp4 [--borrador]

montaje.json (rutas relativas a ese archivo, tiempos en segundos del video final):
{"video":      [{"de": 0, "a": 4.2, "archivo": "crudo/C01.mp4", "entra": 12.3, "zoom": 1.0, "color": "eq=brightness=0.03"}],
 "voz":        [{"en": 1.5, "archivo": "trabajo/voz/01.wav"}],
 "ambiente":   [{"en": 0, "archivo": "trabajo/amb/pasillo.wav", "vol": 0.12}],
 "rotulos":    [{"de": 13, "a": 16, "png": "../../../docs/video/rotulos/cifra-contratos.png"}],
 "subtitulos": [{"de": 1.5, "a": 4, "texto": "Hay algo curioso en las emergencias:"}],
 "musica":     {"archivo": "trabajo/musica.mp3", "vol": 0.25}}
Los clips van pegados: el «a» de uno es el «de» del siguiente. Un PNG o JPG en «archivo» queda como imagen fija.
"""
import os, json, re, subprocess, sys
from hashlib import sha1
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

FPS, W, H = 30, 1920, 1080
LETRA = os.environ.get('KUPO_FONT') or next((str(f) for f in (
    Path('C:/Windows/Fonts/arialbd.ttf'),
    Path('/System/Library/Fonts/Supplemental/Arial Bold.ttf'),
) if f.exists()), 'DejaVuSans-Bold.ttf')


def ff(*a):
    r = subprocess.run(['ffmpeg', '-nostdin', '-hide_banner', '-y', *map(str, a)], capture_output=True, text=True)
    assert r.returncode == 0, r.stderr[-2500:]
    return r.stderr


def subtitulo(texto, png, altura=985):
    """Uno o dos renglones, blanco sobre negro, abajo y centrado."""
    f = ImageFont.truetype(str(LETRA), 50); im = Image.new('RGBA', (W, H)); d = ImageDraw.Draw(im); filas = [texto]
    if d.textlength(texto, f) > 1500:
        p = texto.split(); k = min(range(1, len(p)), key=lambda k: abs(d.textlength(' '.join(p[:k]), f) - d.textlength(' '.join(p[k:]), f))); filas = [' '.join(p[:k]), ' '.join(p[k:])]
    assert max(d.textlength(x, f) for x in filas) < 1700, f'subtítulo muy largo, pártelo: {texto}'
    for i, x in enumerate(filas):
        y = altura - (len(filas) - 1 - i) * 72; w = d.textlength(x, f) / 2
        d.rectangle((960 - w - 20, y - 36, 960 + w + 20, y + 36), fill=(14, 14, 14, 215)); d.text((960, y), x, 'white', f, anchor='mm')
    im.save(png)


def main(plan, salida, borrador):
    base = plan.parent; m = json.loads(plan.read_text()); tmp = base / 'trabajo/montaje'; tmp.mkdir(parents=True, exist_ok=True)
    ruta = lambda r: (base / r).resolve(); clips = m['video']; fin = clips[-1]['a']
    for a, b in zip(clips, clips[1:]): assert abs(a['a'] - b['de']) < .001, f'hueco o cruce entre clips en {a["a"]}'
    for x in [*clips, *m.get('voz', []), *m.get('ambiente', [])]: assert ruta(x['archivo']).exists(), x['archivo']
    calidad = ['-preset', 'ultrafast', '-crf', 28] if borrador else ['-preset', 'veryfast', '-crf', 17]
    partes = []
    for c in clips:                                     # cada clip queda igual: 1920x1080, 30 fps, sin audio; se reutiliza si no cambió
        n = round(c['a'] * FPS) - round(c['de'] * FPS); p = tmp / (sha1(f'{json.dumps(c)}{borrador}{ruta(c["archivo"]).stat().st_mtime}'.encode()).hexdigest()[:12] + '.mp4'); partes.append(p)
        if p.exists() and p.stat().st_size > 1000: continue
        z = c.get('zoom', 1); foto = ruta(c['archivo']).suffix.lower() in ('.png', '.jpg', '.jpeg', '.webp')
        vf = f"scale={W * z:.0f}:{H * z:.0f}:force_original_aspect_ratio=increase:out_color_matrix=bt709:out_range=tv,crop={W}:{H},fps={FPS},setsar=1" + (',' + c['color'] if c.get('color') else '') + ',format=yuv420p,setparams=range=tv:colorspace=bt709:color_primaries=bt709:color_trc=bt709'
        ff(*(['-threads', 1, '-framerate', FPS] if foto else ['-threads', 3, '-ss', c.get('entra', 0)]), '-i', ruta(c['archivo']), '-an', '-vf', vf.replace(',fps=30', ',trim=end_frame=1,tpad=stop_mode=clone:stop_duration=12') if foto else vf, '-frames:v', n, '-c:v', 'libx264', '-bf', 0, *calidad, p)
        hay = int(subprocess.run(['ffprobe', '-v', 'error', '-select_streams', 'v', '-count_packets', '-show_entries', 'stream=nb_read_packets', '-of', 'csv=p=0', p], capture_output=True, text=True).stdout.strip().strip(','))
        if hay != n: p.unlink(); raise SystemExit(f'{c["archivo"]}: desde {c.get("entra", 0)} s solo hay {hay} cuadros y se piden {n}')
    (tmp / 'lista.txt').write_text(''.join(f"file '{p.resolve()}'\n" for p in partes))
    capas = [(r['de'], r['a'], ruta(r['png'])) for r in m.get('rotulos', [])]
    for k, s in enumerate(m.get('subtitulos', [])): subtitulo(s['texto'], p := tmp / f'sub{k:03}.png', 806 if m.get('mezcla_v3') and s['de'] >= 113 else 985); capas.append((s['de'], s['a'], p))
    ent, filtro, v = ['-f', 'concat', '-safe', 0, '-i', tmp / 'lista.txt'], [f'[0:v]setpts=N/{FPS}/TB[base]'], 'base'    # por número de cuadro: las uniones no desfasan la voz
    for k, (a, b, png) in enumerate(capas, 1):      # cada PNG se lee una vez: el instante lo fija «enable»
        ent += ['-i', png]; filtro.append(f"[{k}:v]scale={W}:{H}[c{k}];[{v}][c{k}]overlay=enable='between(t,{a},{b - .001})'[v{k}]"); v = f'v{k}'
    ff(*ent, '-filter_complex_threads', 4, '-filter_complex', ';'.join(filtro), '-map', f'[{v}]', '-r', FPS, '-frames:v', round(fin * FPS), '-c:v', 'libx264', *calidad, '-pix_fmt', 'yuv420p', tmp / 'imagen.mp4')

    ent, filtro, pistas = [], [], {'voz': [], 'ambiente': []}; i = 0
    for tipo in pistas:
        for x in m.get(tipo, []):
            ent += ['-i', ruta(x['archivo'])]; ms = round(x['en'] * 1000); filtro.append(f"[{i}:a]aresample=48000,aformat=channel_layouts=stereo,volume={x.get('vol', 1)},adelay={ms}|{ms}[a{i}]"); pistas[tipo].append(f'[a{i}]'); i += 1
    for tipo, p in pistas.items(): filtro.append((''.join(p) + f'amix=inputs={len(p)}:normalize=0:duration=longest,' if p else 'anullsrc=r=48000:cl=stereo,') + f'apad,atrim=0:{fin}[{tipo}]')
    if 'musica' in m:                                   # la música baja sola cuando alguien habla
        ent += ['-stream_loop', -1, '-i', ruta(m['musica']['archivo'])]
        filtro += ['[voz]asplit[voz1][llave]', f"[{i}:a]aresample=48000,aformat=channel_layouts=stereo,volume={m['musica']['vol']},atrim=0:{fin},afade=t=in:d=2,afade=t=out:st={fin - 2.5}:d=2.5[mu]",
                   '[mu][llave]sidechaincompress=threshold=0.02:ratio=8:attack=20:release=500[mus]', '[voz1][ambiente][mus]amix=inputs=3:normalize=0[mez]']
    else: filtro.append('[voz][ambiente]amix=inputs=2:normalize=0[mez]')
    if m.get('mezcla_v3'):
        filtro = [f.replace('threshold=0.02:ratio=8', 'threshold=0.05:ratio=2.2').replace('afade=t=in:d=2,', 'afade=t=in:d=0.55,') for f in filtro]
    ff(*ent, '-filter_complex', ';'.join(filtro), '-map', '[mez]', '-t', fin, tmp / 'mezcla.wav')
    n = json.loads(re.findall(r'\{[^{}]+\}', ff('-i', tmp / 'mezcla.wav', '-af', 'loudnorm=I=-14:TP=-1.5:LRA=11:print_format=json', '-f', 'null', '-'))[-1])
    norma = f"loudnorm=I=-14:TP=-1.5:LRA=11:measured_I={n['input_i']}:measured_TP={n['input_tp']}:measured_LRA={n['input_lra']}:measured_thresh={n['input_thresh']}:offset={n['target_offset']}:linear=true" if n['input_i'] != '-inf' else 'anull'    # sin voz ni sonido no hay qué nivelar
    ff('-i', tmp / 'imagen.mp4', '-i', tmp / 'mezcla.wav', '-map', '0:v', '-map', '1:a', '-c:v', 'copy', '-af', norma, '-ar', 48000, '-c:a', 'aac', '-b:a', '192k', '-t', fin, '-map_metadata', -1, '-movflags', '+faststart', salida)
    t = lambda s: f'{int(s) // 3600:02}:{int(s) // 60 % 60:02}:{int(s) % 60:02},{round(s % 1 * 1000):03}'
    salida.with_suffix('.srt').write_text('\n'.join(f"{k}\n{t(s['de'])} --> {t(s['a'])}\n{s['texto']}\n" for k, s in enumerate(m.get('subtitulos', []), 1)))
    print(salida, f'{fin} s')


if __name__ == '__main__':
    main(Path(sys.argv[1]).resolve(), Path(sys.argv[2]).resolve(), '--borrador' in sys.argv)
