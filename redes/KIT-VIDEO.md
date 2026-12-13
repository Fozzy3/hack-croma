# Kit del video final

Todo lo que hace falta para armar el video de entrega de KUPO, en un solo lugar. Está pensado para que otra persona (o su asistente) lo edite sin preguntar nada.

## Qué pide el reto

- Video de **1 a 1,5 minutos** (la landing acepta hasta 2).
- Publicación en **LinkedIn o X** etiquetando a **Croma** y **Colombia Tech**.
- Repositorio y documentos, opcionales.
- Cierre: **domingo 13 de diciembre**. Hay dos horas distintas en nuestras notas: 1:00 p. m. (landing del hackathon, `editables/marca/reto/identidad.md`) y 9:50 a. m. (`docs/guion-video.md`). **Confirmar con la organización y, si hay duda, entregar antes de las 9:00 a. m.**

## Por dónde empezar

0. **Versión con lo nuevo, en 2 minutos:** [`editables/guion-2-minutos.md`](editables/guion-2-minutos.md). Parte del plan B y suma los cinco fraudes, las rutas ciudadanas y la portada.
1. **Guion:** [`../docs/guion-video.md`](../docs/guion-video.md). Ocho escenas en 88 s, personajes, escenografía, cómo grabar, tomas del sistema, edición y textos obligatorios en pantalla. Lo que se recorta si falta tiempo está al final.
2. **Tablero:** [`../docs/video/tablero.jpg`](../docs/video/tablero.jpg), las ocho escenas en una imagen.
3. **Referencias animadas:** [`../docs/video/referencia-1/referencia.mp4`](../docs/video/referencia-1/referencia.mp4) (89 s, casi todo en la app) y [`../docs/video/referencia-2/referencia.mp4`](../docs/video/referencia-2/referencia.mp4) (2 min, la sátira). Traen `.srt` y su `animar.py`. **Si no alcanza el tiempo para grabar, la referencia 1 ya es un video entregable.**

## Insumos

| Qué | Dónde | Notas |
|---|---|---|
| Rótulos (título, capítulos I–IV, cifras, avisos obligatorios, cierre, ventana en arco) | `../docs/video/rotulos/*.png` | PNG transparentes 1920 × 1080. El texto se cambia en `../docs/video/fuente.html` |
| Capturas de la app, en orden del guion | `../docs/video/pantallas/*.webp` | 22 pantallas: cupo, contrato bloqueado, donación, tope, proveedores, factura repetida, SECOP, llamada (suena, conecta, habla, responde), pago frenado, auditoría, asistente |
| Utilería para imprimir | `../docs/video/utileria.pdf` | Facturas EJ-101, letreros PAGADO, TOPE y AGUA |
| Fotos de fondo del Claustro | `../docs/video/fotos/` y `editables/material/fotos/evento/web/` | Usar siempre las de `web/`: sin GPS en el EXIF |
| Fotos del lugar con licencia | `editables/material/fotos/lugar/` | CC BY-SA o dominio público; el crédito exacto está en `editables/INVENTARIO.md` |
| Clips del Claustro en 1080p | `editables/material/videos/1080p/` | Patio al atardecer (12 s, el mejor para abrir o cerrar), escalera con óleos (18 s), recorrido y techo (32 s). Sin audio, sin personas reconocibles. Los 8K originales no están en git |
| Cortos verticales hechos en código | `editables/videos/` (fuente) y `entregables/videos/` (MP4) | El mantel menguante (15 s), La familia tiene la última palabra (17 s), La Gioconda pide el recibo (8 s, loop). Sirven de inserto o de pieza aparte para redes |
| Logos | `editables/patrocinadores/<nombre>/` | GovTech Summit, Colombia Tech, Croma, ClickHouse, Universidad del Rosario, Claude Community y otros. **Faltan PNUD y SIGOB**. ClickHouse: no modificar su logo ni combinarlo con otros |
| Identidad del reto | `editables/marca/reto/identidad.md` | Tinta `#1c1c1a`, crema `#f7f6f1`, azul cielo `#a4d4ff`; Inter como letra libre |
| Identidad de KUPO | `../docs/guion-video.md` (estilo visual) | Tinta, papel, cinabro, ultramar y ocre; IBM Plex Sans |
| Texto de la publicación | `entregables/textos/publicaciones.md` | LinkedIn, hilo de X y post corto, con las cuentas correctas |

## Lo que se graba del sistema

Producción: <https://kupo.lumak.co/demo?rd=%2Finicio> entra a la demo sin cuenta (datos ficticios; se restaura sola en cada despliegue). La lista de tomas A–J está en el guion. Ventana de 1920 × 1080, sin marcadores ni notificaciones.

## Reglas que no se negocian

- En cada captura: «Empresas y datos ficticios». En la llamada: «Llamada simulada». La DIAN: «Verificación DIAN simulada». Cierre: «Complementa a SECOP, no lo reemplaza».
- Personas ajenas al equipo no deben reconocerse. Las fotos del auditorio (presentadora, público, nombres del jurado en el telón) necesitan permiso o recorte.
- Nada de escudos ni logos de la universidad, la DIAN, SECOP ni entidades reales que den a entender respaldo.
- Música de uso libre (Biblioteca de audio de YouTube).

## Créditos del equipo

Para el cierre del video o el texto del post: Juan Felipe Rodríguez Galindo (juferoga.pro, LinkedIn `juferoga`) y Carlos Mora (carlosmora.page, GitHub `Fozzy3`).

## Al terminar

1. Exportar 1920 × 1080 (o 1080 × 1920 si va solo a redes), H.264, y verlo completo en otro celular con y sin sonido.
2. Publicar en LinkedIn con el texto de `publicaciones.md`, el video y las dos etiquetas.
3. Poner los enlaces del video y del post en la primera línea del `README.md` del repo.
