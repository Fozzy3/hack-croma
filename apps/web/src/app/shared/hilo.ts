import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive } from '@angular/router';
import { filter, map } from 'rxjs';

import { Paso } from '../core/hilo';
import { moduloDe } from '../core/modulos';

/** La casilla de un paso: número, visto o freno. El color nunca va solo. */
@Component({
  selector: 'app-marca-paso',
  template: `
    @switch (estado()) {
      @case ('hecho') { <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m5 12.5 4.5 4.5L19 7.5"/></svg><span class="sr-only">Hecho:</span> }
      @case ('frenado') { <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v9M12 18.5v.01"/></svg><span class="sr-only">Frenado:</span> }
      @default { {{ numero() }} }
    }
  `,
  host: { '[class]': 'estado() ?? "aqui"' },
  styles: `
    :host { position: relative; z-index: 1; display: grid; place-items: center; flex: none; width: 2rem; height: 2rem;
      border: 1px solid var(--ink); background: var(--ink); color: #fff; font-weight: 600; font-variant-numeric: tabular-nums;
      transition: background-color var(--mov) ease, border-color var(--mov) ease; }
    :host(.hecho) { background: var(--dato); border-color: var(--dato); }
    :host(.frenado) { background: var(--error); border-color: var(--error); }
    :host(.falta) { background: var(--bg); border-color: var(--control); color: var(--muted); }
    svg { width: 1.15rem; height: 1.15rem; fill: none; stroke: currentColor; stroke-width: 2.5; stroke-linecap: square; animation: aclara var(--mov) ease backwards; }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MarcaPaso {
  readonly numero = input.required<number>();
  /** Sin contrato que seguir, solo el número. */
  readonly estado = input<Paso['estado']>();
}

/** La dirección abierta, para marcar el menú y mostrar las pantallas hermanas. */
export function rutaAbierta() {
  const router = inject(Router);
  return toSignal(router.events.pipe(filter((e) => e instanceof NavigationEnd), map((e) => e.urlAfterRedirects)), { initialValue: router.url });
}

/** Las pantallas de una misma entrada del menú. Dentro de un contrato no salen: ahí manda el recorrido. */
@Component({
  selector: 'app-hermanas',
  imports: [RouterLink, RouterLinkActive],
  template: `
    @if (pantallas(); as lista) {
      <nav aria-label="Pantallas de esta sección">
        @for (p of lista; track p.ruta) {
          <a [routerLink]="p.ruta" routerLinkActive="activa" ariaCurrentWhenActive="page">{{ p.nombre }}</a>
        }
      </nav>
    }
  `,
  styles: `
    nav { display: flex; gap: .4rem; margin: 0 0 1.25rem; overflow-x: auto; scrollbar-width: none; }
    a { flex: none; display: grid; align-items: center; min-height: 2.25rem; padding: 0 .85rem; border: 1px solid var(--line); border-radius: var(--r-control);
      color: var(--muted); text-decoration: none; font-size: .875rem; font-weight: 500; transition: background-color var(--mov-rapido) ease, color var(--mov-rapido) ease; }
    @media (hover: hover) { a:hover { color: var(--text); background: var(--hover); } }
    a.activa { border-color: var(--ink); color: var(--text); background: var(--card); }
    @media (max-width: 560px) { a { min-height: 2.75rem; } }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Hermanas {
  private readonly ruta = rutaAbierta();
  readonly pantallas = computed(() => {
    const lista = moduloDe(this.ruta())?.pantallas ?? [];
    return lista.length > 1 && !this.ruta().startsWith('/contrato/') ? lista : null;
  });
}
