import { ChangeDetectionStrategy, Component, OnDestroy, OnInit, inject, signal } from '@angular/core';

import { Api, apiError } from '../../core/api';

interface Seleccion {
  facturaId: number;
  total: number;
  motivo: 'monto' | 'azar';
  puntaje: number;
  peso: number;
  /** En puntos de 10000: porcentaje × 100 × peso, hasta 10000. */
  umbral: number;
}

interface Entrega {
  id: number;
  total: number;
  /** Congelado al comprometer: multiplica la probabilidad de que le toque. */
  peso: number;
  riesgos: string[];
}

interface Sorteo {
  id: number;
  semillaSha256: string;
  semilla: string | null;
  regla: string;
  porcentaje: number;
  elegibles: number;
  huellaEntregas: string;
  huellaPesos: string | null;
  reveladoEn: string | null;
  entregas: Entrega[];
  seleccion: Seleccion[];
  verificado: boolean;
}

interface LlamadaReal {
  id: number;
  telefonoFinal: string;
  estado: 'en_curso' | 'terminada' | 'fallida';
  respuesta: string | null;
  transcripcionSha256: string | null;
  duracionSeg: number | null;
}

/**
 * Golpe 3, en breve: la prueba del sorteo de a quién llamar y la llamada telefónica real.
 * La selección y la respuesta las decide el back; aquí solo se muestran.
 */
