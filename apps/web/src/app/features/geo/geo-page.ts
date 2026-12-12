import { AfterViewInit, ChangeDetectionStrategy, Component, ElementRef, OnDestroy, computed, effect, inject, signal, viewChild } from '@angular/core';
import * as L from 'leaflet';

import { Api, apiError } from '../../core/api';
import { Gasto } from '../../core/gasto';
import { Municipio, cargarMunicipios, ubicador } from '../../core/municipios';
import { pesos } from '../../core/pesos';
import { Cupo } from '../cupo/cupo.service';

interface ContratoSecop {
  id_contrato: string;
  entidad: string | null;
  proveedor: string | null;
  objeto: string | null;
  valor: number | null;
  municipio: string | null;
  departamento: string | null;
  url: string | null;
}

/** Un contrato de cualquiera de las dos fuentes, ya listo para el mapa y la tabla. */
interface Punto {
  clave: string;
  quien: string;
  proveedor: string;
  objeto: string;
  valor: number;
  lugar: string;
  detalle: string;
  alerta: boolean;
  url: string | null;
  donde: Municipio | undefined;
}

const PAGINA = 200;
const FILAS = 50;
const ESTADOS = { aceptada: 'Aceptado', revision: 'En revisión', bloqueada: 'Bloqueado', rechazada: 'Rechazado', anulada: 'Anulada' };

