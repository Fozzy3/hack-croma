/**
 * FIORINO · Capa de movimiento compartida.
 * - Lenis: scroll suave, sincronizado con GSAP ScrollTrigger.
 * - Atributos declarativos:
 *     data-rivela              → aparece desde el sfumato (blur + opacidad)
 *     data-rivela="sinistra"   → igual, entrando desde la izquierda
 *     data-dividi              → título que entra línea a línea con máscara
 *     data-parallasse="0.2"    → desplazamiento relativo al scroll
 * - Respeta prefers-reduced-motion.
 */
import Lenis from 'lenis';
import { gsap } from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';
import { SplitText } from 'gsap/SplitText';

gsap.registerPlugin(ScrollTrigger, SplitText);

export const motoRidotto = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
export { gsap, ScrollTrigger, SplitText };

let lenis: Lenis | null = null;

/** Si el elemento ya está en pantalla al cargar, anima sin esperar al scroll */
const innesco = (el: HTMLElement, start = 'top 88%') =>
  el.getBoundingClientRect().top < window.innerHeight ? undefined : { trigger: el, start, once: true };

export function avviaScroll(): Lenis | null {
  if (motoRidotto || lenis) return lenis;
  lenis = new Lenis({ lerp: 0.085, wheelMultiplier: 0.9 });
  lenis.on('scroll', ScrollTrigger.update);
  gsap.ticker.add((t) => lenis?.raf(t * 1000));
  gsap.ticker.lagSmoothing(0);
  return lenis;
}

function rivela() {
  document.querySelectorAll<HTMLElement>('[data-rivela]').forEach((el) => {
    const dir = el.dataset.rivela;
    gsap.fromTo(
      el,
      { autoAlpha: 0, y: dir === 'sinistra' ? 0 : 40, x: dir === 'sinistra' ? -40 : 0, filter: 'blur(12px)' },
      {
        autoAlpha: 1, y: 0, x: 0, filter: 'blur(0px)',
        duration: 1.4, ease: 'expo.out',
        delay: Number(el.dataset.ritardo ?? 0),
        scrollTrigger: innesco(el),
      },
    );
  });
}

function dividi() {
  document.querySelectorAll<HTMLElement>('[data-dividi]').forEach((el) => {
    SplitText.create(el, {
      type: 'lines',
      mask: 'lines',
      linesClass: 'riga',
      autoSplit: true,
      onSplit(self) {
        return gsap.from(self.lines, {
          yPercent: 110, duration: 1.3, ease: 'expo.out', stagger: 0.09,
          delay: Number(el.dataset.ritardo ?? 0),
          scrollTrigger: innesco(el, 'top 90%'),
        });
      },
    });
  });
}

function parallasse() {
  document.querySelectorAll<HTMLElement>('[data-parallasse]').forEach((el) => {
    const v = Number(el.dataset.parallasse || 0.2);
    gsap.fromTo(el, { yPercent: -v * 50 }, {
      yPercent: v * 50, ease: 'none',
      scrollTrigger: { trigger: el.parentElement ?? el, start: 'top bottom', end: 'bottom top', scrub: true },
    });
  });
}

export function avviaMoto() {
  if (motoRidotto) return;
  avviaScroll();
  rivela();
  dividi();
  parallasse();
}
