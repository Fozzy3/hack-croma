# Decisión: la portada pública de KUPO

Diciembre de 2026. La portada anterior pesaba 1.583 KB y medía 10,6 pantallas en el celular. La nueva debía decir en menos de un minuto qué resuelve KUPO, para quién es, qué permite hacer y cómo se construyó.

## Opciones

Puntaje promedio de 1 a 5 de cuatro revisiones independientes.

| Opción | Impacto | Claridad | Marca | Rendimiento | Viabilidad |
| --- | --- | --- | --- | --- | --- |
| **A.** El espacio antes del pago (dirección de arte) | 5 | 3,5 | 5 | 2,75 | 3 |
| **B.** El humo se vuelve dinero (WebGL) | 4 | 3,5 | 4,5 | 4 | 3 |
| **C.** Una sola obra y una sola escena: el pago frenado | 4,5 | 5 | 4 | 3,75 | 4 |
| **D.** Imagen real con un velo de humo (rendimiento) | 3 | 3,25 | 4 | 5 | 4,75 |

Las cuatro revisiones prefirieron unir C y D. Se hicieron dos prototipos de la apertura y de la escena del pago:

- **P1:** C con el shader que ya existía (OGL), optimizado, sobre la `<img>`.
- **P2:** C con D, un velo WebGL sin librerías a un cuarto de resolución sobre la `<img>`.

## Medidas

Chrome, red y procesador limitados en 390 px, equipo portátil con GPU integrada. «Sin GPU» dibuja por software.

| | Portada anterior | P1 | P2 | Portada final |
| --- | --- | --- | --- | --- |
| LCP a 390 / 1440 px | 916 / 332 ms | 864 / 392 ms | 1.508 / 412 ms | 1.324 / 376 ms |
| CLS a 390 / 1440 px | 0,011 / 0,015 | 0,035 / 0,052 | 0 / 0,052 | 0 / 0,0003 |
| Peso antes de interactuar, 390 / 1440 px | 1.583 / 1.583 KB | 144 / 196 KB | 128 / 180 KB | 125 / 177 KB |
| Cuadros por segundo, 390 / 1440 px | 52 / 56 | 60 / 56 | 57 / 54 | 58 / 55 |
| Cuadros por segundo sin GPU, 390 / 1440 px | no medido | 18 / 6 | 28 / 12 | 30 / 13 |
| Tareas largas sin GPU a 390 px | no medido | 3.144 ms | 972 ms | 2.684 ms |
| JavaScript | no medido | 52 KB | 5 KB | 7 KB |
| Alto a 390 px | 10,6 pantallas | no aplica | no aplica | 6,7 pantallas |

## Decisión: P2

- El rostro de *La Gioconda* se despeja primero. En P1 aparecía de último.
- En un equipo sin GPU bloqueó el hilo principal tres veces menos que P1. La portada final tiene más secciones y bloquea más que el prototipo; por eso, si seis cuadros seguidos se demoran, el humo se retira y queda la pintura.
- La pintura es una imagen normal: se ve sin JavaScript, sin WebGL y con movimiento reducido.
- El costo es un LCP más alto que el anterior en el celular, dentro de la meta de 2,5 s.

El humo solo corre en pantalla. El rojo aparece una vez, cuando el pago se detiene, y siempre con texto.

`/ingresar` conserva el shader anterior.

## Prueba A/B y portada final

Las versiones 0.4.1 a 0.4.4 repartieron dos portadas al azar: la A, de Juan Felipe (`landing.astro`), y la B (`portada-b.astro`). El equipo decidió el 13 de diciembre, sin medir visitas. Desde la 0.4.5 hay una sola, que toma lo mejor de las dos:

- **Arriba, la apertura de Juan Felipe:** el humo que reconstruye La Gioconda entera (`banner-gl.ts`). Al bajar, el texto se aparta y la pintura se queda sola un momento; es CSS, sin tocar el desplazamiento.
- **Debajo, el contenido de la B:** el problema, para quién es, las manos que frenan un pago, las pruebas y la arquitectura.
- **Más liviana:** la pintura pasa de 1.170 a 124 KB en escritorio y 39 KB en el celular. Sin tarjeta gráfica, el humo se detiene y queda el cuadro.
- **«Todo lo que hace KUPO»:** 13 funciones a la vista, en el orden del gasto, y una pantalla real que cambia al escoger. Reemplaza a «Ponlo a prueba», que solo mostraba tres. Las capturas (`src/assets/pantallas/`) son de la demo; cada una dice si sus datos son de ejemplo o de SECOP.
- **Infraestructura a pedido:** el diagrama muestra Google Cloud como una sola pieza y se abre con un clic. A la derecha van las dos fuentes con su logo: ClickHouse aloja la bodega de datos abiertos y por Croma se consultan en vivo la DIAN, el RUES y la Procuraduría (con clave).
- **Aliados del hackathon:** logos oficiales sin cambios, agrupados por su papel según hack.usecroma.com. ClickHouse va solo en su recuadro por su política de marca; SIGOB va escrito porque no tenemos su logo.
- **El hombre de Vitruvio:** cada mano o pie llega a un canal. Solo se muestra como disponible lo que existe en el repositorio.
- **Una pantalla por sección:** en horizontal cada una cabe completa y alterna fondo claro y oscuro, para que se note dónde termina.

`landing.astro` sigue en el repositorio, sin publicarse. `/portada-b` lleva a `/`.
