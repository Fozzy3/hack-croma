import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';

import { esUno, verConteo } from '../../core/conteo';
import { pesos } from '../../core/pesos';
import { datosReales } from '../../core/sesion';
import { SIN_VERIFICAR, Veeduria } from './veeduria';
import { enVivo } from '../../core/vivo';

/**
 * Alertas de la veeduría ciudadana, en /alertas. Van aparte de las alertas de control: no las resuelve el
 * revisor ni frenan pagos; dicen dónde mirar. Si el módulo está apagado, la sección no aparece.
 */
@Component({
  selector: 'app-reportes-ciudadanos',
  imports: [DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (veeduria.alertas().length) {
      <section class="card" aria-labelledby="t-ciudadanos">
        <div class="card-head"><h2 id="t-ciudadanos">Veeduría ciudadana</h2></div>
        <p class="notice">
          <strong>{{ sinVerificar }}.</strong> Llegan por el bot de Telegram con /reportar. Abren una revisión de los contratos
          del municipio; no son una acusación ni frenan pagos. No guardamos quién reporta y la ubicación va redondeada a 1 km.
          De 1 a 4 se muestra «&lt;5», para no señalar a nadie.
        </p>
        <ul class="plain">
          @for (a of veeduria.alertas(); track a.id) {
            <li class="fila">
              <div class="grow">
                <h3>{{ a.tipoNombre }} en {{ a.municipio }}<small class="muted">, {{ a.departamento }}</small></h3>
                <p>
                  <span class="badge">{{ sinVerificar }}</span>
                  {{ verConteo(a.reportes) }} {{ esUno(a.reportes) ? 'reporte' : 'reportes' }} de {{ verConteo(a.vecinos) }}
                  {{ esUno(a.vecinos) ? 'persona' : 'personas' }}. Último el {{ a.ultimoEn | date: 'dd/MM/yyyy HH:mm' }}.
                </p>
                <p class="muted">
                  {{ a.contratos }} {{ a.contratos === 1 ? 'contrato' : 'contratos' }} de la plataforma en el municipio, por {{ pesos(a.valor) }}.
                  @for (c of a.principales; track c.id) {
                    <br>{{ c.fuente === 'secop' ? 'SECOP' : 'Plataforma' }} · {{ c.objeto }} · {{ c.proveedor }} · {{ pesos(c.valor) }}
                  }
                </p>
                @for (m of a.muestras; track $index) {
                  <p class="muted"><q>{{ m }}</q></p>
                }
              </div>
            </li>
          }
        </ul>
      </section>
    } @else if (datosReales() && !error()) {
      <section class="card" aria-labelledby="t-ciudadanos">
        <div class="card-head"><h2 id="t-ciudadanos">Veeduría ciudadana</h2></div>
        <p class="empty">Aún no hay reportes ciudadanos reales. Llegan por el bot de Telegram con /reportar.</p>
      </section>
    }
  `,
})
export class ReportesCiudadanos implements OnInit {
  readonly veeduria = inject(Veeduria);
  readonly pesos = pesos;
  readonly verConteo = verConteo;
  readonly esUno = esUno;
  readonly sinVerificar = SIN_VERIFICAR;
  readonly error = signal(false);
  readonly datosReales = datosReales;

  /** En vivo: cuando la API avisa un cambio en estas áreas, se vuelve a pedir en silencio. */
  private readonly enVivo = enVivo(['proveedores', 'alertas'], () => this.veeduria.cargarAlertas());

  ngOnInit(): void {
    // Sin el módulo (404) o sin conexión, la sección simplemente no aparece.
    this.veeduria.cargarAlertas().catch(() => this.error.set(true));
  }
}
