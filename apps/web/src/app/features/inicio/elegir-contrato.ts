import { ChangeDetectionStrategy, Component, ElementRef, afterRenderEffect, computed, input, output, signal, viewChild } from '@angular/core';

import { contiene } from '../../core/contratos';
import { pesos } from '../../core/pesos';
import { Asignacion } from '../cupo/cupo.service';

/** Escoge un contrato escribiendo: los objetos de SECOP son largos y en un <select> quedan cortados e iguales. */
@Component({
  selector: 'app-elegir-contrato',
  template: `
    <label for="elige-contrato">Sigue un contrato</label>
    <input #campo id="elige-contrato" role="combobox" autocomplete="off" spellcheck="false" aria-autocomplete="list" aria-controls="lista-contratos"
           placeholder="Objeto, municipio o proveedor" [attr.aria-expanded]="abierto()"
           [attr.aria-activedescendant]="abierto() && hallados().length ? 'contrato-' + hallados()[activo()]?.id : null"
           [value]="abierto() ? frase() : elegido().item + ' · ' + elegido().municipio"
           (focus)="campo.select()" (click)="abrir()" (blur)="abierto.set(false)" (input)="buscar(campo.value)" (keydown)="tecla($event)">
    <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m6 9 6 6 6-6" /></svg>
    <div class="panel" [hidden]="!abierto()" (mousedown)="$event.preventDefault()">
      <ul #lista id="lista-contratos" role="listbox" aria-label="Contratos">
        @if (abierto()) {
          @for (c of hallados(); track c.id; let i = $index) {
            <li role="option" [id]="'contrato-' + c.id" [class.activo]="i === activo()" [attr.aria-selected]="c.id === elegido().id" (click)="escoger(c)">
              <span class="objeto">{{ c.item }}</span>
              <span class="dato"><span>{{ c.municipio }} · {{ c.proveedor }}</span><span class="valor">{{ pesos(c.valor) }}</span></span>
            </li>
          }
        }
      </ul>
      <p role="status" [class.sr-only]="hallados().length">{{ !abierto() ? '' : hallados().length ? hallados().length + ' contratos' : 'Ningún contrato coincide' }}</p>
    </div>
  `,
  styles: `
    :host { position: relative; flex: 1; min-width: 0; display: grid; gap: .3rem; }
    label { font-size: var(--t-small); font-weight: 500; }
    input { min-height: 2.75rem; padding: .45rem 2.4rem .45rem .75rem; font-size: 1rem; text-overflow: ellipsis; cursor: pointer; }
    input[aria-expanded=true] { cursor: text; }
    svg { position: absolute; right: .75rem; bottom: .85rem; width: 1.1rem; height: 1.1rem; fill: none; stroke: currentColor; stroke-width: 2; stroke-linecap: round; stroke-linejoin: round; pointer-events: none; }
    .panel { position: absolute; z-index: 20; top: calc(100% + .3rem); left: 0; right: 0; background: var(--card); border: 1px solid var(--control); border-radius: var(--r-control); box-shadow: 0 12px 32px rgb(14 14 14 / .14); }
    .panel[hidden] { display: none; }
    ul { max-height: min(26rem, 55vh); margin: 0; padding: 0; overflow-y: auto; overscroll-behavior: contain; list-style: none; }
    li { display: grid; grid-template-columns: minmax(0, 1fr); gap: .25rem; padding: .7rem .85rem; border-left: 3px solid transparent; cursor: pointer; }
    li + li { border-top: 1px solid var(--line); }
    li[aria-selected=true] { border-left-color: var(--dato); }
    li.activo { background: var(--hover); }
    .objeto { display: -webkit-box; overflow: hidden; -webkit-box-orient: vertical; -webkit-line-clamp: 2; font-size: .875rem; font-weight: 500; line-height: 1.35; overflow-wrap: anywhere; }
    .dato { display: flex; justify-content: space-between; gap: 1rem; color: var(--muted); font-size: var(--t-small); }
    .dato > :first-child { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .valor { flex: none; font-variant-numeric: tabular-nums; }
    p:not(.sr-only) { margin: 0; padding: .85rem; color: var(--muted); font-size: var(--t-small); }
    @media (hover: hover) { li:hover { background: var(--hover); } }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ElegirContrato {
  readonly contratos = input.required<Asignacion[]>();
  readonly elegido = input.required<Asignacion>();
  readonly elegir = output<number>();

  readonly pesos = pesos;
  readonly abierto = signal(false);
  readonly frase = signal('');
  readonly activo = signal(0);
  readonly hallados = computed(() => this.contratos().filter((c) => contiene(`${c.item} ${c.municipio} ${c.proveedor}`, this.frase().trim())));
  private readonly lista = viewChild.required<ElementRef<HTMLElement>>('lista');

  constructor() {
    afterRenderEffect(() => {
      if (this.abierto()) this.lista().nativeElement.children[this.activo()]?.scrollIntoView?.({ block: 'nearest' });
    });
  }

  abrir(): void {
    if (this.abierto()) return;
    this.frase.set('');
    this.activo.set(Math.max(0, this.contratos().findIndex((c) => c.id === this.elegido().id)));
    this.abierto.set(true);
  }

  buscar(frase: string): void {
    this.frase.set(frase);
    this.activo.set(0);
    this.abierto.set(true);
  }

  escoger(c: Asignacion): void {
    this.elegir.emit(c.id);
    this.abierto.set(false);
  }

  tecla(e: KeyboardEvent): void {
    const paso = { ArrowDown: 1, ArrowUp: -1 }[e.key];
    if (paso) {
      e.preventDefault();
      if (this.abierto()) this.activo.update((i) => Math.max(0, Math.min(this.hallados().length - 1, i + paso)));
      else this.abrir();
    } else if (e.key === 'Escape') {
      this.abierto.set(false);
    } else if (e.key === 'Enter' && this.abierto()) {
      e.preventDefault();
      const c = this.hallados().at(this.activo());
      if (c) this.escoger(c);
    }
  }
}
