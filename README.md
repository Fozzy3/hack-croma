# Croma

Sistema de diseño de inspiración renacentista. Es sobrio, inmersivo y libre: Astro, CSS puro, tipografías OFL y obras de dominio público.

```bash
npm install
npm run dev      # http://localhost:4321
npm run build
```

## Páginas

| Ruta | Contenido |
| --- | --- |
| `/` | Muestra: hero en claroscuro, principios y galería horizontal fijada |
| `/sistema` | Guía viva: pigmentos, tipografía, proporción, movimiento y componentes |
| `/laboratorio` | Ocho experimentos de interacción para decidir qué técnicas adoptar |

## Principios

1. **Proporción.** El espacio y la tipografía crecen por φ = 1.618.
2. **Claroscuro.** Fondo profundo, texto en blanco de plomo y un único acento de oro (regla 60 / 30 / 7 / 3).
3. **Sfumato.** Nada aparece de golpe: blur, opacidad y curvas lentas sin rebote.
4. **Prospettiva.** La profundidad cuenta una historia; el scroll es un camino.

## Estructura

```
src/styles/
  tokens.css      pigmentos, alias semánticos, escala φ, retícula, luz, movimiento, tema Carta
  fonts.css       Cormorant Garamond · Cinzel · Inter (fontsource, OFL)
  base.css        reset, tipografía, composición, grano, viñeta
  componenti.css  bottone, sigillo, filo, etichetta, cornice, cartellino, pannello, campo…
  moto.css        estados iniciales y View Transitions entre páginas
src/scripts/
  moto.ts         Lenis + GSAP con atributos declarativos (se carga bajo demanda)
  tema.ts         cambio Notte / Carta
  affresco.ts     shader WebGL de restauración (OGL)
src/data/
  obras.ts        catálogo de obras con punto focal y fuente
  esperimenti.ts  catálogo del laboratorio
```

Los tokens se nombran en italiano: `--colore-*`, `--spazio-*`, `--testo-*`, `--moto-*`, `--curva-*`. Los componentes usan solo alias semánticos (`--colore-accento`) y nunca pigmentos (`--pigmento-oro`); así el tema *Carta* funciona sin tocar componentes.

## Movimiento declarativo

```html
<h2 data-dividi>Entra línea a línea</h2>
<p data-rivela data-ritardo="0.2">Emerge del sfumato</p>
<img data-parallasse="0.3" />
<a data-cursore="Ver">El cursor crece y muestra el texto</a>
```

Todo respeta `prefers-reduced-motion`. Una página con `senzaMoto` no descarga Lenis ni GSAP.

## Laboratorio

| N.º | Experimento | Técnica | Costo |
| --- | --- | --- | --- |
| I | Parallasse | GSAP ScrollTrigger frente a `animation-timeline: view()` | ligero |
| II | Sfumato | Scrub de blur y grisalla + SplitText | ligero |
| III | Chiaroscuro | Máscara radial que sigue al cursor, `@property` | ligero |
| IV | Dettaglio | Zoom fijado hacia el punto focal de la obra | ligero |
| V | Prospettiva | Pasillo 3D con CSS `perspective` | medio |
| VI | Affresco | Shader OGL: barniz, craquelado y restauración con el cursor | pesado |
| VII | Galleria Flip | GSAP Flip de la retícula al detalle | ligero |
| VIII | Senza librerie | Scroll-driven + sticky + View Transitions, solo CSS | ligero |

## Licencias

- **Obras:** dominio público, reproducciones de [Wikimedia Commons](https://commons.wikimedia.org). Cada una enlaza a su fuente en `src/data/obras.ts`.
- **Tipografías:** SIL Open Font License.
- **Librerías:** Lenis (MIT), OGL (Unlicense) y Astro (MIT). GSAP es gratuito con todos sus plugins, pero su licencia propia («Standard no-charge») no es de código abierto. Si hiciera falta una opción 100 % OSS, los experimentos I, II y VIII muestran alternativas en CSS nativo.
