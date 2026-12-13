import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';

import { Api, apiError, rol } from '../../core/api';
import { enVivo } from '../../core/vivo';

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

/**
 * La prueba del sorteo de a quién llamar. La selección la decide el back; aquí solo se muestra.
 */
@Component({
  selector: 'app-verificacion-panel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    :host { display: block; text-align: left; }
    code { word-break: break-all; font-size: var(--t-small); }
    ul { margin: .25rem 0; padding-left: 1.2rem; }
    .row { display: flex; gap: .5rem; flex-wrap: wrap; margin-top: 1rem; }
    summary { width: fit-content; cursor: pointer; }
    details { font-size: var(--t-small); }
  `,
  template: `
    @if (sorteo(); as s) {
      <p><strong>Sorteo #{{ s.id }}</strong>, {{ s.elegibles }} entregas.
        {{ !s.semilla ? 'Falta revelarlo.' : s.verificado ? 'Verificado en la cadena.' : 'NO verifica: revisa la auditoría.' }}</p>
      @if (s.semilla) {
        <ul>
          @for (e of s.seleccion; track e.facturaId) {
            <li>Le toca a la factura #{{ e.facturaId }}, {{ e.motivo === 'monto' ? 'por monto' : 'por sorteo' }}.</li>
          } @empty {
            <li>No le tocó a ninguna.</li>
          }
        </ul>
      }
      <details>
        <summary>Cómo comprobarlo</summary>
        <p>{{ regla() }}.</p>
        <p>Semilla SHA-256 <code>{{ s.semillaSha256 }}</code></p>
        @if (s.semilla) { <p>Semilla <code>{{ s.semilla }}</code></p> }
        @if (s.huellaPesos) {
          <p>Pesos SHA-256 <code>{{ s.huellaPesos }}</code></p>
          <ul>
            @for (e of s.entregas; track e.id) {
              <li>Factura #{{ e.id }}: peso {{ e.peso }}, {{ probabilidad(s.porcentaje, e.peso) }} %{{ e.riesgos.length ? ' (' + e.riesgos.join(', ') + ')' : '' }}</li>
            }
          </ul>
        }
      </details>
    }
    <div class="row">
      <button type="button" class="ghost" [disabled]="ocupado() || rol() !== 'coordinador'" title="Lo hace el coordinador" (click)="sortear()">Sortear a quién llamar</button>
      @if (sorteo(); as s) {
        @if (!s.semilla) {
          <button type="button" [disabled]="ocupado() || rol() !== 'supervisor'" title="Lo hace el supervisor" (click)="revelar(s.id)">Revelar</button>
        }
      }
    </div>
    @if (error(); as e) { <p class="notice bad">{{ e }}</p> }
  `,
})
export class VerificacionPanel implements OnInit {
  private readonly api = inject(Api);

  readonly rol = rol;
  readonly regla = signal('');
  readonly sorteo = signal<Sorteo | null>(null);
  readonly ocupado = signal(false);
  readonly error = signal('');

  /** En vivo: cuando la API avisa un cambio en estas áreas, se vuelve a pedir en silencio. */
  private readonly enVivo = enVivo(['llamadas'], () => this.cargar());

  ngOnInit(): void {
    void this.cargar();
  }

  probabilidad(porcentaje: number, peso: number): number {
    return Math.min(100, porcentaje * peso);
  }

  private async cargar(): Promise<void> {
    try {
      const s = await this.api.get<{ regla: string; sorteos: Sorteo[] }>('/llamadas/sorteos');
      this.regla.set(s.regla);
      this.sorteo.set(s.sorteos[0] ?? null);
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
