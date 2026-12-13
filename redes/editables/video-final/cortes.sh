# Saca de crudo/ (8K) solo los segundos que usa el montaje, a 1080p.  nombre toma desde dura
while read n t d l; do [ -s trabajo/corte/$n.mp4 ] || { ffmpeg -nostdin -v error -y -skip_loop_filter nokey -ss $d -i crudo/20261213_$t.mp4 -t $l -vf scale=1920:1080:flags=bilinear -c:v libx264 -preset veryfast -crf 15 -pix_fmt yuv420p -c:a aac trabajo/corte/tmp.mp4 && mv trabajo/corte/tmp.mp4 trabajo/corte/$n.mp4 && echo $n $(date +%T); }; done <<'L'
puerta 094618 0.3 4.6
arcos 095434 3.8 3.4
cuadro 095910 1.0 5.0
telefono 100520 0 2.8
contesta 100520 9.0 3.2
banca 095526 0 3.3
camara 094818 2.8 4.3
portatil 100411 1.8 2.6
escaleras 095749 1.0 6.9
pasillo 095026 4.4 7.2
L
