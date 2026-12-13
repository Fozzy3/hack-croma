import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';

import { Api, apiError } from '../../core/api';
import { Alerta, Gasto, Llamada } from '../../core/gasto';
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
 * contestaron. Va en Facturas, nunca en el teléfono de quien contesta.
 */
@Component({
  selector: 'app-cotejo-panel',
  imports: [DenunciaAsistida],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    :host { display: block; text-align: left; }
    h2 { margin: 1.5rem 0 .25rem; }
    h2:first-child { margin-top: 0; }
    @media (max-width: 560px) { table { min-width: 34rem; } }
    .mal { font-weight: 600; }
  `,
  template: `
      @for (r of rondas(); track r.facturaId) {
        <h2>Factura {{ numero(r.facturaId) }}</h2>
        <p class="muted">{{ r.pregunta }}</p>
        <div class="tabla-marco"><table>
          <thead><tr><th>Familia</th><th>Esperado</th><th>Reportado</th><th>Resultado</th></tr></thead>
          <tbody>
            @for (l of r.llamadas; track l.id) {
              <tr>
                <td>{{ l.familia ?? '#' + l.id }}{{ l.simulada ? ' (simulada)' : '' }}
                  @if ((l.familiasMismoTelefono ?? 0) > 1) {
                    <br><span class="mal">Teléfono compartido con {{ l.familiasMismoTelefono! - 1 }} familia(s) más</span>
                  }
                </td>
                <td>{{ l.cantidadEsperada ?? '—' }}{{ l.atributoEsperado ? ', ' + l.atributoTipo + ' ' + l.atributoEsperado : '' }}</td>
                <td>{{ l.cantidadReportada ?? '—' }}{{ l.atributoReportado ? ', ' + l.atributoReportado : '' }}</td>
                <td [class.mal]="l.veredicto && l.veredicto !== 'confirmado'">{{ resultado(l) }}
                  @if (denunciable(l)) {
                    <br><button type="button" class="link" (click)="denuncia.set(l.id)">Preparar denuncia</button>
                  }
                </td>
              </tr>
            }
          </tbody>
        </table></div>
      } @empty {
        <p class="empty">Todavía no hay llamadas.</p>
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
      @if (error(); as e) { <p class="notice bad small">{{ e }}</p> }
  `,
})
export class CotejoPanel implements OnInit {
  private readonly api = inject(Api);
  private readonly gasto = inject(Gasto);

  readonly llamadas = this.gasto.llamadas;
  readonly numero = (id: number) => this.gasto.facturas().find((f) => f.id === id)?.numero ?? `#${id}`;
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
      const alertas = await this.api.get<Alerta[]>('/alertas');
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