@Component({
  selector: 'app-geo-page',
  templateUrl: './geo-page.html',
  styles: `
    .mapa { height: min(34rem, 65vh); width: 100%; border-radius: var(--r-control); }
    :host ::ng-deep .leaflet-container { background: var(--hover); font: inherit; }
    :host ::ng-deep .leaflet-control-layers input { width: auto; margin-right: .4rem; }
    .nota { margin: .75rem 0 0; }
    :host ::ng-deep .leaflet-popup-content { max-height: 14rem; overflow: auto; overflow-wrap: anywhere; }
    :host ::ng-deep .leaflet-popup-content p { margin: .35rem 0 0; }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GeoPage implements AfterViewInit, OnDestroy {
  private readonly api = inject(Api);
  private readonly cupo = inject(Cupo);
  private readonly gasto = inject(Gasto);
  private readonly contenedor = viewChild.required<ElementRef<HTMLDivElement>>('mapa');

  readonly pesos = pesos;
  readonly filtro = signal('');
  readonly soloAlertas = signal(false);
  readonly cargado = signal(false);
  readonly error = signal('');
  readonly errorSecop = signal('');
  private readonly secop = signal<ContratoSecop[]>([]);
  private readonly municipios = signal<Municipio[]>([]);
  private readonly ubicar = computed(() => ubicador(this.municipios()));

  private readonly propios = computed<Punto[]>(() => {
    const conAlerta = new Set(this.gasto.alertas().filter((a) => a.estado === 'abierta').map((a) => a.asignacionId));
    const rubros = new Map(this.cupo.cuadre()?.rubros.map((r) => [r.id, r.nombre]));
    const actores = new Map(this.cupo.actores().map((a) => [a.id, a.nombre]));
    return this.cupo.asignaciones().map((a) => ({
      clave: `a${a.id}`, quien: actores.get(a.actorId) ?? '', proveedor: a.proveedor, objeto: a.item, valor: a.valor,
      lugar: a.municipio, detalle: `${rubros.get(a.rubroId) ?? ''}, ${ESTADOS[a.estado].toLowerCase()}`,
      alerta: conAlerta.has(a.id), url: null, donde: this.ubicar()(a.municipio),
    }));
  });

  private readonly publicos = computed<Punto[]>(() => this.secop().map((c) => ({
    clave: c.id_contrato, quien: c.entidad ?? 'Entidad sin nombre', proveedor: c.proveedor ?? 'Sin proveedor',
    objeto: c.objeto ?? 'Sin objeto', valor: Number(c.valor ?? 0),
    lugar: [c.municipio, c.departamento].filter(Boolean).join(', ') || 'Sin municipio', detalle: 'SECOP', alerta: false,
    url: c.url?.startsWith('https://') ? c.url : null, donde: this.ubicar()(c.municipio, c.departamento),
  })));

  readonly capas = computed(() => [
    { id: 't-propios', titulo: 'Contratos de la plataforma', ...this.resumir(this.propios()) },
    { id: 't-secop', titulo: 'Contratos del sismo en SECOP I y II', ...this.resumir(this.publicos()) },
  ]);

  private mapa?: L.Map;
  private readonly grupos = [L.layerGroup(), L.layerGroup()];

  constructor() {
    effect(() => this.capas().forEach((capa, i) => this.pintar(this.grupos[i], capa.puntos, i === 0)));
  }

  ngAfterViewInit(): void {
    this.mapa = L.map(this.contenedor().nativeElement).setView([4.8, -75.2], 7);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 19, attribution: '© OpenStreetMap' }).addTo(this.mapa);
    // SECOP va primero para que los contratos propios queden encima.
    [...this.grupos].reverse().forEach((g) => g.addTo(this.mapa!));
    L.control.layers(undefined, { 'Plataforma (azul)': this.grupos[0], 'SECOP (gris)': this.grupos[1] }, { collapsed: false }).addTo(this.mapa);
    void this.cargar();
  }

  ngOnDestroy(): void {
    this.mapa?.remove();
  }

  async cargar(): Promise<void> {
    try {
      const [municipios] = await Promise.all([cargarMunicipios(), this.cupo.cargar(), this.gasto.cargarAlertas()]);
      this.municipios.set(municipios);
      this.cargado.set(true);
      this.error.set('');
    } catch (err) {
      this.error.set(`No se pudieron leer los contratos: ${apiError(err)}.`);
    }
    try {
      const todos: ContratoSecop[] = [];
      let pagina: ContratoSecop[];
      do {
        pagina = (await this.api.get<{ contratos: ContratoSecop[] }>('/analisis/sismo', { limit: PAGINA, offset: todos.length })).contratos;
        todos.push(...pagina);
      } while (pagina.length === PAGINA);
      this.secop.set(todos);
      this.errorSecop.set('');
    } catch (err) {
      this.errorSecop.set(`No se pudieron leer los contratos de SECOP: ${apiError(err)}.`);
    }
  }

  private resumir(todos: Punto[]) {
    const buscado = this.filtro().trim().toLowerCase();
    const puntos = todos.filter((p) => (!this.soloAlertas() || p.alerta)
      && `${p.quien} ${p.proveedor} ${p.objeto} ${p.lugar} ${p.detalle}`.toLowerCase().includes(buscado));
    return { puntos, filas: puntos.slice(0, FILAS), sinUbicar: puntos.filter((p) => !p.donde).length };
  }

  /** Un círculo por municipio. El área crece con el valor; el borde punteado marca que hay una alerta. */
  private pintar(grupo: L.LayerGroup, puntos: Punto[], propio: boolean): void {
    grupo.clearLayers();
    const lugares = new Map<Municipio, Punto[]>();
    for (const p of puntos) {
      if (p.donde) {
        lugares.set(p.donde, [...(lugares.get(p.donde) ?? []), p]);
      }
    }
    const valores = [...lugares].map(([lugar, suyos]) => ({ lugar, suyos, valor: suyos.reduce((suma, p) => suma + p.valor, 0) }));
    const maximo = Math.max(1, ...valores.map((v) => v.valor));
    for (const { lugar, suyos, valor } of valores) {
      const alerta = suyos.some((p) => p.alerta);
      L.circleMarker([lugar[2], lugar[3]], {
        radius: 6 + 16 * Math.sqrt(valor / maximo), color: propio ? '#1d5fbf' : '#4a5160',
        weight: alerta ? 4 : 2, dashArray: alerta ? '5 5' : undefined, fillOpacity: .3,
      }).bindPopup(() => this.ficha(lugar, suyos, valor)).addTo(grupo);
    }
  }

  /** Con textContent: lo que viene de SECOP nunca se interpreta como HTML. */
  private ficha(lugar: Municipio, puntos: Punto[], valor: number): HTMLElement {
    const caja = document.createElement('div');
    const linea = (texto: string, etiqueta = 'p') => {
      const e = document.createElement(etiqueta);
      e.textContent = texto;
      caja.append(e);
    };
    linea(`${lugar[0]}, ${lugar[1]}`, 'strong');
    linea(`${puntos.length} ${puntos.length === 1 ? 'contrato' : 'contratos'} por ${pesos(valor)}`);
    for (const p of puntos.slice(0, 5)) {
      linea(`${p.objeto.slice(0, 140)}. ${p.proveedor}, ${pesos(p.valor)}${p.alerta ? '. Con alerta abierta' : ''}`);
    }
    if (puntos.length > 5) {
      linea(`Y ${puntos.length - 5} más en la tabla.`);
    }
    return caja;
  }
}
