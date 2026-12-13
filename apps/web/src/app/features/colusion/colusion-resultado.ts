import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

import { Comparacion, NIVELES, SENALES, porPar } from './colusion';

/** El semáforo y, por cada par de empresas, la evidencia exacta de cada señal. */
@Component({
  selector: 'app-colusion-resultado',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let r = resultado();
    <p class="nivel {{ r.nivel }}">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"
           stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <circle cx="12" cy="12" r="9"/>
        <path [attr.d]="niveles[r.nivel].icono"/>
      </svg>
      {{ niveles[r.nivel].titulo }}
    </p>
    @if (pares().length) {
      <ul class="plain pares">
        @for (p of pares(); track $index) {
          <li>
            <h3>{{ p.par[0] }} <span class="muted">y</span> {{ p.par[1] }}
              <small class="muted">· {{ p.senales.length }} {{ p.senales.length === 1 ? 'señal' : 'señales' }}</small></h3>
            <dl>
              @for (s of p.senales; track s.tipo) {
                <div><dt>{{ senales[s.tipo] ?? s.tipo }}</dt><dd>{{ s.evidencia }}</dd></div>
              }
            </dl>
          </li>
        }
      </ul>
    } @else {
      <p class="muted small">Verde no garantiza que no haya acuerdo: solo que estas cuatro pruebas no encontraron nada.</p>
    }
    @if (r.huella) {
      <p class="muted small">Comparación {{ r.id }} sellada en la auditoría. Huella de la evidencia:
        <span class="mono">{{ r.huella.slice(0, 16) }}…</span></p>
    }
  `,
  styles: `
    :host { display: block; }
    .pares { display: grid; gap: .75rem; margin: .75rem 0; }
    .pares li { border-top: 1px solid var(--line); padding-top: .6rem; }
    h3 { margin: 0 0 .35rem; font-size: .9375rem; font-weight: 500; overflow-wrap: anywhere; }
    dl { display: grid; gap: .35rem; margin: 0; }
    dt { font: 500 .6875rem/1.4 var(--mono); text-transform: uppercase; letter-spacing: .06em; color: var(--muted); }
    dd { margin: 0; overflow-wrap: anywhere; }
    p:last-child { margin-bottom: 0; }
  `,
})
export class ColusionResultado {
  readonly resultado = input.required<Comparacion>();
  readonly niveles = NIVELES;
  readonly senales = SENALES;
  readonly pares = computed(() => porPar(this.resultado().senales));
}
