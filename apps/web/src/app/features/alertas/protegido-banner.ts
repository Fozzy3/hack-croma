import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';

import { Api } from '../../core/api';
import { pesos } from '../../core/pesos';
import { enVivo } from '../../core/vivo';
import { TIPOS } from './alerta-abierta';

/** Lo que devuelve GET /alertas/protegido. */
export interface Protegido {
  pesosProtegidos: number;
  intentos: number;
  bloqueos: number;
  retenciones: number;
  porRegla: { nombre: string; intentos: number; pesos: number }[];
  porMunicipio: { nombre: string; intentos: number; pesos: number }[];
  desde: string | null;
}

const MILLONES = new Intl.NumberFormat('es-CO', { maximumFractionDigits: 1 });

/**
 * Contador del radar: pesos que una regla frenó antes del giro (bloqueados o retenidos para revisión).
 * Va en /alertas y /geo. Si la API no responde, no muestra nada: es un dato de contexto, no bloquea la página.
 */
@Component({
  selector: 'app-protegido-banner',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    :host { display: block; margin-bottom: 1rem; }
    .protegido { display: flex; flex-wrap: wrap; align-items: baseline; gap: .25rem .75rem; margin: 0; }
    .cifra { font-size: 1.35rem; font-weight: 700; }
    .reglas { margin: .4rem 0 0; font-size: var(--t-small); }
  `,
  template: `
    @if (datos(); as d) {
      @if (d.intentos > 0) {
        <section class="notice ok" role="status" aria-label="Pesos protegidos">
          <p class="protegido">
            <span class="cifra">{{ cifra() }} protegidos antes del giro</span>
            <span>en {{ d.intentos }} {{ d.intentos === 1 ? 'intento frenado' : 'intentos frenados' }}
              ({{ d.bloqueos }} {{ d.bloqueos === 1 ? 'bloqueado' : 'bloqueados' }} y {{ d.retenciones }} en revisión).</span>
          </p>
          <p class="reglas">
            @for (r of d.porRegla.slice(0, 4); track r.nombre) {
              <span>{{ nombre(r.nombre) }}: {{ r.intentos }} · {{ pesos(r.pesos) }}</span>@if (!$last) { · }
            }
            @if (d.porMunicipio.length) {
              <br>Donde más: {{ d.porMunicipio[0].nombre }} ({{ pesos(d.porMunicipio[0].pesos) }}).
            }
          </p>
        </section>
      }
    }
  `,
})
export class ProtegidoBanner implements OnInit {
  private readonly api = inject(Api);

  readonly datos = signal<Protegido | null>(null);
  readonly pesos = pesos;
  /** Las alertas tienen nombre; una regla que bloquea se busca por su código en la ayuda y en docs/reglas.md. */
  readonly nombre = (codigo: string): string => TIPOS[codigo] ?? `Regla ${codigo}`;
  readonly cifra = computed(() => {
    const valor = this.datos()?.pesosProtegidos ?? 0;
    return valor >= 1e6 ? `$${MILLONES.format(valor / 1e6)} millones` : pesos(valor);
  });

  /** En vivo: cuando la API avisa un cambio en estas áreas, se vuelve a pedir en silencio. */
  private readonly enVivo = enVivo(['alertas'], () => this.cargar());

  ngOnInit(): void {
    void this.cargar();
  }

  async cargar(): Promise<void> {
    try {
      this.datos.set(await this.api.get<Protegido>('/alertas/protegido'));
    } catch {
      this.datos.set(null);
    }
  }
}
