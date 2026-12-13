"""Mezcla el MP4 corregido sin recodificar la imagen. Solo requiere Python y FFmpeg."""
from pathlib import Path
import subprocess

base = Path(__file__).resolve().parent
destino = base.parents[1] / "entregables/video-final"
voz = destino / "kupo-sigue-el-rastro-corregido.mp4"
salida = destino / "kupo-sigue-el-rastro-con-musica.mp4"
musica = base / "insumos/USAFB-Czardas.ogg"
volumen = 0.13

filtro = (
    "[0:a]asplit=2[voz][control];"
    f"[1:a]aresample=48000,atrim=duration=119.8,volume={volumen},"
    "afade=in:d=1.4,afade=out:st=116.3:d=3.5[fondo];"
    "[fondo][control]sidechaincompress=threshold=0.028:ratio=4:attack=15:release=550[base];"
    "[voz][base]amix=inputs=2:duration=first:normalize=0,"
    "alimiter=limit=0.82:level=false:latency=true[out]"
)
if __name__ == "__main__":
    subprocess.run([
        "ffmpeg", "-v", "error", "-y", "-i", voz, "-i", musica,
        "-filter_complex", filtro, "-map", "0:v", "-map", "[out]",
        "-c:v", "copy", "-c:a", "aac", "-b:a", "192k", "-ar", "48000",
        "-t", "119.8", "-movflags", "+faststart", salida
    ], check=True)
