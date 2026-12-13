import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';

import { Api, apiError } from '../../core/api';
import { pesos } from '../../core/pesos';

/** Lo que devuelve GET /proveedores/{nit}/reputacion. `maximo` null = la reputación no recorta nada. */
export interface Reputacion {
  proveedorId: number;
  nit: string;
  razonSocial: string;
  puntaje: number;
  factorPb: number;
  critica: boolean;
  base: number | null;
  maximo: number | null;
  mensaje: string | null;
  reportes: Record<string, number>;
  curva: { fecha: string; puntaje: number }[];
  eventos: { id: number; origen: string; tipo: string; delta: number; puntaje: number; detalle: string; creadoEn: string }[];
}

const ANCHO = 320;
const ALTO = 120;
const MARGEN = 8;

/** Los puntos de la curva en el SVG: un paso por evento (el tiempo real se lee en la lista). */
export function trazo(curva: { puntaje: number }[]): { x: number; y: number }[] {
  const n = Math.max(1, curva.length - 1);
  return curva.map((p, i) => ({
    x: MARGEN + (i * (ANCHO - 2 * MARGEN)) / n,
    y: MARGEN + ((100 - p.puntaje) * (ALTO - 2 * MARGEN)) / 100,
  }));
}

export function altura(puntaje: number): number {
  return MARGEN + ((100 - puntaje) * (ALTO - 2 * MARGEN)) / 100;
}

/**
 * La curva de reputación del proveedor y el ajuste automático de su cupo. La alimentan las respuestas de las
 * llamadas y los reportes ciudadanos; cada cambio está sellado en la cadena.
 */
@Component({
  selector: 'app-reputacion',
  imports: [DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (error(); as mensaje) {
      <p class="notice bad" role="alert">{{ mensaje }}</p>
    }
    @if (datos(); as r) {
      <figure class="reputacion">
        <svg [attr.viewBox]="'0 0 ' + ancho + ' ' + alto" role="img" width="100%"
             [attr.aria-label]="'Reputación de ' + r.razonSocial + ': ' + r.puntaje + ' de 100 tras ' + r.eventos.length + ' eventos'">
          <rect [attr.x]="0" [attr.y]="altura(80)" [attr.width]="ancho" [attr.height]="altura(50) - altura(80)" class="zona-media" />
          <rect [attr.x]="0" [attr.y]="altura(50)" [attr.width]="ancho" [attr.height]="alto - altura(50)" class="zona-critica" />
          <line [attr.x1]="0" [attr.x2]="ancho" [attr.y1]="altura(80)" [attr.y2]="altura(80)" class="umbral" />
          <line [attr.x1]="0" [attr.x2]="ancho" [attr.y1]="altura(50)" [attr.y2]="altura(50)" class="umbral" />
          <text x="4" [attr.y]="altura(80) - 3" class="etiqueta">80: sin recorte</text>
          <text x="4" [attr.y]="altura(50) - 3" class="etiqueta">50: crítico</text>
          <polyline [attr.points]="puntos()" class="linea" />
          @if (ultimo(); as u) {
            <circle [attr.cx]="u.x" [attr.cy]="u.y" r="3.5" class="punto" />
          }
        </svg>
        <figcaption>
          <strong [class.bad]="r.puntaje < 80">Reputación {{ r.puntaje }}/100</strong>
          @if (r.maximo === null) {
            — cupo sin recorte.
          } @else if (r.base !== null) {
            — cupo máximo del próximo contrato: <s>{{ pesos(r.base) }}</s> <strong>{{ pesos(r.maximo) }}</strong>
            ({{ r.factorPb / 100 }} %).
          } @else {
            — no recibe contratos.
          }
        </figcaption>
      </figure>
      @if (r.mensaje) {
        <p class="notice" [class.bad]="r.critica">{{ r.mensaje }}</p>
      }
      @if (r.eventos.length) {
        <details>
          <summary>{{ r.eventos.length }} {{ r.eventos.length === 1 ? 'evento' : 'eventos' }} (sellados en la cadena)</summary>
          <ul class="eventos">
            @for (e of r.eventos.slice(0, 12); track e.id) {
              <li><span [class.bad]="e.delta < 0">{{ e.delta > 0 ? '+' : '' }}{{ e.delta }}</span> → {{ e.puntaje }}.
                {{ e.detalle }} <small>{{ e.creadoEn | date: 'dd/MM HH:mm' }}</small></li>
            }
          </ul>
        </details>
      } @else {
        <p class="empty">Aún no hay respuestas de las familias ni reportes ciudadanos sobre sus entregas.</p>
      }
    } @else if (!error()) {
      <p class="empty" role="status">Cargando reputación…</p>
    }
  `,
  styles: `
    .reputacion { margin: 0; }
    svg { display: block; max-width: 28rem; border: 1px solid var(--line); border-radius: var(--r-control); background: var(--card); }
    .zona-media { fill: color-mix(in srgb, var(--espera) 8%, transparent); }
    .zona-critica { fill: color-mix(in srgb, var(--error) 10%, transparent); }
    .umbral { stroke: var(--control); stroke-dasharray: 3 3; stroke-width: 1; }
    .etiqueta { font-size: 9px; fill: var(--muted); }
    .linea { fill: none; stroke: var(--ink); stroke-width: 2; stroke-linejoin: round; }
    .punto { fill: var(--ink); }
    figcaption { margin-top: .4rem; }
    .eventos { margin: .4rem 0 0; padding-left: 1.1rem; font-size: var(--t-small); }
    .eventos small { color: var(--muted); }
  `,
})
export class ReputacionProveedor {
  private readonly api = inject(Api);

  /** NIT del proveedor. */
  readonly nit = input.required<string>();
  /** Si llega, se muestra esta en vez de consultarla (la demo trae la del simulacro). */
  readonly dada = input<Reputacion | null>(null);

  readonly pesos = pesos;
  readonly altura = altura;
  readonly ancho = ANCHO;
  readonly alto = ALTO;

  private readonly leida = signal<Reputacion | null>(null);
  readonly error = signal('');
  readonly datos = computed(() => this.dada() ?? this.leida());
  readonly puntos = computed(() => trazo(this.datos()?.curva ?? []).map((p) => `${p.x},${p.y}`).join(' '));
  readonly ultimo = computed(() => trazo(this.datos()?.curva ?? []).at(-1) ?? null);

  constructor() {
    effect(() => {
      const nit = this.nit();
      if (!this.dada()) {
        void this.cargar(nit);
      }
    });
  }

  async cargar(nit: string): Promise<void> {
    this.error.set('');
    try {
      this.leida.set(await this.api.get<Reputacion>(`/proveedores/${encodeURIComponent(nit)}/reputacion`));
    } catch (err) {
      this.leida.set(null);
      this.error.set(`No se pudo leer la reputación: ${apiError(err)}.`);
    }
  }
}
