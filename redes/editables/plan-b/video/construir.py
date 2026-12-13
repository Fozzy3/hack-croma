#!/usr/bin/env python3
"""Arma las composiciones HyperFrames del video plan B a partir de escenas.json.

    python3 video/construir.py --todas          # index.html (sin voz), con-voz.html y vertical.html
    python3 video/construir.py --variante con-voz

- sin voz:  duraciones de escenas.json ("dur" de cada línea).
- con voz:  cada línea dura lo que dura su WAV (voz/wav/NNN.wav) más una pausa. Escribe además
            voz/tiempos-con-voz.json, que usa scripts/mezclar-voz.sh para poner cada frase en su segundo.
- vertical: 1080 × 1920, solo las líneas sin "v": false, con las duraciones sin voz por "escala_vertical".

También escribe los .srt de cada variante en video/kupo-plan-b/subtitulos/.
Solo biblioteca estándar (más ffprobe para medir los WAV).
"""
from __future__ import annotations

import argparse
import html
import json
import re
import subprocess
from pathlib import Path

AQUI = Path(__file__).resolve().parent
PROYECTO = AQUI / "kupo-plan-b"
VOZ = AQUI.parent / "voz"
PAUSA = 0.4      # silencio después de cada frase, con voz
ENTRADA = 0.25   # la frase arranca un poco después de que cambia la imagen
FPS = 30


def medir(wav: Path) -> float:
    out = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", str(wav)],
                         capture_output=True, text=True, check=True)
    return float(out.stdout.strip())


def trozos(texto: str, maximo: int = 4) -> list[str]:
    """Parte un texto en subtítulos de 3 o 4 palabras, cortando de preferencia en signos de puntuación."""
    palabras = texto.split()
    grupos, actual = [], []
    for i, p in enumerate(palabras):
        actual.append(p)
        quedan = len(palabras) - i - 1
        fin_frase = bool(re.search(r"[.,:;?!]$", p))
        if (len(actual) >= maximo or (fin_frase and len(actual) >= 2)) and quedan != 1:
            grupos.append(" ".join(actual))
            actual = []
    if actual:
        if len(actual) == 1 and grupos:
            grupos[-1] += " " + actual[0]
        else:
            grupos.append(" ".join(actual))
    return grupos


def srt_t(t: float) -> str:
    ms = int(round(t * 1000))
    h, ms = divmod(ms, 3600000)
    m, ms = divmod(ms, 60000)
    s, ms = divmod(ms, 1000)
    return f"{h:02d}:{m:02d}:{s:02d},{ms:03d}"


def r(x: float) -> float:
    """Redondea al cuadro más cercano."""
    return round(round(x * FPS) / FPS, 3)


def planear(cfg: dict, variante: str) -> tuple[list[dict], float]:
    """Devuelve escenas con inicio y duración de cada línea, y la duración total."""
    vertical = variante == "vertical"
    escala = cfg.get("escala_vertical", 1.0) if vertical else 1.0
    t = 0.0
    escenas = []
    for esc in cfg["escenas"]:
        lineas = []
        for i, ln in enumerate(esc["lineas"]):
            if vertical and ln.get("v", True) is False:
                continue
            if variante == "con-voz":
                wav = VOZ / "wav" / f"{ln['voz']:03d}.wav"
                habla = medir(wav)
                dur = ENTRADA + habla + PAUSA
                voz = {"wav": wav.name, "inicio": r(t + ENTRADA), "dur": round(habla, 3)}
            else:
                dur = ln["dur"] * escala
                voz = None
            lineas.append({**ln, "i": i, "inicio": r(t), "dur": r(dur), "voz_t": voz})
            t += dur
        if not lineas:
            continue
        e = {**esc, "lineas": lineas, "inicio": lineas[0]["inicio"]}
        e["dur"] = r(t - e["inicio"])
        escenas.append(e)
    total = r(t + cfg.get("cola", 3.0))
    escenas[-1]["dur"] = r(total - escenas[-1]["inicio"])
    return escenas, total


