import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, afterNextRender, inject, input } from '@angular/core';

import { EstadoVoz } from './voz';

const BARRAS = 36;
const ACENTO = '#8db4d9';

/**
 * Onda del micrófono: barras que corren de derecha a izquierda con el volumen. Con movimiento
 * reducido se redibuja cuatro veces por segundo y sin la ondulación de cuando habla el asistente.
 */
@Component({
  selector: 'app-onda',
  template: '<canvas aria-hidden="true"></canvas>',
  styles: ':host { display: block; } canvas { display: block; width: 100%; height: 100%; }',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Onda {
  /** Nivel actual, de 0 a 1. */
  readonly nivel = input.required<() => number>();
  readonly estado = input<EstadoVoz>('apagada');

  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly historia: number[] = Array(BARRAS).fill(0);

  constructor() {
    let cuadro = 0;
    let reloj = 0;
    afterNextRender(() => {
      const lienzo = this.host.nativeElement.querySelector('canvas')!;
      const ctx = lienzo.getContext('2d');
      if (!ctx) {
        return;
      }
      const quieto = matchMedia('(prefers-reduced-motion: reduce)').matches;
      const dibujar = (t: number): void => {
        this.pintar(lienzo, ctx, t, quieto);
        if (quieto) {
          reloj = window.setTimeout(() => dibujar(performance.now()), 250);
        } else {
          cuadro = requestAnimationFrame(dibujar);
        }
      };
      dibujar(performance.now());
    });
    inject(DestroyRef).onDestroy(() => {
      cancelAnimationFrame(cuadro);
      clearTimeout(reloj);
    });
  }

  private pintar(lienzo: HTMLCanvasElement, ctx: CanvasRenderingContext2D, t: number, quieto: boolean): void {
    const escala = devicePixelRatio || 1;
    const ancho = lienzo.clientWidth * escala;
    const alto = lienzo.clientHeight * escala;
    if (lienzo.width !== ancho || lienzo.height !== alto) {
      lienzo.width = ancho;
      lienzo.height = alto;
    }
    let nivel = this.nivel()();
    const estado = this.estado();
    // La voz del navegador no se puede medir: mientras habla, la onda respira sola.
    if (estado === 'habla' && nivel < 0.05) {
      nivel = quieto ? 0.35 : 0.3 + 0.25 * Math.abs(Math.sin(t / 180));
    } else if (estado === 'piensa' || estado === 'conectando') {
      nivel = quieto ? 0.08 : 0.06 + 0.05 * Math.sin(t / 260);
    }
    const anterior = this.historia.at(-1)!;
    this.historia.shift();
    this.historia.push(quieto ? nivel : anterior + (nivel - anterior) * 0.45);

    ctx.clearRect(0, 0, ancho, alto);
    ctx.fillStyle = ACENTO;
    const paso = ancho / BARRAS;
    const grueso = Math.max(2 * escala, paso * 0.45);
    this.historia.forEach((valor, i) => {
      const h = Math.max(2 * escala, valor * alto * 0.9);
      ctx.globalAlpha = 0.35 + 0.65 * (i / BARRAS);
      ctx.fillRect(i * paso + (paso - grueso) / 2, (alto - h) / 2, grueso, h);
    });
    ctx.globalAlpha = 1;
  }
}
