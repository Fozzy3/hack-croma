# KUPO · Sigue el rastro · Entrega para el siguiente agente

## V4 HQ · Entrega recomendada

Usa redes/entregables/video-final/kupo-v4-hq.mp4 con kupo-v4.srt. Conserva el audio de V4 y los 3594 cuadros. Tras reconstruir V4, ejecuta python -X utf8 calidad.py para exportar desde los originales a Full HD BT.709 con Lanczos y CRF 14. La V4 estándar pesa menos.

## V4 · Versión compacta

Usa **redes/entregables/video-final/kupo-v4.mp4** y **kupo-v4.srt**. La V4 conserva las pantallas y la mezcla de V3. El aviso de 01:06 a 01:13 dice solo «Llamada simulada». Desde 01:53 vuelve la toma 095026 del pasillo. A 01:55,70 comienza un fundido de 20 cuadros hacia el humo y la Mona Lisa. Para regenerar, sigue los pasos de V3 y sustituye el último comando por `python -X utf8 v3.py --v4`. Requiere la toma original en crudo y trabajo/humo.mp4.

## Historial de versiones


Usa la rama `video/kupo-audio-corregido`. En `redes/entregables/video-final/` están las dos versiones de 119,8 s, 1920 × 1080 y 30 fps.

- **kupo-sigue-el-rastro-con-musica.mp4** es la entrega con Czardas. La música baja al hablar y se desvanece al cierre.
- **kupo-sigue-el-rastro-corregido.mp4** es la base de voz sola. Conserva este archivo para cambiar de música. No vuelvas a mezclar el que ya tiene música.
- **kupo-sigue-el-rastro-corregido.srt** sirve para ambos. Los subtítulos también están incrustados.

## Correcciones que hay que conservar

La nota de voz 100749 contiene anuncios de escena entre frases. El montaje anterior dejaba oír «cuatro» cerca de 00:43 y «cinco» cerca de 00:49 y 00:56. El corte de 01:00 eliminaba el comienzo de «ciento setenta y ocho». Descarta la primera exportación sin sufijo y el borrador v1.

En armar.py se ajustaron las entradas y salidas de las frases 04b, 05a, 05b y 05c. La 05c ahora parte de 56,82 s del original, con 0,15 s adicionales de margen previo, y entra en 59,48 s del video. Antes partía de 57,48 s. Se ajustaron los rótulos, los subtítulos y los márgenes de 06a, 07b, 08 y 10. Cambia armar.py antes de regenerar montaje.json o perderás los cambios manuales.

Al exportar, verifica en 00:11–00:18 «1.215 contratos» y «89 %». En 00:41–01:06 deben oírse «cinco formas» y «cinco intentos detectados», sin números aislados, y luego «178 millones y medio en juego. Cero pesos girados». El rótulo equivale a $178.500.000. Se comprobó por transcripción automática la voz sola y el tramo de 00:41–01:06 con música. La mezcla musical mide −14,1 LUFS y −2,2 dB de pico real. Revisa de oído «Software libre» en 01:46, ambiguo para Whisper incluso en la toma original. Falta validar en celular y revisar sincronía labial.

## Cambiar la música en otro PC

Desde redes/editables/video-final, con Python 3 y FFmpeg en PATH, ejecuta `python mezclar.py`. Basta con los archivos de esta rama. Ajusta volumen o musica en ese script. La pista proviene de USAFB_Czardas.ogg 1.ogx de Descargas. No se usó el concierto de Tartini. Verifica los permisos de la grabación antes de publicar en redes.

## Reconstruir desde las tomas

Solo para cambiar la edición de imagen o voz. Los originales y trabajo/ quedan fuera de Git. Copia los MP4 del 13 de diciembre y Voz 261213_100749.m4a de Grabaciones del ZIP de KUPO a crudo/ sin subcarpetas. Los cinco WAV de insumos/voz completan sismo, presentación, llamada y ciudadanía. Se usaron capturas de la demo, dos WebP convertidos a PNG y conexiones-09.mp4 desde 2,73 s. La limpieza usa filtros de FFmpeg sin modelo RNNoise.

Instala Pillow y ten ffmpeg y ffprobe en PATH. Usa Python en modo UTF-8. Con el directorio de trabajo anterior, ejecuta en orden estos comandos.

    python -X utf8 armar.py
    python -X utf8 montar.py montaje.json ../../entregables/video-final/kupo-sigue-el-rastro-corregido.mp4
    python -X utf8 mezclar.py

La exportación original usó Arial Bold en Windows. En otro sistema puedes definir KUPO_FONT con la ruta de una fuente TTF compatible. Revisa el ancho de los subtítulos si cambias la fuente.

## V3 · Versión anterior

Usa **redes/entregables/video-final/kupo-v3.mp4** y **kupo-v3.srt**. Conserva los cortes de voz del commit 888d360 y la estructura de pantallas explicativas de main (3b39ece). Los siete clips provienen de video/pantallas-aplicativo (5d1de31). Se ajustó la velocidad de cada pantalla para mantener la voz original en sus tiempos. Se mantuvo el aviso de llamada simulada. Los clips de la rama de pantallas omiten el aviso general de datos ficticios. Las pruebas que se ven son de demostración.

El cierre en 01:53 adapta el shader de humo de apps/design-system/src/scripts/humo.ts a NumPy. Usa la Gioconda de la portada, con el logo, la URL y la aclaración sobre SECOP. La ganancia de Czardas sube de 0,13 a 0,285 y la compresión por voz se reduce a 2,2:1.

Para reconstruir V3 con los originales ya descritos, instala también NumPy y ejecuta en redes/editables/video-final los siguientes comandos. El último genera montaje-v3.json desde el montaje de voz corregido e integra la música directamente. Evita aplicar mezclar.py a V3, pues duplicaría la música.

    python -X utf8 armar.py
    python -X utf8 humo.py
    python -X utf8 v3.py
