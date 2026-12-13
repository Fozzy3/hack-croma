"""Fondo musical propio, sin licencias: arpegio en re menor con colchón suave. python3 musica.py -> trabajo/musica.mp3"""
import subprocess
import numpy as np

R, BPM, DURA = 48000, 92, 112
rng = np.random.default_rng(7); paso = 60 / BPM / 2; pista = np.zeros((int(DURA * R) + R * 4, 2))
nota = lambda m: 440 * 2 ** ((m - 69) / 12)
ACORDES = [(50, 57, 62, 65), (46, 53, 58, 62), (53, 57, 60, 65), (48, 55, 60, 64)]    # Dm, Bb, F, C


def suma(t, onda, vol, lado=0.):
    i = int(t * R); onda = onda[:len(pista) - i]; pista[i:i + len(onda), 0] += onda * vol * (1 - lado); pista[i:i + len(onda), 1] += onda * vol * (1 + lado)


def toque(m, d=1.6):
    """Madera suave: fundamental, dos armónicos que se apagan antes y un golpe corto."""
    t = np.arange(int(d * R)) / R; f = nota(m)
    return (np.sin(2 * np.pi * f * t) * np.exp(-3.2 * t) + .32 * np.sin(2 * np.pi * f * 3.93 * t) * np.exp(-11 * t) + .12 * np.sin(2 * np.pi * f * 2 * t) * np.exp(-6 * t)) * np.minimum(1, t / .004)


compas = paso * 8
for c in range(int(DURA / compas) + 1):
    a = ACORDES[c % 4]; t0 = c * compas; t = np.arange(int((compas + 1.2) * R)) / R
    env = np.minimum(1, t / .9) * np.clip((compas + 1.2 - t) / 1.2, 0, 1)
    for k, m in enumerate(a): suma(t0, sum(np.sin(2 * np.pi * nota(m) * (1 + x) * t + k) for x in (-.0015, .0015)) * env, .035, (-.4, .4, -.2, .2)[k])
    suma(t0, np.sin(2 * np.pi * nota(a[0] - 12) * t) * env, .11)
    if 1 <= c:
        for k, g in enumerate((0, 2, 3, 2, 1, 3, 2, 3)):
            if c % 8 == 7 and k > 4: continue
            suma(t0 + k * paso, toque(a[g] + 12), .13 * rng.uniform(.8, 1) * (1.15 if k % 4 == 0 else .85), (-.35, .35)[k % 2])
eco = np.zeros_like(pista)
for d, g in ((.29, .3), (.43, .22), (.67, .15), (.97, .09)): n = int(d * R); eco[n:] += pista[:-n, ::-1] * g
mez = pista + eco; mez /= np.abs(mez).max() / .7
t = np.arange(len(mez)) / R; mez *= np.interp(t, [0, 58, 59.3, 71, 73.5], [1, 1, 0, 0, 1])[:, None]    # silencio: la llamada y la contradicción
subprocess.run(['ffmpeg', '-nostdin', '-v', 'error', '-y', '-f', 'f32le', '-ar', str(R), '-ac', '2', '-i', '-', '-af', 'lowpass=f=6500,loudnorm=I=-20:TP=-2', '-ar', '48000', '-b:a', '192k', 'trabajo/musica.mp3'], input=mez[:DURA * R].astype('<f4').tobytes(), check=True)