# ------------------------------------------------------------------ geometría de las tomas
def caja(region, vw, vh):
    x, y, w, h = region
    s = min(vw / w, vh / h)
    return {"x": round(vw / 2 - (x + w / 2) * s, 1), "y": round(vh / 2 - (y + h / 2) * s, 1), "scale": round(s, 4)}


CSS = """
:root {{
  --tinta: {tinta}; --papel: {papel}; --cinabrio: {cinabrio}; --ultramar: {ultramar}; --ocre: {ocre};
  --sans: "IBM Plex Sans", sans-serif; --serif: "IBM Plex Serif", serif; --mono: "JetBrains Mono", monospace;
}}
@font-face {{ font-family: "IBM Plex Sans"; src: url("assets/fonts/ibm-plex-sans-400.woff2") format("woff2"); font-weight: 400; }}
@font-face {{ font-family: "IBM Plex Sans"; src: url("assets/fonts/ibm-plex-sans-600.woff2") format("woff2"); font-weight: 600; }}
@font-face {{ font-family: "IBM Plex Serif"; src: url("assets/fonts/ibm-plex-serif-400-italic.woff2") format("woff2"); font-style: italic; font-weight: 400; }}
@font-face {{ font-family: "JetBrains Mono"; src: url("assets/fonts/jetbrains-mono-latin-400-normal.woff2") format("woff2"); font-weight: 400; }}
* {{ box-sizing: border-box; margin: 0; padding: 0; }}
html, body, #root {{ width: {W}px; height: {H}px; overflow: hidden; background: var(--tinta); }}
#root {{ position: relative; isolation: isolate; font: 400 40px/1.2 var(--sans); color: var(--papel); }}
.clip {{ position: absolute; inset: 0; }}
.fondo {{ position: absolute; inset: 0; background: var(--tinta); }}
.grid {{ position: absolute; inset: 0; pointer-events: none; opacity: .07;
  background-image: linear-gradient(90deg, var(--papel) 1px, transparent 1px), linear-gradient(var(--papel) 1px, transparent 1px);
  background-size: 96px 96px; background-position: 32px 16px; }}
video.clip {{ object-fit: cover; width: 100%; height: 100%; z-index: 0; }}
.escena {{ z-index: 2; }}
.velo {{ position: absolute; inset: 0; background: linear-gradient(180deg, rgba(14,14,14,.55), rgba(14,14,14,.82)); }}
.capitulo {{ position: absolute; left: {padx}px; top: {cap_top}px; font: 400 {cap_fs}px/1 var(--mono); color: var(--ocre); letter-spacing: .02em; }}
.avisos {{ position: absolute; right: {padx}px; top: {aviso_top}px; display: flex; flex-direction: column; align-items: flex-end; gap: 12px; z-index: 5; }}
.aviso {{ font: 400 {aviso_fs}px/1 var(--mono); padding: 10px 16px; background: var(--papel); color: var(--tinta); border-left: 8px solid var(--cinabrio); white-space: nowrap; }}
.aviso.oscuro {{ background: var(--tinta); color: var(--papel); border-left-color: var(--ocre); }}
.ventana {{ position: absolute; left: {vx}px; top: {vy}px; width: {vw}px; height: {vh_total}px; background: var(--papel); border-radius: 10px; overflow: hidden; box-shadow: 0 30px 80px rgba(0,0,0,.5); }}
.barra {{ height: 44px; background: #E6E6E1; display: flex; align-items: center; gap: 10px; padding: 0 18px; color: #555; font: 400 22px/1 var(--mono); }}
.barra i {{ width: 13px; height: 13px; border-radius: 50%; background: #C9C9C3; }}
.barra span {{ margin-left: 16px; }}
.vista {{ position: absolute; left: 0; top: 44px; width: {vw}px; height: {vh}px; overflow: hidden; background: var(--papel); }}
.toma {{ position: absolute; inset: 0; opacity: 0; background: var(--papel); }}
.capa {{ position: absolute; left: 0; top: 0; width: 2880px; height: 2500px; transform-origin: 0 0; }}
.capa img {{ position: absolute; left: 0; top: 0; width: 2880px; height: 2500px; }}
.marca {{ position: absolute; border: 10px solid var(--cinabrio); border-radius: 8px; opacity: 0; }}
.tel {{ background: var(--tinta); }}
.telefono {{ position: absolute; left: {tel_x}px; top: {tel_y}px; width: {tel_w}px; height: {tel_h}px; border: 14px solid #1d1d1b; border-radius: 46px; overflow: hidden; background: var(--papel); box-shadow: 0 0 0 2px #3a3a37; }}
.telefono img {{ width: 100%; height: 100%; object-fit: cover; }}
.burbujas {{ position: absolute; left: {bx}px; top: {by}px; width: {bw}px; display: flex; flex-direction: column; gap: 28px; }}
.burbuja {{ max-width: 100%; padding: 22px 30px 26px; background: var(--papel); color: var(--tinta); border-radius: 6px; font: 400 {bub_fs}px/1.25 var(--sans); opacity: 0; }}
.burbuja b {{ display: block; font: 400 {bub_q}px/1 var(--mono); color: var(--ultramar); margin-bottom: 12px; }}
.burbuja.respuesta {{ background: var(--ocre); align-self: flex-end; font: italic 400 {bub_r}px/1.15 var(--serif); }}
.burbuja.respuesta b {{ color: var(--tinta); font-style: normal; }}
.centro {{ position: absolute; left: {padx}px; right: {padx}px; top: {centro_top}px; text-align: center; }}
.grande {{ font: 600 {grande_fs}px/0.95 var(--sans); letter-spacing: -.05em; color: var(--papel); }}
.grande.rojo {{ color: var(--ocre); }}
.bajo {{ margin-top: 18px; font: italic 400 {bajo_fs}px/1.1 var(--serif); color: var(--papel); }}
.cifra {{ position: absolute; inset: 0; opacity: 0; }}
.titular {{ font: 600 {tit_fs}px/1.05 var(--sans); letter-spacing: -.04em; text-wrap: balance; }}
.titular em {{ font: italic 400 1.04em/1 var(--serif); color: var(--ocre); }}
.marcakupo {{ display: inline-flex; align-items: center; gap: 26px; font: 600 {marca_fs}px/1 var(--sans); letter-spacing: -.05em; }}
.marcakupo svg {{ width: {iso}px; height: {iso}px; color: var(--ocre); }}
.papel {{ background: var(--papel); color: var(--tinta); }}
.papel .capitulo {{ color: var(--cinabrio); }}
.filas {{ position: absolute; left: {padx}px; right: {padx}px; top: {filas_top}px; }}
.fila {{ display: grid; grid-template-columns: {fila_cols}; align-items: baseline; gap: 30px; padding: {fila_pad}px 0; border-top: 3px solid var(--tinta); opacity: 0; }}
.fila b {{ font: 400 {fila_k}px/1 var(--mono); color: var(--cinabrio); text-transform: uppercase; letter-spacing: .04em; }}
.fila span {{ font: 600 {fila_fs}px/1.1 var(--sans); letter-spacing: -.03em; }}
.ch {{ position: absolute; right: {padx}px; top: {ch_top}px; display: flex; align-items: center; gap: 22px; font: 400 {ch_fs}px/1 var(--mono); color: #555; opacity: 0; }}
.ch img {{ height: {ch_h}px; width: auto; }}
.firma {{ margin-top: 40px; font: 400 {firma_fs}px/1.4 var(--mono); color: var(--papel); opacity: .85; }}
.url {{ margin-top: 26px; font: 600 {url_fs}px/1 var(--sans); color: var(--ocre); letter-spacing: -.02em; }}
#subtitulos {{ z-index: 10; pointer-events: none; }}
.sub {{ position: absolute; left: {sub_l}px; right: {sub_l}px; top: {sub_top}px; text-align: center; opacity: 0; }}
.sub span {{ display: inline; font: 600 {sub_fs}px/1.22 var(--sans); letter-spacing: -.02em; color: var(--papel); background: rgba(14,14,14,.88);
  padding: 4px 22px 10px; box-decoration-break: clone; -webkit-box-decoration-break: clone; }}
"""

