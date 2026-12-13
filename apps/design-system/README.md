# Fiorino

Sistema de diseño de inspiración renacentista. Es sobrio, inmersivo y libre: Astro, CSS puro, tipografías OFL y obras de dominio público.

El florín (*fiorino*) era la moneda de oro de Florencia. Luca Pacioli publicó en 1494 la contabilidad por partida doble y en 1509 *De divina proportione*, ilustrado por Leonardo: cuentas claras y proporción, lo mismo que pide el control del gasto.

```bash
cd apps/design-system
npm install
npm run dev      # http://localhost:4321
npm run build
```

## Páginas

| Ruta | Contenido |
| --- | --- |
| `/` | Muestra: hero en claroscuro, principios y galería Flip |
| `/sistema` | Guía viva: pigmentos, tipografía, proporción, movimiento y componentes |
| `/laboratorio` | Seis experimentos de interacción para decidir qué técnicas adoptar |
| `/landing` | Portada pública de KUPO: el humo se retira de *La Gioconda* y un pago de la demo se frena paso a paso |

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
src/components/
  Galleria.astro  retícula de obras con detalle por GSAP Flip y parallax interno opcional
  Mecenati.astro  patrocinadores por niveles, logos monocromos y revelado sfumato rápido
  portada/        secciones de la landing: apertura, escena del pago, acciones (funciones), conecta (canales), arquitectura y documentos
  moto.css        estados iniciales y View Transitions entre páginas
src/scripts/
  moto.ts         Lenis + GSAP con atributos declarativos (se carga bajo demanda)
  tema.ts         cambio Notte / Carta
  affresco.ts     shader WebGL: velo de humo con domain warping (OGL)
  humo.ts         velo de humo de la landing (WebGL sin librerías); despejar() lo quita y detener() lo deja como va
  portada.ts      comportamiento de la landing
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
```

Todo respeta `prefers-reduced-motion`. Una página con `senzaMoto` no descarga Lenis ni GSAP.

**Regla:** el puntero del sistema no se reemplaza ni se captura nunca; no hay cursores personalizados.

## Sfumato

La landing pone el humo (`src/scripts/humo.ts`) en un lienzo WebGL transparente y de baja resolución encima de una `<img>` real. El humo se retira por parches y despeja primero el rostro. Sin librerías, a 30 cuadros por segundo y solo en pantalla. Sin WebGL, sin JS, con movimiento reducido o en un equipo lento queda la imagen. El porqué está en [docs/decision-landing.md](../../docs/decision-landing.md).

`/ingresar` usa `src/scripts/banner-gl.ts` (OGL): el mismo humo, con la pintura dentro del shader.

## Laboratorio

| N.º | Experimento | Técnica | Costo |
| --- | --- | --- | --- |
| I | Parallasse | Panorama por capas + galería con parallax interno | ligero |
| II | Sfumato | Sección de mecenas que emerge del sfumato en 0.7 s | ligero |
| III | Dettaglio | Zoom a las manos de la Sixtina con pirámide de resolución (≤ 1 px nativo por px CSS) | medio |
| IV | Affresco | Shader OGL: velo de humo con domain warping que el cursor disipa | pesado |
| V | Galleria | GSAP Flip de la retícula al detalle (componente `Galleria`) | ligero |
| VI | Senza librerie | Scroll-driven + sticky + View Transitions, solo CSS | ligero |

Descartados: *Chiaroscuro* (luz que sigue al cursor), *Prospettiva* (pasillo 3D) y el cursor personalizado.

### Zoom sin pérdida

Las obras pueden declarar `nativo` (resolución real) y `ritaglio` (recorte a resolución nativa) en `src/data/obras.ts`. El recorte se coloca con porcentajes dentro del mismo escenario que la imagen base, aparece cuando la base se queda corta y se descarga bajo demanda. La escala máxima es `ancho nativo ÷ ancho en pantalla`. Las fuentes reescaladas con IA se rechazan: inventan detalle.

## Licencias

- **Obras:** dominio público, reproducciones de [Wikimedia Commons](https://commons.wikimedia.org). Cada una enlaza a su fuente en `src/data/obras.ts`.
- **Tipografías:** SIL Open Font License.
- **Librerías:** Lenis (MIT), OGL (Unlicense) y Astro (MIT). GSAP es gratuito con todos sus plugins, pero su licencia propia («Standard no-charge») no es de código abierto. Si hiciera falta una opción 100 % OSS, los experimentos I, II y VIII muestran alternativas en CSS nativo.
