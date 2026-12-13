import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';

import { Api, apiError } from '../../core/api';
import { Alerta, Llamada } from '../../core/gasto';
import { DenunciaAsistida } from './denuncia-asistida';

const VEREDICTOS: Record<string, string> = {
  confirmado: 'Cuadra con la factura',
  entrega_incompleta: 'Entrega incompleta',
  atributo_distinto: 'Atributo distinto',
  no_recibio: 'No recibió',
};

const RESPUESTAS: Record<string, string> = {
  si: 'Dijo que sí (sin cantidad)',
  no: 'Dijo que no',
  incompleto: 'Dijo que menos (sin cantidad)',
  no_sabe: 'No sabe',
  no_contesta: 'No contestó',
};

interface Ronda {
  facturaId: number;
  pregunta: string;
  llamadas: Llamada[];
}

/**
 * Lo que preguntó la llamada y lo que contestaron, frente a la factura. Lo esperado solo aparece cuando ya
 * contestaron. Va en la pantalla de inicio del teléfono, nunca durante la llamada.
 */
@Component({
  selector: 'app-cotejo-panel',
  imports: [DenunciaAsistida],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    :host { display: block; text-align: left; }
    table { width: 100%; border-collapse: collapse; font-size: var(--t-small); }
    th, td { text-align: left; padding: .2rem .3rem; border-bottom: 1px solid var(--line, #ddd); vertical-align: top; }
    .mal { font-weight: 600; }
  `,
  template: `
    <details>
      <summary>Respuestas frente a la factura</summary>
      @for (r of rondas(); track r.facturaId) {
        <h2 class="small">Factura #{{ r.facturaId }}</h2>
        <p class="small muted">Pregunta: {{ r.pregunta }}</p>
        <table>
          <thead><tr><th>Familia</th><th>Esperado</th><th>Reportado</th><th>Resultado</th></tr></thead>
          <tbody>
            @for (l of r.llamadas; track l.id) {
              <tr>
                <td>{{ l.familia ?? '#' + l.id }}{{ l.simulada ? ' (simulada)' : '' }}
                  @if ((l.familiasMismoTelefono ?? 0) > 1) {
                    <br><span class="mal">Teléfono compartido con {{ l.familiasMismoTelefono! - 1 }} familia(s) más</span>
                  }
                </td>
                <td>{{ l.cantidadEsperada ?? '—' }}{{ l.atributoEsperado ? ' · ' + l.atributoTipo + ' ' + l.atributoEsperado : '' }}</td>
                <td>{{ l.cantidadReportada ?? '—' }}{{ l.atributoReportado ? ' · ' + l.atributoReportado : '' }}</td>
                <td [class.mal]="l.veredicto && l.veredicto !== 'confirmado'">{{ resultado(l) }}
                  @if (denunciable(l)) {
                    <br><button type="button" class="link" (click)="denuncia.set(l.id)">Preparar denuncia</button>
                  }
                </td>
              </tr>
            }
          </tbody>
        </table>
      } @empty {
        <p class="small muted">Todavía no hay llamadas.</p>
      }
      @if (compartidos().length) {
        <h2 class="small">Teléfonos compartidos</h2>
        <ul class="small">
          @for (a of compartidos(); track a.id) {
            <li>Factura #{{ a.facturaId }} ({{ a.estado }}): {{ a.evidencia }}</li>
          }
        </ul>
      }
      <app-denuncia-asistida [llamada]="denuncia()" />
      <button type="button" class="ghost" (click)="cargar()">Actualizar</button>
      @if (error(); as e) { <p class="notice bad small">{{ e }}</p> }
    </details>
  `,
})
export class CotejoPanel implements OnInit {
  private readonly api = inject(Api);

  readonly llamadas = signal<Llamada[]>([]);
  readonly compartidos = signal<Alerta[]>([]);
  readonly error = signal('');
  /** La llamada cuya denuncia asistida se está viendo. */
  readonly denuncia = signal<number | null>(null);

  /** Las tres rondas más recientes. */
  readonly rondas = computed<Ronda[]>(() => {
    const porFactura = new Map<number, Llamada[]>();
    for (const l of this.llamadas()) {
      porFactura.set(l.facturaId, [...(porFactura.get(l.facturaId) ?? []), l]);
    }
    return [...porFactura.entries()].slice(0, 3).map(([facturaId, llamadas]) => ({
      facturaId,
      pregunta: llamadas[0].pregunta ?? '¿Recibió la ayuda?',
      llamadas: [...llamadas].sort((a, b) => a.id - b.id),
    }));
  });

  ngOnInit(): void {
    void this.cargar();
  }

  async cargar(): Promise<void> {
    this.error.set('');
    try {
      const [llamadas, alertas] = await Promise.all([
        this.api.get<Llamada[]>('/llamadas'),
        this.api.get<Alerta[]>('/alertas'),
      ]);
      this.llamadas.set(llamadas);
      this.compartidos.set(alertas.filter((a) => a.tipo === 'telefono_compartido'));
    } catch (err) {
      this.error.set(apiError(err));
    }
  }

  /** No recibió o recibió menos: se ofrece la denuncia asistida. */
  denunciable(l: Llamada): boolean {
    return l.veredicto === 'no_recibio' || l.veredicto === 'entrega_incompleta'
      || (!l.veredicto && (l.respuesta === 'no' || l.respuesta === 'incompleto'));
  }

  resultado(l: Llamada): string {
    if (l.respuesta === null) return 'Sin contestar';
    if (l.veredicto) {
      const falta = l.veredicto === 'entrega_incompleta' && l.cantidadEsperada != null && l.cantidadReportada != null
        ? `: faltan ${l.cantidadEsperada - l.cantidadReportada}` : '';
      return VEREDICTOS[l.veredicto] + falta;
    }
    return RESPUESTAS[l.respuesta] ?? l.respuesta;
  }
}