FORMATOS = {
    "horizontal": dict(W=1920, H=1080, padx=120, cap_top=34, cap_fs=28, aviso_top=24, aviso_fs=24,
                       vx=160, vy=88, vw=1600, vh=700, tel_x=220, tel_y=20, tel_h=660, bx=700, by=120, bw=820,
                       bub_fs=40, bub_q=24, bub_r=58, centro_top=250, grande_fs=300, bajo_fs=72, tit_fs=96,
                       marca_fs=150, iso=150, filas_top=150, fila_cols='300px 1fr', fila_pad=34, fila_k=30, fila_fs=58,
                       ch_top=28, ch_fs=24, ch_h=72, firma_fs=30, url_fs=72,
                       sub_l=160, sub_top=884, sub_fs=64),
    "vertical": dict(W=1080, H=1920, padx=96, cap_top=246, cap_fs=30, aviso_top=292, aviso_fs=26,
                     vx=60, vy=400, vw=960, vh=680, tel_x=30, tel_y=20, tel_h=640, bx=420, by=50, bw=510,
                     bub_fs=34, bub_q=22, bub_r=46, centro_top=520, grande_fs=260, bajo_fs=64, tit_fs=84,
                     marca_fs=140, iso=140, filas_top=380, fila_cols='1fr', fila_pad=26, fila_k=28, fila_fs=56,
                     ch_top=1010, ch_fs=24, ch_h=72, firma_fs=28, url_fs=68,
                     sub_l=110, sub_top=1140, sub_fs=58),
}

