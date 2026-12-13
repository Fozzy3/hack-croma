import { ChangeDetectionStrategy, Component, Injectable, computed, inject, input, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { filter, map } from 'rxjs';

import { Gasto } from '../core/gasto';
import { Paso, hilo, porDefecto } from '../core/hilo';
import { ETAPAS } from '../core/modulos';
import { Cupo } from '../features/cupo/cupo.service';

/** El contrato que se sigue de una pantalla a otra. Lee lo mismo que ellas: si una recarga, el hilo se mueve. */
@Injectable({ providedIn: 'root' })
export class Hilo {
  private readonly cupo = inject(Cupo);
  private readonly gasto = inject(Gasto);
  private readonly elegido = signal<number | null>(null);

  readonly contratos = this.cupo.asignaciones;
  readonly contrato = computed(() => this.contratos().find((c) => c.id === this.elegido())
    ?? porDefecto(this.contratos(), this.gasto.facturas()));
  readonly pasos = computed(() => {
    const c = this.contrato();
    return c && hilo(c, this.gasto.facturas(), this.gasto.alertas());
  });

  elegir(id: string): void {
    this.elegido.set(Number(id));
  }

  /** Es una ayuda: si la API no responde, quedan los pasos sin estado. */
  async cargar(): Promise<void> {
    await Promise.allSettled([this.cupo.cargar(), this.gasto.cargarFacturas(), this.gasto.cargarAlertas()]);
  }
}

@Component({
  selector: 'app-elegir-contrato',
  template: `
    <label>Sigue un contrato
      <select #s (change)="h.elegir(s.value)">
        @for (c of h.contratos(); track c.id) {
          <option [value]="c.id" [selected]="c.id === h.contrato()?.id">{{ c.item }} · {{ c.municipio }}</option>
        }
      </select>
    </label>
  `,
  styles: `
    label { display: grid; gap: .3rem; font-size: var(--t-small); font-weight: 500; }
    select { min-height: 2.5rem; padding: .45rem .65rem; font-size: .9375rem; font-weight: 400; text-overflow: ellipsis; }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ElegirContrato {
  readonly h = inject(Hilo);
}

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
      border: 1px solid var(--ink); background: var(--ink); color: #fff; font-weight: 600; font-variant-numeric: tabular-nums; }
    :host(.hecho) { background: var(--dato); border-color: var(--dato); }
    :host(.frenado) { background: var(--error); border-color: var(--error); }
    :host(.falta) { background: var(--bg); border-color: var(--control); color: var(--muted); }
    svg { width: 1.15rem; height: 1.15rem; fill: none; stroke: currentColor; stroke-width: 2.5; stroke-linecap: square; }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MarcaPaso {
  readonly numero = input.required<number>();
  /** Sin contrato que seguir, solo el número. */
  readonly estado = input<Paso['estado']>();
}

/** El hilo en cada pantalla del proceso: dónde estás y en qué va el contrato en las demás etapas. */
@Component({
  selector: 'app-hilo',
  imports: [ElegirContrato, MarcaPaso, RouterLink],
  template: `
    @if (actual() >= 0) {
      <nav aria-label="Pasos del proceso" [class.sin-contrato]="!h.pasos()">
        @if (h.pasos()) { <app-elegir-contrato /> }
        <ol>
          @for (e of etapas; track e.nombre; let i = $index) {
            @let p = h.pasos()?.[i];
            <li [class.hecho]="p?.estado === 'hecho'">
              <a [routerLink]="p?.ruta ?? e.modulos[0].ruta" [attr.aria-current]="i === actual() ? 'step' : null">
                <app-marca-paso [numero]="i + 1" [estado]="p?.estado" />
                <span class="texto"><strong>{{ e.nombre }}</strong><small [class.bad]="p?.estado === 'frenado'">{{ p?.texto ?? e.frase }}</small></span>
              </a>
            </li>
          }
        </ol>
      </nav>
    }
  `,
  styles: `
    nav { display: grid; grid-template-columns: 15rem minmax(0, 1fr); gap: 1.5rem; align-items: center; margin: 0 0 1.75rem; padding-bottom: 1.25rem; border-bottom: 1px solid var(--line); }
    nav.sin-contrato { grid-template-columns: minmax(0, 1fr); }
    ol { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); margin: 0; padding: 0; list-style: none; }
    li { position: relative; }
    /* El hilo: pintado hasta donde llegó el contrato. */
    li:not(:last-child)::before { content: ''; position: absolute; top: 1rem; left: 2rem; right: 0; height: 1px; background: var(--control); }
    li.hecho:not(:last-child)::before { height: 2px; background: var(--dato); }
    a { display: grid; gap: .5rem; padding-right: 1rem; color: var(--text); text-decoration: none; }
    strong { font-weight: 500; }
    a[aria-current] strong { font-weight: 700; text-decoration: underline; text-decoration-thickness: 2px; text-underline-offset: 4px; }
    small { display: block; margin-top: .1rem; color: var(--muted); font-size: var(--t-small); line-height: 1.35; text-wrap: pretty; }
    small.bad { color: var(--error); }
    @media (hover: hover) { a:hover strong { text-decoration: underline; text-underline-offset: 4px; } }
    @media (max-width: 1180px) { nav { grid-template-columns: minmax(0, 1fr); gap: 1rem; } }
    @media (max-width: 640px) {
      ol { grid-template-columns: minmax(0, 1fr); gap: .6rem; }
      li:not(:last-child)::before, li.hecho:not(:last-child)::before { top: 2rem; bottom: -.6rem; left: 1rem; right: auto; width: 1px; height: auto; }
      a { grid-template-columns: 2rem minmax(0, 1fr); gap: .75rem; align-items: center; min-height: 2.75rem; padding: 0; }
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class HiloBarra {
  readonly h = inject(Hilo);
  readonly etapas = ETAPAS.filter((e) => !e.aparte);
  private readonly router = inject(Router);
  private readonly ruta = toSignal(this.router.events.pipe(filter((e) => e instanceof NavigationEnd), map((e) => e.urlAfterRedirects.split('?')[0])));
  /** -1 en la portada, que muestra el hilo a su manera, y en lo que va fuera del proceso. */
  readonly actual = computed(() => this.etapas.findIndex((e) => e.modulos.some((m) => m.ruta === this.ruta())));

  constructor() {
    void this.h.cargar();
  }
}
