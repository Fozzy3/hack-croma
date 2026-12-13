import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';

import { Api, apiError } from '../../core/api';
import { pesos, porcentaje } from '../../core/pesos';
import { FotoCuadre, ahoraEnBogota, fechaLegible } from './cuadre-fecha';

/**
 * «Ver el cuadre como estaba el…»: reconstruye topes, compromisos, asignado, facturado, pagado y saldos de cualquier
 * instante desde la historia de la plataforma (GET /cupo/cuadre?fecha=). Solo lectura: no cambia el cuadre de hoy.
 */
@Component({
  selector: 'app-cuadre-en-fecha',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    .fecha-campos { flex-wrap: wrap; align-items: flex-end; gap: .75rem; }
    .fecha-campos .campos { flex: 0 1 16rem; }
    .cifras-fecha { display: flex; flex-wrap: wrap; gap: .25rem 1.5rem; margin: .75rem 0; }
    .cifras-fecha div { display: flex; gap: .4rem; }
    .cifras-fecha dd { margin: 0; font-weight: 600; }
  `,
  template: `
    <section class="card" aria-labelledby="t-cuadre-fecha">
      <div class="card-head"><h2 id="t-cuadre-fecha">Ver el cuadre como estaba el…</h2></div>
      <form class="row fecha-campos" (submit)="ver($event)">
        <div class="campos">
          <label>
            Fecha y hora (Bogotá)
            <input type="datetime-local" [max]="maximo" [value]="fecha()" (change)="fecha.set($any($event.target).value)" />
          </label>
        </div>
        <button [disabled]="cargando() || !fecha()">{{ cargando() ? 'Reconstruyendo…' : 'Ver' }}</button>
        @if (foto()) {
          <button type="button" class="link" (click)="cerrar()">Cerrar</button>
        }
      </form>
      <p class="small muted">Se reconstruye con la historia de la plataforma: cada cambio de compromisos, rubros,
        asignaciones y facturas queda guardado con su hora. No cambia nada del cuadre de hoy.</p>

      <div role="alert">
        @if (error(); as mensaje) {
          <p class="notice bad">{{ mensaje }}</p>
        }
      </div>

      @if (foto(); as f) {
        <div role="status" aria-live="polite">
          <p><strong>Así estaba el {{ legible(fechaVista()) }}.</strong>
            @if (f.ultimoBloque; as b) {
              <span class="small muted">Último bloque de la cadena hasta ese momento: #{{ b.id }} ({{ b.hash.slice(0, 12) }}…).</span>
            }
          </p>
          @if (!f.exacto && f.nota) {
            <p class="notice">{{ f.nota }}</p>
          }
        </div>
        <dl class="cifras-fecha">
          <div><dt>Total comprometido y verificado</dt><dd>{{ pesos(f.cuadre.total) }}</dd></div>
          <div><dt>Reserva sin repartir</dt><dd>{{ porcentaje(f.cuadre.reservaPb) }}</dd></div>
        </dl>
        <div class="tabla-marco">
          <table>
            <caption class="sr-only">Rubros como estaban en la fecha elegida</caption>
            <thead>
              <tr>
                <th scope="col">Rubro</th>
                <th scope="col" class="num">Tope</th>
                <th scope="col" class="num">Asignado</th>
                <th scope="col" class="num">Facturado</th>
                <th scope="col" class="num">Pagado</th>
                <th scope="col" class="num">Disponible</th>
              </tr>
            </thead>
            <tbody>
              @for (r of f.cuadre.rubros; track r.id) {
                <tr>
                  <td>{{ r.nombre }} <small>{{ porcentaje(r.porcentajePb) }}</small></td>
                  <td class="num">{{ pesos(r.tope) }}</td>
                  <td class="num">{{ pesos(r.asignado) }}</td>
                  <td class="num">{{ pesos(r.facturado) }}</td>
                  <td class="num">{{ pesos(r.pagado) }}</td>
                  <td class="num">{{ pesos(r.disponible) }}
                    @if (r.excedente > 0) {
                      <small class="bad">Excedido en {{ pesos(r.excedente) }}</small>
                    }
                  </td>
                </tr>
              } @empty {
                <tr><td colspan="6" class="empty">Todavía no había rubros.</td></tr>
              }
            </tbody>
          </table>
        </div>
        <div class="tabla-marco">
          <table>
            <caption class="sr-only">Actores como estaban en la fecha elegida</caption>
            <thead>
              <tr>
                <th scope="col">Actor</th>
                <th scope="col" class="num">Comprometido</th>
                <th scope="col" class="num">Asignado</th>
                <th scope="col" class="num">Saldo</th>
              </tr>
            </thead>
            <tbody>
              @for (a of f.actores; track a.id) {
                <tr>
                  <td>{{ a.nombre }} <small>{{ a.tipo }}</small></td>
                  <td class="num">{{ pesos(a.comprometido) }}</td>
                  <td class="num">{{ pesos(a.asignado) }}</td>
                  <td class="num">{{ pesos(a.saldo) }}</td>
                </tr>
              } @empty {
                <tr><td colspan="4" class="empty">Todavía no había actores.</td></tr>
              }
            </tbody>
          </table>
        </div>
      }
    </section>
  `,
})
export class CuadreEnFecha {
  private readonly api = inject(Api);

  readonly pesos = pesos;
  readonly porcentaje = porcentaje;
  readonly legible = fechaLegible;
  readonly maximo = ahoraEnBogota();

  readonly fecha = signal(ahoraEnBogota());
  readonly fechaVista = signal('');
  readonly foto = signal<FotoCuadre | null>(null);
  readonly cargando = signal(false);
  readonly error = signal('');

  async ver(evento: Event): Promise<void> {
    evento.preventDefault();
    const fecha = this.fecha();
    this.cargando.set(true);
    this.error.set('');
    try {
      this.foto.set(await this.api.get<FotoCuadre>('/cupo/cuadre', { fecha }));
      this.fechaVista.set(fecha);
    } catch (err) {
      this.foto.set(null);
      this.error.set(`No se pudo reconstruir: ${apiError(err)}.`);
    } finally {
      this.cargando.set(false);
    }
  }

  cerrar(): void {
    this.foto.set(null);
    this.error.set('');
  }
}