@Component({
  selector: 'app-verificacion-panel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    :host { display: block; text-align: left; }
    code { word-break: break-all; font-size: var(--t-small); }
    ul { margin: .25rem 0; padding-left: 1.2rem; }
    .row { display: flex; gap: .5rem; flex-wrap: wrap; }
    form { display: grid; gap: .5rem; }
  `,
  template: `
    <details>
      <summary>Quién recibe la llamada y llamada real</summary>
      <h2 class="small">Sorteo verificable</h2>
      <p class="small muted">{{ regla() }}. La semilla se compromete en la cadena antes de saber a quién toca.</p>
      @if (sorteo(); as s) {
        <p class="small">Sorteo #{{ s.id }} · {{ s.elegibles }} entregas · semilla SHA-256 <code>{{ s.semillaSha256 }}</code></p>
        @if (s.huellaPesos) {
          <p class="small">Pesos de riesgo congelados al comprometer, SHA-256 <code>{{ s.huellaPesos }}</code>.
            Probabilidad = {{ s.porcentaje }} % × peso, hasta 100 %.</p>
          <ul class="small">
            @for (e of s.entregas; track e.id) {
              <li>Factura #{{ e.id }}: peso {{ e.peso }} ({{ probabilidad(s.porcentaje, e.peso) }} %){{ e.riesgos.length ? ' · ' + e.riesgos.join(', ') : '' }}</li>
            }
          </ul>
        }
        @if (s.semilla) {
          <p class="small">Semilla revelada <code>{{ s.semilla }}</code></p>
          <p class="small">{{ s.verificado ? 'Verificado: el hash coincide y el compromiso está antes en la cadena.' : 'NO verifica: revisa la auditoría.' }}</p>
          <ul class="small">
            @for (e of s.seleccion; track e.facturaId) {
              <li>Factura #{{ e.facturaId }}: {{ e.motivo === 'monto' ? 'por monto' : 'por sorteo (puntaje ' + e.puntaje + ', menor que el umbral ' + e.umbral + ' de su peso ' + e.peso + ')' }}</li>
            } @empty {
              <li>No le tocó a ninguna.</li>
            }
          </ul>
        } @else {
          <p class="small muted">Comprometido; falta que el revisor lo revele.</p>
        }
      }
      <div class="row">
        <button type="button" class="ghost" [disabled]="ocupado()" (click)="sortear()">Sortear (coordinador)</button>
        @if (sorteo(); as s) {
          @if (!s.semilla) {
            <button type="button" class="ghost" [disabled]="ocupado()" (click)="revelar(s.id)">Revelar (revisor)</button>
          }
        }
      </div>

      <h2 class="small">Llamada telefónica real</h2>
      @if (activa()) {
        <form (submit)="llamar($event)">
          <label class="small">Teléfono con indicativo <input name="telefono" required placeholder="+573001234567" autocomplete="off"></label>
          <label class="small">Llamada en vivo de la ronda (opcional) <input name="llamadaId" inputmode="numeric" autocomplete="off"></label>
          <button [disabled]="ocupado()">Llamar de verdad</button>
        </form>
      } @else {
        <p class="small muted">Apagada: se prende con LLAMADAS_REALES y las llaves de ElevenLabs (docs/llamada.md).</p>
      }
      @if (real(); as r) {
        <p class="small" role="status">Llamada #{{ r.id }} al ··{{ r.telefonoFinal }}: {{ r.estado }}
          @if (r.respuesta) { · respuesta {{ r.respuesta }} }
          @if (r.transcripcionSha256) { · transcripción <code>{{ r.transcripcionSha256 }}</code> sellada }
        </p>
      }
      @if (error(); as e) { <p class="notice bad small">{{ e }}</p> }
    </details>
  `,
})
export class VerificacionPanel implements OnInit, OnDestroy {
  private readonly api = inject(Api);

  readonly regla = signal('');
  readonly sorteo = signal<Sorteo | null>(null);
  readonly activa = signal(false);
  readonly real = signal<LlamadaReal | null>(null);
  readonly ocupado = signal(false);
  readonly error = signal('');
  private reloj = 0;

  ngOnInit(): void {
    void this.cargar();
  }

  probabilidad(porcentaje: number, peso: number): number {
    return Math.min(100, porcentaje * peso);
  }

  ngOnDestroy(): void {
    clearTimeout(this.reloj);
  }

  private async cargar(): Promise<void> {
    try {
      const [s, r] = await Promise.all([
        this.api.get<{ regla: string; sorteos: Sorteo[] }>('/llamadas/sorteos'),
        this.api.get<{ activa: boolean; llamadas: LlamadaReal[] }>('/llamadas/reales'),
      ]);
      this.regla.set(s.regla);
      this.sorteo.set(s.sorteos[0] ?? null);
      this.activa.set(r.activa);
    } catch (err) {
      this.error.set(apiError(err));
    }
  }

  sortear(): Promise<void> {
    return this.hacer(async () => this.sorteo.set(await this.api.post<Sorteo>('/llamadas/sorteos', {})));
  }

  revelar(id: number): Promise<void> {
    return this.hacer(async () => this.sorteo.set(await this.api.post<Sorteo>(`/llamadas/sorteos/${id}/revelar`, {})));
  }

  llamar(evento: Event): Promise<void> {
    evento.preventDefault();
    const datos = new FormData(evento.currentTarget as HTMLFormElement);
    const llamadaId = Number(datos.get('llamadaId')) || null;
    return this.hacer(async () => {
      this.real.set(await this.api.post<LlamadaReal>('/llamadas/reales', { telefono: String(datos.get('telefono')), llamadaId }));
      this.seguir();
    });
  }

  /** Mientras siga en curso, pregunta cada 3 s: el back consulta a ElevenLabs. */
  private seguir(): void {
    clearTimeout(this.reloj);
    const r = this.real();
    if (!r || r.estado !== 'en_curso') return;
    this.reloj = window.setTimeout(async () => {
      try {
        this.real.set(await this.api.get<LlamadaReal>(`/llamadas/reales/${r.id}`));
      } catch (err) {
        this.error.set(apiError(err));
      }
      this.seguir();
    }, 3000);
  }

  private async hacer(accion: () => Promise<void>): Promise<void> {
    this.ocupado.set(true);
    this.error.set('');
    try {
      await accion();
    } catch (err) {
      this.error.set(apiError(err));
    } finally {
      this.ocupado.set(false);
    }
  }
}
