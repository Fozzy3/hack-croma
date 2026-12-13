import { ChangeDetectionStrategy, Component, computed, input, model } from '@angular/core';

import { paginasVisibles } from '../core/paginas';

const TAMANOS = [10, 25, 50];
const NUMERO = new Intl.NumberFormat('es-CO');

/** Pie de una tabla: qué filas se ven, cuántas por página y a cuál ir. La lista la corta quien lo usa, con `cortar`. */
@Component({
  selector: 'app-paginador',
  template: `
    @if (total() > tamanos[0]) {
      <nav class="paginador" [attr.aria-label]="'Páginas de ' + nombre()">
        <p>{{ numero(hoja().desde) }}–{{ numero(hoja().hasta) }} de {{ numero(total()) }}</p>
        <label>Filas
          <select #filas (change)="cambiarTamano(+filas.value)">
            @for (t of tamanos; track t) { <option [value]="t" [selected]="t === porPagina()">{{ t }}</option> }
          </select>
        </label>
        @if (hoja().paginas > 1) {
          <div class="paginas">
            <button type="button" class="ghost" aria-label="Página anterior" [attr.aria-disabled]="hoja().pagina === 1" (click)="ir(hoja().pagina - 1)">
              <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m15 18-6-6 6-6" /></svg>
            </button>
            @for (n of numeros(); track $index) {
              @if (n === null) {
                <span aria-hidden="true">…</span>
              } @else {
                <button type="button" class="ghost" [attr.aria-label]="'Página ' + n" [attr.aria-current]="n === hoja().pagina ? 'page' : null" (click)="ir(n)">{{ n }}</button>
              }
            }
            <button type="button" class="ghost" aria-label="Página siguiente" [attr.aria-disabled]="hoja().pagina === hoja().paginas" (click)="ir(hoja().pagina + 1)">
              <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m9 18 6-6-6-6" /></svg>
            </button>
          </div>
        }
      </nav>
    }
  `,
  styles: `
    .paginador { display: flex; flex-wrap: wrap; align-items: center; gap: .5rem 1.25rem; padding-top: .85rem; border-top: 1px solid var(--line); font-size: var(--t-small); font-variant-numeric: tabular-nums; }
    p { margin: 0; color: var(--muted); }
    label { display: flex; align-items: center; gap: .5rem; color: var(--muted); }
    select { width: auto; min-height: 2.5rem; padding: .25rem .5rem; }
    .paginas { display: flex; } /* a la izquierda: a la derecha los tapa el botón del asistente */
    .paginas > * { display: grid; place-items: center; width: 2.5rem; min-height: 2.5rem; padding: 0; }
    .paginas button { border-color: transparent; background: none; font-weight: 400; }
    .paginas button[aria-current] { color: var(--accent-text); background: var(--accent); font-weight: 500; }
    .paginas button[aria-disabled=true] { opacity: .35; cursor: default; }
    svg { width: 1.1rem; height: 1.1rem; fill: none; stroke: currentColor; stroke-width: 2; stroke-linecap: round; stroke-linejoin: round; }
    @media (max-width: 560px) {
      .paginas { width: 100%; justify-content: space-between; }
      .paginas > * { flex: 1; min-width: 0; min-height: 2.75rem; }
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Paginador {
  readonly nombre = input.required<string>();
  readonly hoja = input.required<{ pagina: number; paginas: number; desde: number; hasta: number }>();
  readonly total = input.required<number>();
  readonly pagina = model.required<number>();
  readonly porPagina = model.required<number>();

  readonly tamanos = TAMANOS;
  readonly numeros = computed(() => paginasVisibles(this.hoja().pagina, this.hoja().paginas));
  readonly numero = (n: number): string => NUMERO.format(n);

  /** Los extremos usan aria-disabled y no disabled: así el foco no se pierde al llegar a la última. */
  ir(n: number): void {
    if (n >= 1 && n <= this.hoja().paginas) {
      this.pagina.set(n);
    }
  }

  /** Deja a la vista la primera fila que ya se estaba leyendo. */
  cambiarTamano(porPagina: number): void {
    const primera = this.hoja().desde;
    this.porPagina.set(porPagina);
    this.pagina.set(Math.ceil(primera / porPagina));
  }
}
