import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';

import { Api, apiError } from '../../core/api';
import { pesos } from '../../core/pesos';
import { Reputacion, ReputacionProveedor } from './reputacion';

interface Resultado {
  pasos: { tipo: string; rol: string; accion: string; resultado: string }[];
  puntajeAntes: number;
  puntajeDespues: number;
  maximoAntes: number | null;
  maximoDespues: number | null;
  bloqueado: boolean;
  cabe: boolean;
  regla: string | null;
  mensaje: string;
  faltante: number;
  bloque: { id: number; contenido: string; hash: string } | null;
  cadenaIntegra: boolean;
  informe: Reputacion;
}

/**
 * Tres familias contestan mal y el cupo del proveedor baja antes de su próximo contrato.
 * Corre en un simulacro que se revierte (POST /demo/reputacion): no toca la emergencia real.
 */
@Component({
  selector: 'app-voz-comunidad',
  imports: [ReputacionProveedor],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <p>Tres familias de tres entregas distintas contestan la llamada: no llegó, llegó la mitad, llegó otra marca. Mira
      cómo baja el cupo del proveedor antes de su próximo contrato. Corre en un simulacro que se borra al terminar.</p>
    <button type="button" (click)="correr()" [disabled]="corriendo()">{{ corriendo() ? 'Corriendo…' : 'Simular' }}</button>
    <div role="alert">
      @if (error(); as mensaje) {
        <p class="notice bad">{{ mensaje }}</p>
      }
    </div>
    <div role="status">
      @if (resultado(); as r) {
        <ol class="pasos">
          @for (p of r.pasos; track $index) {
            <li [class.bad]="p.tipo === 'freno'"><strong>{{ p.accion }}</strong><br><small>{{ p.resultado }}</small></li>
          }
        </ol>
        <app-reputacion [nit]="r.informe.nit" [dada]="r.informe" />
        @if (r.bloqueado) {
          <p class="notice bad"><strong>Regla {{ r.regla }}.</strong> {{ r.mensaje }} Faltan {{ pesos(r.faltante) }}.
            @if (r.bloque; as b) { Sellado en el bloque #{{ b.id }} ({{ b.hash.slice(0, 12) }}…). }</p>
        }
      }
    </div>
  `,
  styles: `
    .pasos { padding-left: 1.2rem; font-size: var(--t-small); }
    .pasos li { margin-bottom: .3rem; }
  `,
})
export class VozComunidad {
  private readonly api = inject(Api);
  readonly pesos = pesos;
  readonly corriendo = signal(false);
  readonly error = signal('');
  readonly resultado = signal<Resultado | null>(null);

  async correr(): Promise<void> {
    this.corriendo.set(true);
    this.error.set('');
    try {
      this.resultado.set(await this.api.post<Resultado>('/demo/reputacion', {}));
    } catch (err) {
      this.error.set(`No corrió la simulación: ${apiError(err)}.`);
    } finally {
      this.corriendo.set(false);
    }
  }
}