ISOTIPO = ('<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6">'
           '<path d="M4 21V11a8 8 0 0 1 16 0v10"/><path d="M8 21v-6M12 21v-9M16 21v-4"/></svg>')


def construir(cfg: dict, variante: str) -> tuple[str, list[dict], float]:
    f = dict(FORMATOS["vertical" if variante == "vertical" else "horizontal"])
    vertical = variante == "vertical"
    f["vh_total"] = f["vh"] + 44
    f["tel_w"] = round(f["tel_h"] * 840 / 1494)
    css = CSS.format(**cfg["colores"], **f)
    escenas, total = planear(cfg, variante)
    E = html.escape
    partes, medios, tl, subs = [], [], [], []
    VW, VH = f["vw"], f["vh"]

    def aviso_html(textos):
        return '<div class="avisos">' + "".join(f'<p class="aviso">{E(t)}</p>' for t in textos) + "</div>"

    for e in escenas:
        t0, d = e["inicio"], e["dur"]
        sid = e["id"]
        if "clip" in e:
            medios.append(f'<video id="v-{sid}" class="clip" src="{e["clip"]["src"]}" muted playsinline '
                          f'data-start="{t0}" data-duration="{d}" data-media-start="{e["clip"]["desde"]}" '
                          f'data-track-index="0"></video>')
        clase = "escena clip" + (" papel" if e["tipo"] == "lista" else "")
        cuerpo = []
        if "clip" in e:
            cuerpo.append('<div class="velo"></div>')
        elif e["tipo"] != "lista":
            cuerpo.append('<div class="fondo"></div><div class="grid"></div>')
        if e.get("capitulo"):
            cuerpo.append(f'<p class="capitulo">{E(e["capitulo"])}</p>')
        avisos = []
        if e["tipo"] == "pantalla":
            avisos.append("Empresas y datos ficticios")
        if e.get("aviso"):
            avisos.append(e["aviso"])

        if e["tipo"] == "cifras":
            for k, ln in enumerate(e["lineas"]):
                cid = f"{sid}-c{k}"
                cuerpo.append(f'<div id="{cid}" class="cifra"><div class="centro">'
                              f'<p class="grande{" rojo" if k else ""}">{E(ln["grande"])}</p>'
                              f'<p class="bajo">{E(ln["bajo"])}</p></div></div>')
                tl.append(f'tl.fromTo("#{cid}", {{opacity: 0}}, {{opacity: 1, duration: .35}}, {ln["inicio"]});')
                tl.append(f'tl.fromTo("#{cid} .grande", {{y: 40, scale: .96}}, {{y: 0, scale: 1, duration: .8, ease: "power3.out"}}, {ln["inicio"]});')
                if k + 1 < len(e["lineas"]):
                    tl.append(f'tl.to("#{cid}", {{opacity: 0, duration: .25}}, {r(ln["inicio"] + ln["dur"] - .25)});')
        elif e["tipo"] == "titulo":
            ln = e["lineas"][0]
            cuerpo.append(f'<div class="centro" style="top:{360 if not vertical else 560}px"><p id="{sid}-t" class="titular">{ln["html"]}</p></div>')
            tl.append(f'tl.fromTo("#{sid}-t", {{opacity: 0, y: 30}}, {{opacity: 1, y: 0, duration: .6, ease: "power3.out"}}, {r(t0 + .1)});')
        elif e["tipo"] == "marca":
            ln = e["lineas"][0]
            cuerpo.append(f'<div class="centro" style="top:{300 if not vertical else 520}px"><p id="{sid}-m" class="marcakupo">{ISOTIPO}KUPO</p>'
                          f'<p id="{sid}-t" class="titular" style="margin-top:48px">{ln["html"]}</p></div>')
            tl.append(f'tl.fromTo("#{sid}-m", {{opacity: 0, scale: .9}}, {{opacity: 1, scale: 1, duration: .5, ease: "back.out(1.6)"}}, {r(t0 + .1)});')
            tl.append(f'tl.fromTo("#{sid}-t", {{opacity: 0, y: 24}}, {{opacity: 1, y: 0, duration: .5, ease: "power3.out"}}, {r(t0 + .6)});')
        elif e["tipo"] == "lista":
            filas = []
            for k, ln in enumerate(e["lineas"]):
                filas.append(f'<div id="{sid}-f{k}" class="fila"><b>{E(ln["fila"][0])}</b><span>{E(ln["fila"][1])}</span></div>')
                tl.append(f'tl.fromTo("#{sid}-f{k}", {{opacity: 0, x: -30}}, {{opacity: 1, x: 0, duration: .45, ease: "power3.out"}}, {r(ln["inicio"] + .1)});')
            cuerpo.append('<div class="filas">' + "".join(filas) + "</div>")
            cuerpo.append(f'<p id="{sid}-ch" class="ch">Análisis de contratos en <img src="assets/logos/clickhouse-logo-black.svg" alt="ClickHouse"></p>')
            tl.append(f'tl.fromTo("#{sid}-ch", {{opacity: 0}}, {{opacity: 1, duration: .4}}, {r(t0 + .6)});')
        elif e["tipo"] == "cierre":
            l0 = e["lineas"][0]
            cuerpo.append(f'<div id="{sid}-a" class="centro" style="top:{380 if not vertical else 620}px"><p class="titular">Complementa a SECOP,<br><em>no lo reemplaza.</em></p></div>')
            if len(e["lineas"]) > 1:
                l1 = e["lineas"][1]
                tl.append(f'tl.fromTo("#{sid}-a", {{opacity: 0}}, {{opacity: 1, duration: .4}}, {r(l0["inicio"] + .05)});')
                tl.append(f'tl.to("#{sid}-a", {{opacity: 0, duration: .3}}, {r(l1["inicio"] - .3)});')
                inicio_firma = l1["inicio"]
            else:
                inicio_firma = l0["inicio"]
                cuerpo[-1] = ""
            cuerpo.append(f'<div id="{sid}-b" class="centro" style="top:{200 if not vertical else 470}px;opacity:0">'
                          f'<p class="marcakupo">{ISOTIPO}KUPO</p>'
                          f'<p class="titular" style="margin-top:36px">Valida antes, <em>no después.</em></p>'
                          f'<p class="url">kupo.lumak.co</p>'
                          f'<p class="firma">Juan Felipe Rodríguez Galindo · Carlos Mora<br>GovTech Hackathon 2026<br>Reto Reconstrucción · PNUD · SIGOB</p></div>')
            tl.append(f'tl.fromTo("#{sid}-b", {{opacity: 0, y: 20}}, {{opacity: 1, y: 0, duration: .5, ease: "power3.out"}}, {r(inicio_firma + .05)});')
            avisos.append("Complementa a SECOP, no lo reemplaza")
        elif e["tipo"] == "pantalla":
            tomas_html = []
            tomas = e["tomas"]
            lineas_por_i = {ln["i"]: ln for ln in e["lineas"]}
            tomas = [tm for tm in tomas if tm["linea"] in lineas_por_i]
            inicios = []
            for tm in tomas:
                ln = lineas_por_i[tm["linea"]]
                inicios.append(r(ln["inicio"] + tm["en"] * ln["dur"]))
            for k, tm in enumerate(tomas):
                ti = inicios[k]
                tf = inicios[k + 1] if k + 1 < len(tomas) else r(t0 + d)
                tid = f"{sid}-t{k}"
                if tm.get("tel"):
                    burb = []
                    ln = lineas_por_i[tm["linea"]]
                    for j, b in enumerate(tm.get("burbujas", [])):
                        bid = f"{tid}-b{j}"
                        cls = "burbuja respuesta" if b.get("respuesta") else "burbuja"
                        burb.append(f'<p id="{bid}" class="{cls}"><b>{E(b["quien"])}</b>{E(b["texto"])}</p>')
                        tb = r(ti + b["en"] * ln["dur"] + .2)
                        tl.append(f'tl.fromTo("#{bid}", {{opacity: 0, y: 16}}, {{opacity: 1, y: 0, duration: .35, ease: "power3.out"}}, {tb});')
                    tomas_html.append(f'<div id="{tid}" class="toma tel"><div class="grid"></div>'
                                      f'<div class="telefono"><img src="assets/pantallas/{tm["img"]}.webp" alt=""></div>'
                                      f'<div class="burbujas">{"".join(burb)}</div></div>')
                else:
                    foco = tm.get("foco_v", tm["foco"]) if vertical else tm["foco"]
                    a, b = caja(tm["inicio"], VW, VH), caja(foco, VW, VH)
                    marca = ""
                    if tm.get("marca"):
                        mx, my, mw, mh = tm["marca"]
                        marca = f'<div id="{tid}-m" class="marca" style="left:{mx-14}px;top:{my-14}px;width:{mw+28}px;height:{mh+28}px"></div>'
                    tomas_html.append(f'<div id="{tid}" class="toma"><div id="{tid}-c" class="capa">'
                                      f'<img src="assets/pantallas/{tm["img"]}.webp" alt="">{marca}</div></div>')
                    mov = max(.6, min(1.6, (tf - ti) * .55))
                    tl.append(f'tl.fromTo("#{tid}-c", {{x: {a["x"]}, y: {a["y"]}, scale: {a["scale"]}}}, '
                              f'{{x: {b["x"]}, y: {b["y"]}, scale: {b["scale"]}, duration: {mov:.2f}, ease: "power2.inOut"}}, {r(ti + .1)});')
                    if marca:
                        tl.append(f'tl.fromTo("#{tid}-m", {{opacity: 0}}, {{opacity: 1, duration: .25}}, {r(ti + .1 + mov)});')
                tl.append(f'tl.fromTo("#{tid}", {{opacity: 0}}, {{opacity: 1, duration: .25}}, {ti});')
            cuerpo.append(f'<div class="ventana"><div class="barra"><i></i><i></i><i></i><span>kupo.lumak.co</span></div>'
                          f'<div class="vista">{"".join(tomas_html)}</div></div>')
        if avisos:
            cuerpo.append(aviso_html(avisos))
        partes.append(f'<section id="{sid}" class="{clase}" data-start="{t0}" data-duration="{d}" '
                      f'data-track-index="1" data-track-kind="graphics">{"".join(cuerpo)}</section>')

        # subtítulos: trozos de 3 o 4 palabras, repartidos según su largo dentro de la línea
        for ln in e["lineas"]:
            grupos = trozos(ln["texto"])
            if ln.get("voz_t"):
                ini, util = ln["voz_t"]["inicio"], ln["voz_t"]["dur"] + .2
            else:
                ini, util = ln["inicio"] + .15, ln["dur"] - .3
            total_c = sum(len(g) for g in grupos)
            t = ini
            for g in grupos:
                dg = util * len(g) / total_c
                subs.append({"texto": g, "ini": r(t), "fin": r(t + dg), "linea": ln["texto"]})
                t += dg

    sub_html = []
    for k, s in enumerate(subs):
        sub_html.append(f'<p id="s{k}" class="sub"><span>{E(s["texto"])}</span></p>')
        tl.append(f'tl.fromTo("#s{k}", {{opacity: 0}}, {{opacity: 1, duration: .08}}, {s["ini"]});')
        tl.append(f'tl.to("#s{k}", {{opacity: 0, duration: .06}}, {r(max(s["ini"] + .1, s["fin"] - .06))});')

    W, H = f["W"], f["H"]
    titulo = {"index": "KUPO plan B · sin voz", "con-voz": "KUPO plan B · con voz", "vertical": "KUPO plan B · vertical"}[
        "index" if variante == "sin-voz" else variante]
    doc = f"""<!doctype html>
<!-- Generado por video/construir.py desde video/escenas.json ({variante}). No se edita a mano: cambia escenas.json y vuelve a correr. -->
<html lang="es-CO" data-resolution="{'portrait' if vertical else 'landscape'}">
  <head>
    <meta charset="utf-8">
    <meta name="viewport" content="width={W}, height={H}">
    <title>{titulo}</title>
    <script src="assets/gsap.min.js"></script>
    <style>{css}</style>
  </head>
  <body>
    <main id="root" class="clip" data-composition-id="kupo-plan-b" data-start="0" data-duration="{total}" data-width="{W}" data-height="{H}" data-fps="{FPS}">
      {chr(10).join(medios)}
      {chr(10).join(partes)}
      <section id="subtitulos" class="clip" data-start="0" data-duration="{total}" data-track-index="2" data-track-kind="captions">
        {chr(10).join(sub_html)}
      </section>
    </main>
    <script>
      const tl = gsap.timeline({{ paused: true }});
      {chr(10).join("      " + x for x in tl).strip()}
      tl.set({{}}, {{}}, {total});
      window.__timelines = window.__timelines || {{}};
      window.__timelines["kupo-plan-b"] = tl;
      tl.seek(0);
    </script>
  </body>
</html>
"""
    return doc, escenas, total, subs


