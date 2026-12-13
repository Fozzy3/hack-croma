# Capturas de KUPO para el video

Tomadas de https://kupo.lumak.co el 13 de diciembre de 2026, en 3840 × 2160: aguantan acercamientos de hasta 2 veces. A todas ponles el aviso «Empresas y datos ficticios», menos a la de la escena 02.

| Escena | Archivos, en orden | Con qué palabra entra |
|---|---|---|
| 02 | `02-contratos-reales` | «¿cómo seguimos su rastro?». Aviso: SECOP II, consulta del 12 de diciembre de 2026 |
| 03 | `03-inicio` | «Una plataforma que permite…» |
| 04 | `04a-presupuesto` → `04b-pide-de-mas` → `04d-tope-antes` → `04c-bloqueo` → `04e-tope-baja` | `04c` en «KUPO lo bloquea»; `04e` en «El presupuesto se actualiza» |
| 05 | `05-0-intentos` … `05-5-intentos` | Una por intento. `05-5` en «178 millones y medio»: acerca el tablero, que muestra $178.500.000 y $0 |
| 06 | `06a-contratos` → `06b-contrato-en-regla` | «Los documentos dicen que la entrega se hizo» |
| 07 | `07b-sus-ayudas` → `07c-alternativas` → `07d-borrador` → `07e-seguimiento` | Cada una con su palabra: alternativas, borrador, seguimiento |
| 08 | `08a-auditoria` → `08b-huella` | «Cada movimiento deja una huella» |

- `04c`, `04d` y `04e` son de la portada, sección «Ponlo a prueba». Tienen las mismas cifras de la demo.
- `02` son los motivos de retención, no las cifras del guion. Pon `cifra-contratos` y `cifra-sin-concurso` sobre la toma a cámara, no sobre esta captura. KUPO analiza 1.320 contratos con un filtro más amplio que el de los 1.215: no muestres las dos cifras juntas.
- **Faltan** la respuesta «no» y el pago frenado de la escena 06. Hacerlas en la demo compartida cambiaría el contrato que va a abrir el jurado. Mientras tanto sirven `docs/video/pantallas/13` a `17`, que son de ayer.

## Rótulos y animación

PNG transparentes de 1920 × 1080, en `rotulos/`. Reemplazan a los de `docs/video/rotulos/`, donde el título y el cierre todavía dicen «hack-croma».

| Escena | Archivo |
|---|---|
| 02 | `cifra-contratos`, `cifra-sin-concurso`, `aviso-secop` |
| 03 | `logo`, al decir «KUPO» |
| 03 a 08, sobre las capturas de la demo | `aviso-ficticios` |
| 05 | `cifra-intentos`, `cifra-en-juego`, `cifra-girados` |
| 06 | `aviso-llamada`; o `aviso-dramatizacion` si la familia la interpreta una persona del equipo |
| 09 | `conexiones-09.mp4`: 6 s. Si hay menos tiempo, usa los últimos segundos. Lo punteado está programado, pero sin validar |
| 10 | `cierre` |

Las cifras van abajo a la izquierda, sobre los subtítulos. Los avisos van arriba, en un hueco que ninguna captura usa. Para rehacerlos: `node hacer.mjs`, con `playwright-core` instalado.

**Ojo:** se está preparando un cambio para que la demo en línea muestre datos reales y solo permita consultar. Estas capturas son anteriores y sí usan datos ficticios: no las mezcles con otras nuevas.
