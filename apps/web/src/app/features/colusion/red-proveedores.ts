import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';

import { Api, apiError } from '../../core/api';
import { datosReales } from '../../core/sesion';
import { BANDERAS, Nodo, Red, VINCULOS, acomodar, etiqueta, soloCotizan } from './red';

const ANCHO = 100;
const ALTO = 80;

/**
 * Red de proveedores de un NIT: con quién comparte representante legal, socios, teléfono o dirección, y con quién ha
 * cotizado, hasta dos saltos. El grafo es SVG hecho a mano (sin librerías); debajo va la misma información en texto,
 * que es la que leen los lectores de pantalla y la que se usa en un celular angosto.
 */
@Component({
  selector: 'app-red-proveedores',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <form class="campos buscar" (submit)="buscar($event)">
      <div class="par igual">
        <label>NIT de la empresa
          <input name="nit" required maxlength="15" inputmode="numeric" autocomplete="off" placeholder="900123456"
                 [value]="consultado()"></label>
        <label>Lo que se compra (UNSPSC, opcional)
          <input name="unspsc" maxlength="8" inputmode="numeric" autocomplete="off" placeholder="24"
                 title="Segmento de dos dígitos o código de ocho"></label>
      </div>
      <div class="row">
        <button [disabled]="cargando()">{{ cargando() ? 'Buscando…' : 'Ver red' }}</button>
        @if (!datosReales()) {
          <button type="button" class="link" (click)="cargar('999000001')">Ejemplo con empresas ficticias</button>
        }
      </div>
    </form>

    <div role="alert">
      @if (error(); as mensaje) {
        <p class="notice bad">{{ mensaje }}</p>
      }
    </div>

    <div role="status">
      @if (red(); as r) {
        <p class="muted small">
          {{ r.nodos.length === 1 ? 'Sin empresas vinculadas en las fuentes consultadas.' : r.nodos.length - 1 + (r.nodos.length === 2 ? ' empresa vinculada' : ' empresas vinculadas') + ', hasta dos saltos.' }}
          Fuentes: {{ r.fuentes.length ? r.fuentes.join(', ') : 'ninguna respondió' }}.
          @if (r.recortada) { Se muestran las primeras {{ r.nodos.length }}. }
        </p>

        <figure class="grafo">
          <svg [attr.viewBox]="'0 0 ' + ancho + ' ' + alto" role="img"
               [attr.aria-label]="'Red de ' + nombre(r.raiz) + ': ' + r.aristas.length + ' vínculos. El detalle está en la lista de abajo.'">
            @for (a of lineas(); track a.clave) {
              <line [attr.x1]="a.x1" [attr.y1]="a.y1" [attr.x2]="a.x2" [attr.y2]="a.y2"
                    [class.cotizan]="a.cotizan" [class.activa]="a.activa" [attr.stroke-width]="a.grosor" />
            }
            @for (p of puntos(); track p.nit) {
              <g class="nodo" [class.raiz]="p.raiz" [class.marcada]="p.marcada" [class.elegido]="elegido() === p.nit"
                 (click)="elegir(p.nit)" (keydown.enter)="elegir(p.nit)" tabindex="0" role="button"
                 [attr.aria-label]="p.texto + (p.marcada ? ', con banderas' : '')">
                <circle class="toque" [attr.cx]="p.x" [attr.cy]="p.y" r="6" />
                <circle [attr.cx]="p.x" [attr.cy]="p.y" [attr.r]="p.raiz ? 3.6 : 2.6" />
                @if (p.marcada) {
                  <text class="alerta" [attr.x]="p.x" [attr.y]="p.y + 1.1" text-anchor="middle" aria-hidden="true">!</text>
                }
                <text [attr.x]="p.x" [attr.y]="p.y + (p.y > alto - 12 ? -5 : 6.4)" text-anchor="middle"
                      aria-hidden="true">{{ p.texto }}</text>
              </g>
            }
          </svg>
          <figcaption class="muted small">
            <span class="clave solida"></span> vínculo en el registro
            <span class="clave punteada"></span> cotizaron juntas
            <span class="clave marca">!</span> con banderas. Toca una empresa para ver su detalle.
          </figcaption>
        </figure>

        @if (detalle(); as n) {
          <section class="detalle" aria-live="polite">
            <h3>{{ n.razonSocial ?? 'Sin razón social' }} <small class="muted">NIT {{ n.nit }}</small></h3>
            <p class="muted small">
              {{ n.actividad ? 'Actividad: ' + n.actividad + ' (CIIU ' + n.ciiu + ').' : 'Actividad sin dato.' }}
              {{ n.matricula ? 'Matrícula: ' + fecha(n.matricula) + '.' : 'Matrícula sin dato.' }}
              Fuente: {{ n.fuente }}.
            </p>
            @for (b of n.banderas; track b.tipo) {
              <p class="bandera"><strong>{{ banderas[b.tipo] }}.</strong> {{ b.evidencia }}</p>
            }
            @if (n.nit !== r.raiz) {
              <button type="button" class="ghost" (click)="cargar(n.nit)">Ver la red de esta empresa</button>
            }
          </section>
        }

        @if (r.aristas.length) {
          <h3 class="sub">Vínculos</h3>
          <ul class="plain lista">
            @for (a of r.aristas; track a.origen + a.destino) {
              <li>
                <p class="par-empresas">{{ nombre(a.origen) }} <span class="muted">y</span> {{ nombre(a.destino) }}</p>
                <dl>
                  @for (v of a.vinculos; track v.tipo) {
                    <div><dt>{{ vinculos[v.tipo] }}</dt><dd>{{ v.evidencia }}</dd></div>
                  }
                </dl>
              </li>
            }
          </ul>
        }

        @if (marcadas().length) {
          <h3 class="sub">Banderas</h3>
          <ul class="plain lista">
            @for (n of marcadas(); track n.nit) {
              <li>
                <p class="par-empresas">{{ n.razonSocial ?? 'NIT ' + n.nit }}</p>
                <dl>
                  @for (b of n.banderas; track b.tipo) {
                    <div><dt>{{ banderas[b.tipo] }}</dt><dd>{{ b.evidencia }}</dd></div>
                  }
                </dl>
              </li>
            }
          </ul>
        }

        <p class="muted small">Son señales para revisar, no pruebas: decide una persona. Representantes, socios y teléfonos
          se comparan por huella; ni el documento ni el número salen del servidor.</p>
      } @else if (!cargando() && !error()) {
        <p class="empty">Escribe un NIT para ver con qué empresas comparte representante legal, socios, teléfono o
          dirección, y con cuáles ha cotizado.{{ datosReales() ? '' : ' Prueba con el ejemplo: cuatro empresas ficticias forman un anillo.' }}</p>
      }
    </div>
  `,
  styles: `
    :host { display: block; }
    .buscar .row { display: flex; flex-wrap: wrap; gap: .5rem 1rem; align-items: center; }
    .grafo { margin: .75rem 0 0; border: 1px solid var(--line); background: var(--bg); }
    svg { display: block; width: 100%; height: auto; max-height: 70vh; touch-action: manipulation; }
    line { stroke: var(--text); stroke-linecap: round; opacity: .75; }
    line.cotizan { stroke: var(--control); stroke-dasharray: 1.2 1.2; }
    line.activa { stroke: var(--dato); opacity: 1; }
    .nodo { cursor: pointer; outline: none; }
    .nodo circle { fill: var(--card); stroke: var(--text); stroke-width: .6; }
    .nodo .toque { fill: transparent; stroke: none; }
    .nodo.raiz circle:not(.toque) { fill: var(--ink); }
    .nodo.marcada circle:not(.toque) { stroke: var(--error); stroke-width: 1; }
    .nodo.raiz.marcada circle:not(.toque) { fill: var(--error); }
    .nodo.elegido circle:not(.toque), .nodo:focus-visible circle:not(.toque) { stroke: var(--dato); stroke-width: 1.2; }
    .nodo text { font: 500 3px/1 var(--sans); fill: var(--text); paint-order: stroke; stroke: var(--bg); stroke-width: .8; }
    .nodo text.alerta { font: 700 2.6px/1 var(--mono); fill: var(--error); stroke: none; }
    .nodo.raiz text.alerta { fill: var(--accent-text); }
    figcaption { padding: .4rem .6rem; border-top: 1px solid var(--line); }
    .clave { display: inline-block; width: 1.4rem; height: 0; margin: 0 .25rem .2rem .5rem; vertical-align: middle; }
    .clave:first-child { margin-left: 0; }
    .clave.solida { border-top: 2px solid var(--text); }
    .clave.punteada { border-top: 2px dashed var(--control); }
    .clave.marca { width: auto; height: auto; color: var(--error); font: 700 .8rem/1 var(--mono); }
    .detalle { margin-top: .75rem; padding: .6rem .75rem; border-left: 2px solid var(--dato); background: var(--card); }
    .detalle h3, .par-empresas { margin: 0 0 .25rem; font-size: .9375rem; font-weight: 500; overflow-wrap: anywhere; }
    .detalle p { margin: .25rem 0; overflow-wrap: anywhere; }
    .bandera strong { color: var(--error); font-weight: 600; }
    .sub { margin: 1rem 0 .4rem; font: 500 .75rem/1.4 var(--mono); text-transform: uppercase; letter-spacing: .06em; }
    .lista { display: grid; gap: .6rem; }
    .lista li { border-top: 1px solid var(--line); padding-top: .5rem; }
    dl { display: grid; gap: .3rem; margin: 0; }
    dt { font: 500 .6875rem/1.4 var(--mono); text-transform: uppercase; letter-spacing: .06em; color: var(--muted); }
    dd { margin: 0; overflow-wrap: anywhere; }
    .small { font-size: var(--t-small); }
  `,
})
export class RedProveedores implements OnInit {
  private readonly api = inject(Api);

  /** NIT con el que arranca (por ejemplo, desde /proveedores). */
  readonly nit = input<string | null | undefined>(null);

  readonly datosReales = datosReales;
  readonly ancho = ANCHO;
  readonly alto = ALTO;
  readonly vinculos = VINCULOS;
  readonly banderas = BANDERAS;

  readonly red = signal<Red | null>(null);
  readonly consultado = signal('');
  readonly cargando = signal(false);
  readonly error = signal('');
  readonly elegido = signal<string | null>(null);

  private readonly porNit = computed(() => new Map((this.red()?.nodos ?? []).map((n) => [n.nit, n])));

  readonly puntos = computed(() => {
    const r = this.red();
    if (!r) {
      return [];
    }
    return acomodar(r, ANCHO, ALTO).map((p) => {
      const n = this.porNit().get(p.nit)!;
      return { ...p, raiz: p.nit === r.raiz, marcada: n.banderas.length > 0, texto: etiqueta(n) };
    });
  });

  readonly lineas = computed(() => {
    const r = this.red();
    const pos = new Map(this.puntos().map((p) => [p.nit, p]));
    const elegido = this.elegido();
    return (r?.aristas ?? []).flatMap((a) => {
      const o = pos.get(a.origen);
      const d = pos.get(a.destino);
      if (!o || !d) {
        return [];
      }
      const registro = a.vinculos.filter((v) => v.tipo !== 'cotizan_juntas').length;
      return [{
        clave: a.origen + '-' + a.destino, x1: o.x, y1: o.y, x2: d.x, y2: d.y, cotizan: soloCotizan(a),
        activa: elegido !== null && (a.origen === elegido || a.destino === elegido),
        grosor: soloCotizan(a) ? 0.5 : Math.min(0.5 + 0.4 * registro, 1.7),
      }];
    });
  });

  readonly detalle = computed<Nodo | null>(() => {
    const nit = this.elegido();
    return nit ? this.porNit().get(nit) ?? null : null;
  });

  readonly marcadas = computed(() => (this.red()?.nodos ?? []).filter((n) => n.banderas.length));

  ngOnInit(): void {
    const inicial = this.nit();
    if (inicial) {
      void this.cargar(inicial);
    }
  }

  buscar(evento: Event): void {
    evento.preventDefault();
    const datos = new FormData(evento.currentTarget as HTMLFormElement);
    void this.cargar(String(datos.get('nit') ?? ''), String(datos.get('unspsc') ?? ''));
  }

  async cargar(nitCrudo: string, unspsc = ''): Promise<void> {
    const nit = nitCrudo.replace(/[\s.]/g, '').replace(/-\d$/, '');
    this.error.set('');
    if (!/^[89]\d{8}$/.test(nit)) {
      this.error.set('El NIT debe ser de una empresa: nueve dígitos que empiezan por 8 o 9.');
      return;
    }
    if (unspsc.trim() && !/^\d{2,8}$/.test(unspsc.trim())) {
      this.error.set('El código UNSPSC va en dígitos: el segmento (2) o el código completo (8).');
      return;
    }
    this.cargando.set(true);
    this.consultado.set(nit);
    this.elegido.set(null);
    try {
      const params: Record<string, string> = { nit };
      if (unspsc.trim()) {
        params['unspsc'] = unspsc.trim();
      }
      const r = await this.api.get<Red>('/analisis/red', params);
      this.red.set(r);
      this.elegido.set(r.raiz);
    } catch (err) {
      this.red.set(null);
      this.error.set(`No se armó la red: ${apiError(err)}.`);
    } finally {
      this.cargando.set(false);
    }
  }

  elegir(nit: string): void {
    this.elegido.update((actual) => (actual === nit ? null : nit));
  }

  nombre(nit: string): string {
    return this.porNit().get(nit)?.razonSocial ?? `NIT ${nit}`;
  }

  fecha(iso: string): string {
    const [a, m, d] = iso.slice(0, 10).split('-');
    return `${d}/${m}/${a}`;
  }
}
