import { ChangeDetectionStrategy, Component, OnDestroy, OnInit, computed, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import * as L from 'leaflet';

import { Api, apiError } from '../../core/api';
import { cortar } from '../../core/paginas';
import { Paginador } from '../../shared/paginador';
import { AlertaAyuda, Cobertura, ESTADOS, ORDEN_ESTADOS, TIPOS, lugar } from './beneficiarios';
import { aproximar, verConteo } from '../../core/conteo';
import { datosReales } from '../../core/sesion';

const NUMERO = new Intl.NumberFormat('es-CO', { maximumFractionDigits: 2 });

/**
 * Capa del geovisor: zonas con ayuda de más o de menos frente a sus hogares afectados, y su tabla
 * equivalente (R12). Se monta sobre el mapa de /geo sin tocar sus círculos de contratos.
 * Si el módulo beneficiarios está apagado, la API responde 404 y la sección lo dice.
 */
@Component({
  selector: 'app-cobertura-ayuda',
  imports: [Paginador, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    :host { display: block; }
    .filtros { display: flex; flex-wrap: wrap; gap: .5rem 1.25rem; align-items: center; margin-bottom: .75rem; font-size: var(--t-small); }
    .filtros label { display: flex; align-items: center; gap: .5rem; }
    .filtros select, .filtros input { width: auto; }
    .filtros a { margin-left: auto; }
    .leyenda { display: flex; flex-wrap: wrap; gap: .4rem 1rem; margin: 0 0 .75rem; padding: 0; list-style: none; font-size: var(--t-small); }
    .leyenda li { display: flex; align-items: center; gap: .4rem; }
    .signo { display: inline-grid; place-items: center; width: 1.25rem; height: 1.25rem; border-radius: 50%; font-weight: 700;
             font-size: .8rem; line-height: 1; color: #fff; border: 2px solid #fff; box-shadow: 0 0 0 1px #0e0e0e55; }
    .signo.claro { color: #17191b; }
    td small { display: block; color: var(--muted); }
    .alertas { margin: .75rem 0 0; padding-left: 1.1rem; font-size: var(--t-small); }
  `,
  template: `
    <section class="card" aria-labelledby="p-cobertura">
      <div class="filtros">
        <label>Ayuda
          <select #tipo (change)="tipoAyuda.set(tipo.value)">
            @for (t of tipos; track t[0]) {
              <option [value]="t[0]" [selected]="t[0] === tipoAyuda()">{{ t[1] }}</option>
            }
            <option value="">Todas juntas</option>
          </select>
        </label>
        <label><input #capa type="checkbox" [checked]="enMapa()" (change)="enMapa.set(capa.checked)"> Ver en el mapa</label>
        <a class="link" routerLink="/entregas">Registrar entregas</a>
      </div>

      <ul class="leyenda" aria-label="Convenciones del mapa">
        @for (e of ordenEstados; track e) {
          <li><span class="signo" [class.claro]="e === 'sin_dato' || e === 'equilibrada'" [style.background]="estados[e].color" aria-hidden="true">{{ estados[e].signo }}</span>{{ estados[e].nombre }}</li>
        }
      </ul>

      @if (error(); as mensaje) {
        <p class="notice">{{ mensaje }} <button type="button" class="link" (click)="cargar()">Reintentar</button></p>
      } @else if (zonas().length) {
        @if (sinteticas()) {
          <p class="notice">Datos simulados.</p>
        }
        <div class="tabla-marco" tabindex="0" role="region" aria-labelledby="p-cobertura">
          <table>
            <thead>
              <tr>
                <th scope="col">Zona</th><th scope="col">Estado</th><th scope="col" class="num">Hogares afectados</th>
                <th scope="col" class="num">Entregas</th><th scope="col" class="num">Hogares atendidos</th>
                <th scope="col" class="num">Con la misma ayuda de 2+ actores</th><th scope="col" class="num">Ayudas por hogar</th>
              </tr>
            </thead>
            <tbody>
              @for (z of hoja().filas; track z.divipola + z.zona) {
                <tr>
                  <td>{{ z.zona || 'Todo el municipio' }}<small>{{ z.municipio }} · {{ z.divipola }}</small></td>
                  <td><span class="signo" [class.claro]="z.estado === 'sin_dato' || z.estado === 'equilibrada'" [style.background]="estados[z.estado].color" aria-hidden="true">{{ estados[z.estado].signo }}</span>
                    {{ estados[z.estado].nombre }}</td>
                  <td class="num">{{ z.hogares === null ? 'Sin dato' : numero(z.hogares) }}</td>
                  <td class="num">{{ verConteo(z.entregas) }}</td>
                  <td class="num">{{ verConteo(z.atendidos) }}</td>
                  <td class="num" [class.bad]="aproximar(z.duplicados) > 0">{{ verConteo(z.duplicados) }}</td>
                  <td class="num">{{ z.indice === null ? '—' : numero(z.indice) }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        <app-paginador nombre="zonas" [hoja]="hoja()" [total]="zonas().length" [(pagina)]="pagina" [(porPagina)]="porPagina" />
        @if (alertas().length) {
          <ul class="alertas" aria-label="Alertas de ayuda duplicada">
            @for (a of alertas(); track a.id) {
              <li><strong>Ayuda duplicada</strong>: {{ a.beneficiarios }} hogares de {{ a.municipio }} recibieron {{ tipoNombre(a.tipoAyuda) }}
                de {{ a.actores.join(', ') }} en menos de {{ a.ventanaDias }} días.</li>
            }
          </ul>
        }
      } @else if (cargado()) {
        <p class="empty">{{ datosReales() ? 'Aún no hay zonas ni entregas reales: las registran los actores en Entregas.' : 'Todavía no hay zonas ni entregas registradas.' }}</p>
      } @else {
        <p class="empty" role="status">Cargando…</p>
      }
    </section>
  `,
})
export class CoberturaAyuda implements OnInit, OnDestroy {
  private readonly api = inject(Api);

  /** El mapa del geovisor; mientras no exista, solo se ve la tabla. */
  readonly mapa = input<L.Map | undefined>(undefined);

  readonly estados = ESTADOS;
  readonly ordenEstados = ORDEN_ESTADOS;
  readonly tipos = Object.entries(TIPOS);
  readonly numero = (n: number): string => NUMERO.format(n);
  readonly verConteo = verConteo;
  readonly aproximar = aproximar;
  readonly tipoNombre = (t: string): string => (TIPOS[t] ?? t).toLowerCase();

  readonly tipoAyuda = signal('mercado');
  readonly enMapa = signal(true);
  readonly zonas = signal<Cobertura[]>([]);
  readonly pagina = signal(1);
  readonly porPagina = signal(10);
  readonly hoja = computed(() => cortar(this.zonas(), this.pagina(), this.porPagina()));
  readonly alertas = signal<AlertaAyuda[]>([]);
  readonly cargado = signal(false);
  readonly error = signal('');
  readonly datosReales = datosReales;
  readonly sinteticas = computed(() => this.zonas().some((z) => z.sintetica));

  private readonly capa = L.layerGroup();

  constructor() {
    effect(() => {
      this.tipoAyuda();
      void this.cargar();
    });
    effect(() => this.pintar(this.mapa(), this.zonas(), this.enMapa()));
  }

  ngOnInit(): void {
    void this.cargarAlertas();
  }

  ngOnDestroy(): void {
    this.capa.remove();
  }

  async cargar(): Promise<void> {
    const tipo = this.tipoAyuda();
    try {
      const zonas = await this.api.get<Cobertura[]>('/beneficiarios/cobertura', tipo ? { tipo } : {});
      if (tipo !== this.tipoAyuda()) return;   // ya pidieron otra ayuda
      this.zonas.set(zonas);
      this.error.set('');
    } catch (err) {
      if (tipo !== this.tipoAyuda()) return;
      this.error.set(`No se pudo leer la cobertura de ayuda: ${apiError(err)}.`);
    }
    this.cargado.set(true);
  }

  private async cargarAlertas(): Promise<void> {
    try {
      this.alertas.set(await this.api.get<AlertaAyuda[]>('/beneficiarios/alertas'));
    } catch {
      // La tabla ya muestra el error de conexión.
    }
  }

  /** Un círculo por zona con su signo adentro; el tamaño sigue a los hogares afectados. */
  private pintar(mapa: L.Map | undefined, zonas: Cobertura[], visible: boolean): void {
    this.capa.clearLayers();
    if (!mapa || !visible) {
      this.capa.remove();
      return;
    }
    for (const z of zonas) {
      if (z.lat === null || z.lon === null) {
        continue;
      }
      const e = ESTADOS[z.estado];
      const lado = Math.round(22 + 14 * Math.min(1, Math.sqrt((z.hogares ?? 10) / 60)));
      const claro = z.estado === 'sin_dato' || z.estado === 'equilibrada';
      const icono = L.divIcon({
        className: '',
        iconSize: [lado, lado],
        html: `<span style="display:grid;place-items:center;width:${lado}px;height:${lado}px;border-radius:50%;`
          + `background:${e.color};color:${claro ? '#17191b' : '#fff'};border:2px solid #fff;box-shadow:0 0 0 1px #0e0e0e88;`
          + `font:700 ${Math.round(lado / 2)}px/1 system-ui,sans-serif">${e.signo}</span>`,
      });
      L.marker([z.lat, z.lon], { icon: icono, keyboard: false })
        .bindTooltip(() => this.ficha(z), { direction: 'top', offset: [0, -lado / 2] })
        .addTo(this.capa);
    }
    this.capa.addTo(mapa);
  }

  /** Con textContent: los nombres de zona los escribe una persona. */
  private ficha(z: Cobertura): HTMLElement {
    const caja = document.createElement('div');
    const lineas: [string, string][] = [
      ['strong', lugar(z)],
      ['span', ESTADOS[z.estado].nombre + (z.indice === null ? '' : ` · ${NUMERO.format(z.indice)} por hogar`)],
      ['span', `${verConteo(z.entregas)} entregas · ${z.hogares === null ? 'sin dato de' : NUMERO.format(z.hogares)} hogares afectados`],
      ...(aproximar(z.duplicados) ? [['span', `${verConteo(z.duplicados)} hogares con la misma ayuda de 2+ actores`] as [string, string]] : []),
      ...(z.sintetica ? [['span', 'Dato simulado'] as [string, string]] : []),
    ];
    for (const [etiqueta, texto] of lineas) {
      const linea = document.createElement(etiqueta);
      linea.textContent = texto;
      linea.style.display = 'block';
      caja.append(linea);
    }
    return caja;
  }
}
