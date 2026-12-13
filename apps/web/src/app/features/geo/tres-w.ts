import { ChangeDetectionStrategy, Component, OnDestroy, computed, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import * as L from 'leaflet';

import { Api, apiError } from '../../core/api';
import { millones, pesos } from '../../core/pesos';
import { Cupo } from '../cupo/cupo.service';
import { Conteo, verConteo } from '../../core/conteo';
import { enVivo } from '../../core/vivo';

/** Una fila del 3W: quién hace qué, cuánto y cuándo. `fuente` dice si es un contrato o una entrega reportada. */
export interface Actividad3W {
  quien: string;
  tipoActor: string;
  fuente: 'asignacion' | 'entrega';
  que: string;
  item: string;
  /** En las entregas, con k-anonimato: de 1 a 4 llega «<5» (o «≥5» si se oculta para proteger otra). */
  cantidad: Conteo;
  unidad: string | null;
  valor: number | null;
  registros: number;
  enRevision: number;
  desde: string | null;
  hasta: string | null;
}

export interface Duplicada3W {
  rubro: string;
  actorPrevio: string;
  asignacionPrevia: number;
  itemPrevio: string;
  diaPrevio: string;
  actor: string;
  asignacion: number;
  item: string;
  dia: string;
  dias: number;
  alertaId: number | null;
}

export interface Municipio3W {
  municipio: string;
  departamento: string | null;
  lat: number | null;
  lon: number | null;
  actores: string[];
  valor: number;
  asignaciones: number;
  /** Con k-anonimato: de 1 a 4 llega «<5». */
  entregas: Conteo;
  desde: string | null;
  hasta: string | null;
  actividades: Actividad3W[];
  duplicadas: Duplicada3W[];
}

export interface TresW {
  desde: string | null;
  hasta: string | null;
  rubro: string | null;
  ventanaDias: number;
  municipios: Municipio3W[];
}

const NUMERO = new Intl.NumberFormat('es-CO');
const FECHA = new Intl.DateTimeFormat('es-CO', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' });
const COLOR = '#2f6f5e';
const COLOR_DUPLICADA = '#c0392b';

/**
 * Capa «Quién hace qué dónde» (3W/4W de OCHA) del geovisor: por municipio, qué actores contrataron o entregaron
 * qué, cuánto y cuándo. Marca en rojo los municipios donde dos actores compraron lo mismo (alerta
 * compra_duplicada_actores). Se monta sobre el mapa de /geo sin tocar sus otras capas; arranca apagada.
 */
@Component({
  selector: 'app-tres-w',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    :host { display: block; margin-top: 1rem; }
    .filtros { display: flex; flex-wrap: wrap; gap: .5rem 1.25rem; align-items: end; margin-bottom: .75rem; font-size: var(--t-small); }
    .filtros label { display: flex; flex-direction: column; gap: .25rem; }
    .filtros label.marca { flex-direction: row; align-items: center; gap: .5rem; }
    .filtros select, .filtros input[type='date'] { width: auto; }
    td small { display: block; color: var(--muted); }
    .dup { color: #c0392b; }
    .duplicadas { margin: .75rem 0 0; padding-left: 1.1rem; font-size: var(--t-small); }
    .signo { display: inline-block; width: .9rem; height: .9rem; border-radius: 3px; vertical-align: middle; margin-right: .35rem; }
  `,
  template: `
    <section class="card" aria-labelledby="t-tres-w">
      <div class="card-head">
        <h2 id="t-tres-w">Quién hace qué dónde</h2>
      </div>
      <p class="lead">Por municipio: qué actor (entidad u organización) contrató o entregó qué ayuda, cuánto y cuándo.
        Sale de las asignaciones de la plataforma y de las entregas reportadas. En rojo, donde dos actores compraron lo mismo
        en menos de {{ datos()?.ventanaDias ?? 30 }} días.</p>

      <div class="filtros">
        <label>Desde <input #desde type="date" [value]="filtroDesde()" (change)="filtroDesde.set(desde.value)"></label>
        <label>Hasta <input #hasta type="date" [value]="filtroHasta()" (change)="filtroHasta.set(hasta.value)"></label>
        <label>Rubro
          <select #rubro (change)="filtroRubro.set(rubro.value)">
            <option value="">Todos</option>
            @for (r of rubros(); track r) {
              <option [value]="r" [selected]="r === filtroRubro()">{{ r }}</option>
            }
          </select>
        </label>
        <label class="marca"><input #capa type="checkbox" [checked]="enMapa()" (change)="enMapa.set(capa.checked)"> Ver en el mapa</label>
      </div>
      <p class="small"><span class="signo" [style.background]="color" aria-hidden="true"></span>Municipio con actores
        <span class="signo" [style.background]="colorDuplicada" aria-hidden="true" style="margin-left:1rem"></span>Compra duplicada entre actores</p>

      @if (error(); as mensaje) {
        <p class="notice">{{ mensaje }} <button type="button" class="link" (click)="cargar()">Reintentar</button></p>
      } @else if (filas().length) {
        <div class="tabla-marco" tabindex="0" role="region" aria-labelledby="t-tres-w">
          <table>
            <thead>
              <tr>
                <th scope="col">Dónde</th><th scope="col">Quién</th><th scope="col">Qué</th>
                <th scope="col" class="num">Cuánto</th><th scope="col">Cuándo</th>
              </tr>
            </thead>
            <tbody>
              @for (f of filas(); track $index) {
                <tr>
                  <td [class.dup]="f.m.duplicadas.length > 0">{{ f.m.municipio }}<small>{{ f.m.departamento ?? 'Sin ubicar' }}</small></td>
                  <td>{{ f.a.quien }}<small>{{ f.a.tipoActor }}</small></td>
                  <td>{{ f.a.fuente === 'entrega' ? 'Entrega de ' + f.a.que : f.a.item }}
                    <small>{{ f.a.fuente === 'entrega' ? 'Reportada por el actor' : 'Rubro ' + f.a.que }}{{ f.a.enRevision ? ' · ' + f.a.enRevision + ' en revisión' : '' }}</small></td>
                  <td class="num">{{ verConteo(f.a.cantidad) }} {{ f.a.unidad ?? '' }}
                    @if (f.a.valor !== null) { <small [attr.title]="pesos(f.a.valor)">{{ millones(f.a.valor) }}</small> }</td>
                  <td>{{ rango(f.a.desde, f.a.hasta) }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        @if (duplicadas().length) {
          <ul class="duplicadas" aria-label="Compras duplicadas entre actores">
            @for (d of duplicadas(); track d.d.asignacion) {
              <li class="dup"><strong>Compra duplicada</strong> en {{ d.municipio }} (rubro {{ d.d.rubro }}):
                {{ d.d.actorPrevio }} contrató «{{ d.d.itemPrevio }}» el {{ fecha(d.d.diaPrevio) }} y {{ d.d.actor }}
                «{{ d.d.item }}» {{ d.d.dias === 0 ? 'el mismo día' : d.d.dias + ' días después' }}.
                @if (d.d.alertaId) { <a class="link" routerLink="/alertas">Alerta #{{ d.d.alertaId }}</a> }
              </li>
            }
          </ul>
        }
      } @else if (cargado()) {
        <p class="empty">No hay asignaciones ni entregas con esos filtros.</p>
      } @else {
        <p class="empty" role="status">Cargando…</p>
      }
    </section>
  `,
})
export class TresWCapa implements OnDestroy {
  private readonly api = inject(Api);
  private readonly cupo = inject(Cupo);

  /** El mapa del geovisor; mientras no exista, solo se ve la tabla. */
  readonly mapa = input<L.Map | undefined>(undefined);

  readonly pesos = pesos;
  readonly millones = millones;
  readonly color = COLOR;
  readonly colorDuplicada = COLOR_DUPLICADA;
  readonly numero = (n: number): string => NUMERO.format(n);
  readonly verConteo = verConteo;
  readonly fecha = (dia: string): string => FECHA.format(new Date(dia));

  readonly filtroDesde = signal('');
  readonly filtroHasta = signal('');
  readonly filtroRubro = signal('');
  readonly enMapa = signal(false);
  readonly datos = signal<TresW | null>(null);
  readonly cargado = signal(false);
  readonly error = signal('');

  readonly rubros = computed(() => this.cupo.cuadre()?.rubros.map((r) => r.nombre) ?? []);
  readonly filas = computed(() => (this.datos()?.municipios ?? []).flatMap((m) => m.actividades.map((a) => ({ m, a }))));
  readonly duplicadas = computed(() => (this.datos()?.municipios ?? [])
    .flatMap((m) => m.duplicadas.map((d) => ({ municipio: m.departamento ? `${m.municipio}, ${m.departamento}` : m.municipio, d }))));

  private readonly capa = L.layerGroup();

  /** En vivo: cuando la API avisa un cambio en estas áreas, se vuelve a pedir en silencio. */
  private readonly enVivo = enVivo(['cupo', 'beneficiarios'], () => this.cargar());

  constructor() {
    effect(() => {
      this.filtroDesde();
      this.filtroHasta();
      this.filtroRubro();
      void this.cargar();
    });
    effect(() => this.pintar(this.mapa(), this.datos()?.municipios ?? [], this.enMapa()));
  }

  ngOnDestroy(): void {
    this.capa.remove();
  }

  rango(desde: string | null, hasta: string | null): string {
    if (!desde) return 'Sin fecha';
    return !hasta || hasta === desde ? this.fecha(desde) : `${this.fecha(desde)} a ${this.fecha(hasta)}`;
  }

  async cargar(): Promise<void> {
    const params: Record<string, string> = {};
    if (this.filtroDesde()) params['desde'] = this.filtroDesde();
    if (this.filtroHasta()) params['hasta'] = this.filtroHasta();
    if (this.filtroRubro()) params['rubro'] = this.filtroRubro();
    try {
      this.datos.set(await this.api.get<TresW>('/geo/3w', params));
      this.error.set('');
    } catch (err) {
      this.error.set(`No se pudo leer quién hace qué dónde: ${apiError(err)}.`);
    }
    this.cargado.set(true);
  }

  /** Un cuadrado por municipio con el número de actores; rojo si hay compra duplicada. */
  private pintar(mapa: L.Map | undefined, municipios: Municipio3W[], visible: boolean): void {
    this.capa.clearLayers();
    if (!mapa || !visible) {
      this.capa.remove();
      return;
    }
    for (const m of municipios) {
      if (m.lat === null || m.lon === null) {
        continue;
      }
      const fondo = m.duplicadas.length ? COLOR_DUPLICADA : COLOR;
      const icono = L.divIcon({
        className: '',
        iconSize: [30, 30],
        html: `<span style="display:grid;place-items:center;width:30px;height:30px;border-radius:6px;background:${fondo};`
          + `color:#fff;border:2px solid #fff;box-shadow:0 0 0 1px #0e0e0e88;font:700 13px/1 system-ui,sans-serif">`
          + `${m.actores.length}</span>`,
      });
      L.marker([m.lat, m.lon], { icon: icono, keyboard: false })
        .bindTooltip(() => this.ficha(m), { direction: 'top', offset: [0, -15] })
        .addTo(this.capa);
    }
    this.capa.addTo(mapa);
  }

  /** Con textContent: actores e ítems los escribe una persona. */
  private ficha(m: Municipio3W): HTMLElement {
    const caja = document.createElement('div');
    const lineas: [string, string][] = [
      ['strong', m.departamento ? `${m.municipio}, ${m.departamento}` : m.municipio],
      ['span', `${m.actores.length} ${m.actores.length === 1 ? 'actor' : 'actores'}: ${m.actores.join(', ')}`],
      ...m.actividades.slice(0, 6).map((a): [string, string] => ['span',
        `${a.quien}: ${a.fuente === 'entrega' ? `${verConteo(a.cantidad)} entregas de ${a.que}` : `${a.item} (${millones(a.valor ?? 0)})`}`]),
      ...(m.actividades.length > 6 ? [['span', `y ${m.actividades.length - 6} más`] as [string, string]] : []),
      ...(m.duplicadas.length ? [['span', `${m.duplicadas.length} compra(s) duplicada(s) entre actores`] as [string, string]] : []),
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
