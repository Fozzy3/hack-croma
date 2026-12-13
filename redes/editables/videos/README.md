# Cortos verticales de KUPO

Tres composiciones de 1080 × 1920 a 30 fps, sin audio.

| Composición | Duración | Qué se ve |
| --- | --- | --- |
| [El mantel menguante](a-mantel/index.html) | 15 s | Cuatro contratos se quedan en la barra mientras baja el tope de agua. Una transferencia desde la reserva permite admitir la siguiente solicitud. |
| [La familia tiene la última palabra](b-familia/index.html) | 17 s | La factura y el recibido están en regla. En una llamada recreada, una familia dice «No me llegó». El pago queda en manos del supervisor. |
| [La Gioconda pide el recibo](c-gioconda/index.html) | 8 s | El humo descubre el retrato en arco. Después del lema y la firma, regresan el humo y la pregunta inicial para repetir el ciclo. |

### Edición

Cada `index.html` contiene una pieza completa. Los textos principales están en `data-composition-variables` al comienzo del HTML y en los elementos con `data-var-text`. Para cambiar un texto en el archivo, actualiza tanto su valor `default` como el texto del elemento. Las demás frases y cifras están en el bloque de HTML marcado con un comentario. Los cinco colores están en `:root` y los movimientos en el último `<script>`.

En el mantel, 150 px representan $1 millón. El fondo baja a $5 millones y el tope del 40 % queda en $2 millones. Al trasladar 50 puntos de la reserva a agua, el tope llega a $4,5 millones, justo para los $4 millones comprometidos y la solicitud de $500 mil.

Cada pieza tiene su propia carpeta `assets/` (GSAP 3.15.1 en `assets/gsap.min.js`, tipografías en `assets/fonts/`, y en `c-gioconda` la Gioconda). Son copias reales y no enlaces: el render de HyperFrames no sigue enlaces simbólicos.

### Validación y render

Desde la carpeta que contiene este README, prepara el destino y ejecuta el comando de la pieza. Cada paréntesis devuelve la terminal al directorio inicial al terminar.

```sh
mkdir -p ../../entregables/videos
(cd a-mantel && npx hyperframes check --json && npx hyperframes render --quality delivery -o ../../../entregables/videos/kupo-mantel.mp4)
(cd b-familia && npx hyperframes check --json && npx hyperframes render --quality delivery -o ../../../entregables/videos/kupo-familia.mp4)
(cd c-gioconda && npx hyperframes check --json && npx hyperframes render --quality delivery -o ../../../entregables/videos/kupo-gioconda.mp4)
```
