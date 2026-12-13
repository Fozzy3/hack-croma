import {
  AfterViewInit, ChangeDetectionStrategy, Component, ElementRef, OnDestroy, computed, effect, inject, linkedSignal, signal, viewChild,
} from '@angular/core';
import * as L from 'leaflet';

import { Api, apiError } from '../../core/api';
import { Campo, Lugar, Punto, coincide, encuadre, ordenar, porDia, porMunicipio, sumar } from '../../core/contratos';
import { Gasto } from '../../core/gasto';
import { Municipio, cargarMunicipios, ubicador } from '../../core/municipios';
import { cortar } from '../../core/paginas';
import { millones, pesos } from '../../core/pesos';
import { Paginador } from '../../shared/paginador';
import { Pestana, Pestanas } from '../../shared/pestanas';
import { ESTADOS as ESTADOS_AYUDA, ORDEN_ESTADOS } from '../beneficiarios/beneficiarios';
import { Cupo } from '../cupo/cupo.service';
import { Veeduria, capaReportesCiudadanos } from '../veeduria/veeduria';
import { CoberturaAyuda } from '../beneficiarios/cobertura-ayuda';
import { RendicionMunicipio } from '../rendicion/rendicion-municipio';
import { TresWCapa } from './tres-w';
import { enVivo } from '../../core/vivo';

interface ContratoSecop {
  id_contrato: string;
  entidad: string | null;
  proveedor: string | null;
  objeto: string | null;
  valor: number | null;
  municipio: string | null;
  departamento: string | null;
  fecha_firma: string | null;
  url: string | null;
}

type Fuente = 'propio' | 'secop';

