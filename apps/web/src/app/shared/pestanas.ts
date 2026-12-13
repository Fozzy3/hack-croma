import { ChangeDetectionStrategy, Component, ElementRef, effect, inject, input, model } from '@angular/core';

import { quieto } from './resaltar';

export interface Pestana {
  id: string;
  nombre: string;
  /** Cuántas cosas hay detrás, si ayuda a decidir si entrar. */
  cuenta?: number;
}

/**
 * Pestañas de una pantalla. Cada panel lo pone quien la usa: `id="v-…"`, `role="tabpanel"` y `[hidden]`, no `@if`,
 * para no perder lo escrito al cambiar de pestaña.
 */
@Component({
  selector: 'app-pestanas',
  template: `
    <div role="tablist" [attr.aria-label]="nombre()" (keydown)="mover($event)">
      @for (o of opciones(); track o.id) {
        <button type="button" role="tab" class="ghost" [id]="'p-' + o.id" [attr.aria-controls]="'v-' + o.id"
                [attr.aria-selected]="o.id === activa()" [tabindex]="o.id === activa() ? 0 : -1" (click)="activa.set(o.id)">{{ o.nombre }}@if (o.cuenta) { <span>{{ o.cuenta }}</span> }</button>
      }
    </div>
  `,
  styles: `
    :host { display: block; margin: 0 0 1rem; border-bottom: 1px solid var(--line); }
    div { display: flex; gap: 1.5rem; overflow-x: auto; scrollbar-width: none; }
    button { position: relative; flex: none; min-height: 2.5rem; padding: 0; border: 0; background: none; color: var(--muted); transition: color var(--mov-rapido) ease; }
    button:active:not(:disabled) { transform: none; }
    @media (hover: hover) { button:hover:not(:disabled) { background: none; color: var(--text); } }
    button[aria-selected=true] { color: var(--text); }
    button[aria-selected=true]::after { content: ''; position: absolute; inset: auto 0 0; height: 2px; background: var(--ink); transform-origin: left; }
    button:focus-visible { outline-offset: -2px; }
    span { margin-left: .3rem; color: var(--muted); font-weight: 400; font-variant-numeric: tabular-nums; }
    @media (max-width: 560px) { button { min-height: 2.75rem; } }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Pestanas {
  readonly nombre = input.required<string>();
  readonly opciones = input.required<Pestana[]>();
  readonly activa = model.required<string>();
  private readonly el: HTMLElement = inject(ElementRef).nativeElement;

  constructor() {
    let previa = '';
    effect(() => {
      const antes = this.boton(previa);
      const ahora = this.boton(previa = this.activa());
      if (!antes || !ahora || antes === ahora || quieto()) return;
      // La raya sale de la pestaña anterior y llega a la nueva.
      const desde = `translateX(${antes.offsetLeft - ahora.offsetLeft}px) scaleX(${antes.offsetWidth / ahora.offsetWidth})`;
      ahora.animate([{ transform: desde }, { transform: 'none' }], { pseudoElement: '::after', duration: 200, easing: 'cubic-bezier(.2, .8, .2, 1)' });
    });
  }

  private boton(id: string): HTMLElement | null {
    return this.el.querySelector<HTMLElement>(`#p-${id}`);
  }

  mover(evento: KeyboardEvent): void {
    const paso = { ArrowRight: 1, ArrowLeft: -1 }[evento.key];
    if (!paso) {
      return;
    }
    evento.preventDefault();
    const lista = this.opciones();
    const i = (lista.findIndex((o) => o.id === this.activa()) + paso + lista.length) % lista.length;
    this.activa.set(lista[i].id);
    this.el.querySelectorAll<HTMLElement>('[role=tab]')[i].focus();
  }
}