def escribir_srt(escenas, ruta: Path):
    filas = []
    for e in escenas:
        for ln in e["lineas"]:
            if ln.get("voz_t"):
                a, b = ln["voz_t"]["inicio"], ln["voz_t"]["inicio"] + ln["voz_t"]["dur"] + .2
            else:
                a, b = ln["inicio"] + .15, ln["inicio"] + ln["dur"] - .15
            filas.append((a, b, ln["texto"]))
    ruta.write_text("".join(f"{i}\n{srt_t(a)} --> {srt_t(b)}\n{t}\n\n" for i, (a, b, t) in enumerate(filas, 1)), encoding="utf-8")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--variante", choices=("sin-voz", "con-voz", "vertical"))
    ap.add_argument("--todas", action="store_true")
    a = ap.parse_args()
    cfg = json.loads((AQUI / "escenas.json").read_text(encoding="utf-8"))
    variantes = ["sin-voz", "con-voz", "vertical"] if a.todas else [a.variante or "sin-voz"]
    (PROYECTO / "subtitulos").mkdir(exist_ok=True)
    for v in variantes:
        if v == "con-voz" and not (VOZ / "wav" / "001.wav").exists():
            print("con-voz: faltan los WAV en voz/wav; corre scripts/generar-voz.sh. Se omite.")
            continue
        doc, escenas, total, subs = construir(cfg, v)
        nombre = {"sin-voz": "index.html", "con-voz": "con-voz.html", "vertical": "vertical.html"}[v]
        (PROYECTO / nombre).write_text(doc, encoding="utf-8")
        escribir_srt(escenas, PROYECTO / "subtitulos" / f"{v}.srt")
        if v == "con-voz":
            tiempos = [{"wav": ln["voz_t"]["wav"], "inicio": ln["voz_t"]["inicio"], "dur": ln["voz_t"]["dur"]}
                       for e in escenas for ln in e["lineas"]]
            (VOZ / "tiempos-con-voz.json").write_text(json.dumps({"duracion": total, "frases": tiempos}, indent=2), encoding="utf-8")
        print(f"{v}: {nombre}, {total:.2f} s, {len(subs)} subtítulos, {len(escenas)} escenas")


if __name__ == "__main__":
    main()