/** El máximo que entrega /analisis/sismo por llamada. */
const LOTE = 200;
/** Lo que dura la reproducción completa, sin importar cuántos días haya. */
const DURACION = 9000;
const CUADRO = 75;
const ESTADOS = { aceptada: 'Aceptado', revision: 'En revisión', bloqueada: 'Bloqueado', rechazada: 'Rechazado', anulada: 'Anulado' };
const COLORES: Record<Fuente | 'alerta', string> = { propio: '#8db4d9', secop: '#f0eee6', alerta: '#f0806f' };
const FECHA = new Intl.DateTimeFormat('es-CO', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' });
const NUMERO = new Intl.NumberFormat('es-CO');

const quieto = (): boolean => matchMedia('(prefers-reduced-motion: reduce)').matches;

@Component({
  selector: 'app-geo-page',
  imports: [Paginador, Pestanas, CoberturaAyuda, RendicionMunicipio, TresWCapa],
  templateUrl: './geo-page.html',
  styleUrl: './geo-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GeoPage implements AfterViewInit, OnDestroy {
  private readonly api = inject(Api);
  private readonly cupo = inject(Cupo);
  private readonly gasto = inject(Gasto);
  private readonly veeduria = inject(Veeduria);
  private readonly contenedor = viewChild.required<ElementRef<HTMLDivElement>>('mapa');
  private readonly cajon = viewChild.required<ElementRef<HTMLElement>>('cajon');
  private readonly abrir = viewChild.required<ElementRef<HTMLElement>>('abrir');

  readonly pesos = pesos;
  readonly millones = millones;
  readonly numero = (n: number): string => NUMERO.format(n);
  readonly contratos = (n: number): string => `${NUMERO.format(n)} ${n === 1 ? 'contrato' : 'contratos'}`;
  readonly nombre = (m: Municipio): string => `${m[0]}, ${m[1]}`;
  readonly fecha = (dia: string): string => FECHA.format(new Date(dia));
  readonly estados = ESTADOS_AYUDA;
  readonly ordenEstados = ORDEN_ESTADOS;

  readonly conTabla = signal(false);
  readonly vista = signal('contratos');
  readonly pestanas: Pestana[] = [
    { id: 'contratos', nombre: 'Contratos' },
    { id: 'tresw', nombre: 'Quién hace qué' },
    { id: 'cobertura', nombre: 'Ayuda por zona' },
  ];
  readonly cargado = signal(false);
  readonly cargandoSecop = signal(true);
  readonly error = signal('');
  readonly errorSecop = signal('');

  readonly filtro = signal('');
  readonly soloAlertas = signal(false);
  private readonly verPropios = signal(true);
  private readonly verSecop = signal(true);
  readonly verReportes = signal(true);
  /** Reportes ciudadanos sin verificar; sin reportes no hay capa. */
  readonly reportes = signal<L.LayerGroup | undefined>(undefined);
  readonly elegido = signal<Municipio | undefined>(undefined);
  /** El municipio cuya rendición de cuentas se está escuchando. */
  readonly rendicion = signal<Municipio | undefined>(undefined);
  /** El municipio bajo el cursor, en la lista o en el mapa. */
  readonly senalado = signal<Municipio | undefined>(undefined);

  private readonly secop = signal<ContratoSecop[]>([]);
  private readonly municipios = signal<Municipio[]>([]);
  private readonly ubicar = computed(() => ubicador(this.municipios()));

  private readonly propios = computed<Punto[]>(() => {
    const conAlerta = new Set(this.gasto.alertas().filter((a) => a.estado === 'abierta').map((a) => a.asignacionId));
    const rubros = new Map(this.cupo.cuadre()?.rubros.map((r) => [r.id, r.nombre]));
    const actores = new Map(this.cupo.actores().map((a) => [a.id, a.nombre]));
    return this.cupo.asignaciones().map((a) => ({
      clave: `a${a.id}`, quien: actores.get(a.actorId) ?? '', proveedor: a.proveedor, objeto: a.item, valor: a.valor,
      cuenta: a.estado === 'aceptada', lugar: a.municipio, detalle: rubros.get(a.rubroId) ?? '', estado: ESTADOS[a.estado],
      firma: null, alerta: conAlerta.has(a.id), url: null, donde: this.ubicar()(a.municipio),
    }));
  });

  private readonly publicos = computed<Punto[]>(() => this.secop().map((c) => ({
    clave: c.id_contrato, quien: c.entidad ?? 'Entidad sin nombre', proveedor: c.proveedor ?? 'Sin proveedor',
    objeto: c.objeto ?? 'Sin objeto', valor: Number(c.valor ?? 0), cuenta: true,
    lugar: [c.municipio, c.departamento].filter(Boolean).join(', ') || 'Sin municipio', detalle: '', estado: '',
    firma: c.fecha_firma?.slice(0, 10) ?? null, alerta: false,
    url: c.url?.startsWith('https://') ? c.url : null, donde: this.ubicar()(c.municipio, c.departamento),
  })));

  private readonly propiosBuscados = computed(() => this.buscar(this.propios()));
  private readonly publicosBuscados = computed(() => this.buscar(this.publicos()));

  // ─── línea de tiempo ───
  /** El eje no cambia al filtrar; las barras sí, para ver cuándo contrató el municipio elegido. */
  private readonly eje = computed(() => porDia(this.publicos().map((p) => p.firma)).map((d) => d.dia));
  readonly dias = computed(() => {
    const cuenta = new Map(porDia(this.deAqui(this.publicosBuscados()).map((p) => p.firma)).map((d) => [d.dia, d.contratos]));
    const maximo = Math.max(1, ...cuenta.values());
    return this.eje().map((dia) => ({ dia, alto: 100 * (cuenta.get(dia) ?? 0) / maximo }));
  });
  /** Posición en el eje; `null` es el último día, o sea todo. */
  private readonly corte = signal<number | null>(null);
  readonly dia = computed(() => this.corte() ?? this.eje().length - 1);
  readonly hasta = computed(() => this.eje()[this.dia()]);
  readonly enMarcha = signal(false);
  private reloj?: ReturnType<typeof setInterval>;

  private readonly publicosAlDia = computed(() => {
    const hasta = this.hasta();
    return this.corte() === null ? this.publicosBuscados() : this.publicosBuscados().filter((p) => p.firma !== null && p.firma <= hasta);
  });

  // ─── mapa y panel ───
  readonly lugares = computed(() => porMunicipio(this.verPropios() ? this.propiosBuscados() : [], this.verSecop() ? this.publicosAlDia() : []));
  readonly tope = computed(() => Math.max(1, ...this.lugares().map((l) => l.propio + l.secop)));
  /** La escala sale de todos los contratos: al filtrar o reproducir, un círculo solo crece si crece su valor. */
  private readonly escala = computed(() => Math.max(1, ...porMunicipio(this.propios(), this.publicos()).map((l) => Math.max(l.propio, l.secop))));
  readonly sinUbicar = computed(() => [...(this.verPropios() ? this.propiosBuscados() : []), ...(this.verSecop() ? this.publicosAlDia() : [])]
    .filter((p) => !p.donde).length);

  readonly deLaPlataforma = computed(() => this.deAqui(this.propiosBuscados()));
  readonly deSecop = computed(() => this.deAqui(this.publicosAlDia()));
  readonly fuentes = computed(() => [
    { id: 'propio', nombre: 'Plataforma', visible: this.verPropios, puntos: this.deLaPlataforma(), cargando: !this.cargado() && !this.error(), falla: !!this.error() },
    { id: 'secop', nombre: 'SECOP', visible: this.verSecop, puntos: this.deSecop(), cargando: this.cargandoSecop(), falla: !!this.errorSecop() },
  ].map((f) => ({ ...f, valor: sumar(f.puntos), cuantos: f.puntos.length })));

  // ─── tabla ───
  readonly fuente = signal<Fuente>('propio');
  readonly orden = signal<{ campo: Campo; sentido: 1 | -1 }>({ campo: 'valor', sentido: -1 });
  readonly columnas = computed<{ campo: Campo; titulo: string }[]>(() => [
    { campo: 'objeto', titulo: 'Contrato' }, { campo: 'lugar', titulo: 'Municipio' }, { campo: 'quien', titulo: 'Quién paga' },
    this.fuente() === 'propio' ? { campo: 'estado', titulo: 'Estado' } : { campo: 'firma', titulo: 'Firma' },
    { campo: 'valor', titulo: 'Valor' },
  ]);
  readonly lista = computed(() => ordenar(this.fuente() === 'propio' ? this.deLaPlataforma() : this.deSecop(), this.orden().campo, this.orden().sentido));
  /** Cambiar el filtro o el orden vuelve a la primera página. */
  readonly pagina = linkedSignal({ source: this.lista, computation: () => 1 });
  readonly porPagina = signal(10);
  readonly hoja = computed(() => cortar(this.lista(), this.pagina(), this.porPagina()));

  private mapa?: L.Map;
  /** Para la capa de cobertura de ayuda (features/beneficiarios). */
  readonly mapaListo = signal<L.Map | undefined>(undefined);
  private readonly circulos = L.layerGroup();
  private readonly medidor = new ResizeObserver(() => this.mapa?.invalidateSize());
  private marcas = new Map<Municipio, L.CircleMarker[]>();

  /** En vivo: cuando la API avisa un cambio en estas áreas, se vuelve a pedir en silencio. */
  private readonly enVivo = enVivo(['cupo', 'alertas'], () => Promise.all([this.cupo.cargar(), this.gasto.cargarAlertas()]));

  constructor() {
    effect(() => this.pintar(this.lugares()));
    effect(() => this.resaltar());
    effect(() => {
      const capa = this.reportes();
      if (capa && this.mapa) {
        this.verReportes() ? capa.addTo(this.mapa) : capa.remove();
      }
    });
  }

  ngAfterViewInit(): void {
    this.mapa = L.map(this.contenedor().nativeElement, { zoomControl: false }).setView([4.8, -75.2], 7);
    this.mapa.attributionControl.setPrefix(false).setPosition('bottomleft');
    L.control.zoom({ position: 'topright', zoomInTitle: 'Acercar', zoomOutTitle: 'Alejar' }).addTo(this.mapa);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 19, attribution: '© OpenStreetMap' }).addTo(this.mapa);
    this.circulos.addTo(this.mapa);
    this.mapaListo.set(this.mapa);
    this.medidor.observe(this.contenedor().nativeElement);
    void this.cargar();
    void capaReportesCiudadanos(this.mapa, this.veeduria, () => !!this.mapa).then((capa) => this.reportes.set(capa));
  }

  ngOnDestroy(): void {
    clearInterval(this.reloj);
    this.medidor.disconnect();
    this.mapa?.remove();
    // Lo que llegue después (SECOP tarda) ya no tiene dónde pintarse.
    this.mapa = undefined;
  }

  async cargar(): Promise<void> {
    try {
      const [municipios] = await Promise.all([cargarMunicipios(), this.cupo.cargar(), this.gasto.cargarAlertas()]);
      this.municipios.set(municipios);
      this.cargado.set(true);
      this.error.set('');
      this.encuadrar(false);
    } catch (err) {
      this.error.set(`No se pudieron leer los contratos: ${apiError(err)}.`);
    }
    this.cargandoSecop.set(true);
    this.errorSecop.set('');
    try {
      const todos: ContratoSecop[] = [];
      let lote: ContratoSecop[];
      do {
        lote = (await this.api.get<{ contratos: ContratoSecop[] }>('/analisis/sismo', { limit: LOTE, offset: todos.length })).contratos;
        todos.push(...lote);
      } while (lote.length === LOTE);
      this.secop.set(todos);
    } catch (err) {
      this.errorSecop.set(`No se pudieron leer los contratos de SECOP: ${apiError(err)}.`);
    }
    this.cargandoSecop.set(false);
    this.encuadrar(false);
  }

  elegir(lugar: Municipio | undefined): void {
    this.elegido.set(lugar);
    if (lugar && this.mapa) {
      const zoom = Math.max(this.mapa.getZoom(), 10);
      // El municipio queda bajo el centro: encima va el globo con sus contratos de SECOP.
      const centro = this.mapa.unproject(this.mapa.project([lugar[2], lugar[3]], zoom).subtract([0, 90]), zoom);
      this.mapa.flyTo(centro, zoom, { animate: !quieto(), duration: .8 });
      this.abrirGlobo(lugar);
    } else {
      this.mapa?.closePopup();
      this.encuadrar(!quieto());
    }
  }

  ubicarEnMapa(lugar: Municipio): void {
    this.verTabla(false);
    this.elegir(lugar);
  }

  verFuente(fuente: Fuente): void {
    this.fuente.set(fuente);
    this.orden.set({ campo: 'valor', sentido: -1 });
  }

  /** La misma columna invierte el sentido. Valor y fecha empiezan por lo mayor; el texto, por la A. */
  ordenarPor(campo: Campo): void {
    this.orden.update((o) => ({ campo, sentido: o.campo === campo ? (o.sentido === 1 ? -1 : 1) : campo === 'valor' || campo === 'firma' ? -1 : 1 }));
  }

  irAlDia(dia: number): void {
    this.pausar();
    this.corte.set(dia >= this.eje().length - 1 ? null : dia);
  }

  reproducir(): void {
    if (this.enMarcha()) {
      this.pausar();
      return;
    }
    const ultimo = this.eje().length - 1;
    const paso = Math.max(1, Math.ceil(ultimo * CUADRO / DURACION));
    this.corte.update((c) => c ?? 0);
    this.enMarcha.set(true);
    this.reloj = setInterval(() => {
      const siguiente = this.dia() + paso;
      this.corte.set(siguiente >= ultimo ? null : siguiente);
      if (siguiente >= ultimo) {
        this.pausar();
      }
    }, CUADRO);
  }

  /** El foco entra con el cajón y vuelve al botón que lo abrió. */
  verTabla(abierta: boolean): void {
    this.rendicion.set(undefined);
    this.conTabla.set(abierta);
    setTimeout(() => (abierta ? this.cajon() : this.abrir()).nativeElement.focus());
  }

  private pausar(): void {
    clearInterval(this.reloj);
    this.enMarcha.set(false);
  }

  private buscar(puntos: Punto[]): Punto[] {
    return puntos.filter((p) => (!this.soloAlertas() || p.alerta) && coincide(p, this.filtro()));
  }

  private deAqui(puntos: Punto[]): Punto[] {
    const lugar = this.elegido();
    return lugar ? puntos.filter((p) => p.donde === lugar) : puntos;
  }

  private encuadrar(animate: boolean): void {
    const puntos = encuadre(this.lugares()).map((l): L.LatLngTuple => [l.donde[2], l.donde[3]]);
    if (puntos.length) {
      this.mapa?.flyToBounds(L.latLngBounds(puntos), { animate, duration: .8, padding: [48, 48], maxZoom: 10 });
    }
  }

  /** Un círculo por municipio y fuente, con el área según el valor. Van de mayor a menor: los pequeños quedan encima. */
  private pintar(lugares: Lugar[]): void {
    this.circulos.clearLayers();
    this.marcas = new Map();
    const circulo = (l: Lugar, fuente: Fuente) => {
      const marca = L.circleMarker([l.donde[2], l.donde[3]], {
        radius: 4 + 30 * Math.sqrt(l[fuente] / this.escala()), fillColor: COLORES[fuente],
        color: l.alerta && fuente === 'propio' ? COLORES.alerta : COLORES[fuente],
        dashArray: l.alerta && fuente === 'propio' ? '4 4' : undefined,
      });
      marca.bindTooltip(() => this.ficha(l), { direction: 'top', sticky: true })
        .on('click', () => this.elegir(this.elegido() === l.donde ? undefined : l.donde))
        .on('mouseover', () => this.senalado.set(l.donde)).on('mouseout', () => this.senalado.set(undefined))
        .addTo(this.circulos);
      this.marcas.set(l.donde, [...(this.marcas.get(l.donde) ?? []), marca]);
    };
    lugares.filter((l) => l.contratos > l.propios).forEach((l) => circulo(l, 'secop'));
    lugares.filter((l) => l.propios).forEach((l) => circulo(l, 'propio'));
  }

  private resaltar(): void {
    this.lugares();
    const activo = this.senalado() ?? this.elegido();
    for (const [lugar, marcas] of this.marcas) {
      const suyo = lugar === activo || lugar === this.elegido();
      marcas.forEach((m) => m.setStyle({ weight: suyo || m.options.dashArray ? 3 : 1.25, fillOpacity: suyo ? .75 : activo ? .15 : .38 }));
    }
  }

  /** Los contratos de SECOP de mayor valor del municipio, cada uno con su ficha oficial. */
  private abrirGlobo(lugar: Municipio): void {
    const mayores = ordenar(this.verSecop() ? this.deSecop().filter((p) => p.url) : [], 'valor', -1).slice(0, 3);
    if (!mayores.length) {
      this.mapa?.closePopup();
      return;
    }
    const poner = (padre: HTMLElement, etiqueta: string, texto = ''): HTMLElement => {
      const nodo = padre.appendChild(document.createElement(etiqueta));
      nodo.textContent = texto;
      return nodo;
    };
    const caja = document.createElement('div');
    poner(caja, 'strong', `${this.nombre(lugar)}: los de mayor valor`);
    const lista = poner(caja, 'ul');
    for (const p of mayores) {
      const item = poner(lista, 'li');
      poner(item, 'span', p.objeto).title = p.objeto;
      const pie = poner(item, 'p', `${millones(p.valor)} · `);
      const enlace = poner(pie, 'a', 'Ver en SECOP') as HTMLAnchorElement;
      enlace.href = p.url!;
      enlace.target = '_blank';
      enlace.rel = 'noopener';
      enlace.setAttribute('aria-label', `Ver en SECOP: ${p.objeto}`);
    }
    L.popup({ autoPan: false, maxWidth: 260, minWidth: 220 }).setLatLng([lugar[2], lugar[3]]).setContent(caja).openOn(this.mapa!);
  }

  /** Con textContent: lo que viene de SECOP nunca se interpreta como HTML. */
  private ficha(l: Lugar): HTMLElement {
    const caja = document.createElement('div');
    for (const [etiqueta, texto] of [
      ['strong', this.nombre(l.donde)], ['span', `${millones(l.propio + l.secop)} en ${this.contratos(l.contratos)}`], ...(l.alerta ? [['span', 'Con alerta abierta']] : []),
    ]) {
      const linea = document.createElement(etiqueta);
      linea.textContent = texto;
      caja.append(linea);
    }
    return caja;
  }
}
