import { ChangeDetectionStrategy, Component, OnInit, computed, effect, inject, input, signal, untracked } from '@angular/core';

import { Api, CLAVE_CIUDADANO, apiError } from '../../core/api';
import { campos } from '../../core/formulario';
import { Modo, rotuloModo } from '../../core/modo';
import { NOMBRES } from '../../core/rutas';
import { datosReales, modo } from '../../core/sesion';
import { CasoDetalle } from './caso-detalle';
import { Ayuda, Caso, Ciudadania, Cuenta } from './ciudadania';
import { RutasPanel } from './rutas-panel';

const ETAPAS: Record<Ayuda['etapa'], string> = {
  contratada: 'Contratada, sin factura', facturada: 'Facturada, falta que la reciban', recibida: 'La entidad la recibió; el pago espera', pagada: 'Pagada',
};
const RESPUESTAS: Record<string, string> = {
  si: 'Usted dijo que le llegó.', no: 'Usted dijo que no le llegó.', incompleto: 'Usted dijo que le llegó menos.', no_sabe: 'Usted dijo que no sabe.',
};
const ESTADOS: Record<Caso['estado'], string> = {
  borrador: 'Falta autorizarlo', autorizado: 'Falta presentarlo', presentado: 'Espera respuesta', respondido: 'Respondido', cerrado: 'Cerrado',
};

/** Lo de una persona: sus ayudas, sus novedades y sus casos. Quién es lo decide el servidor, no esta pantalla. */
@Component({
  selector: 'app-ciudadania-page',
  imports: [RutasPanel, CasoDetalle],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    :host { display: grid; gap: 1rem; max-width: 46rem; margin: 0 auto; }
    .volver { justify-self: start; }
    header { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .25rem 1rem; }
    header a { font-weight: 600; text-decoration: none; min-height: 2.75rem; display: inline-flex; align-items: center; }
    .card { margin: 0; }
    ul { list-style: none; margin: 0; padding: 0; }
    li { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .5rem 1rem; padding: .85rem 0; border-top: 1px solid var(--line); }
    li:first-child { border-top: 0; padding-top: 0; }
    li p { margin: 0; } li > div { flex: 1 1 14rem; }
    strong { font-weight: 600; }
    textarea { width: 100%; min-height: 5rem; font: 400 1rem/1.45 var(--sans); }
    .clave { font-family: var(--mono); overflow-wrap: anywhere; }
    .botones { display: flex; flex-wrap: wrap; gap: .5rem; align-items: center; }
  `,
  template: `
    <header><a href="/">KUPO</a><span class="small muted">{{ rotulo() }}</span></header>
    <h1>Su ayuda</h1>
    @if (cargando()) {
      <p class="muted">Cargando…</p>
    } @else if (cuenta(); as y) {
      @if (abierto(); as k) {
        <button type="button" class="link volver" (click)="numero.set(null)">Volver a sus casos</button>
        <app-caso-detalle [caso]="k" (cambio)="cambio($event)" (tutela)="tutela($event)" />
      } @else {
        <app-rutas />

        <section class="card" aria-labelledby="t-casos">
          <h2 id="t-casos">Sus casos</h2>
          <ul>
            @for (k of y.casos; track k.numero) {
              <li><div><p><strong>{{ k.numero }}</strong>, {{ nombres[k.ruta] }}</p><p class="small" [class.error]="k.vencido">{{ k.vencido ? 'La entidad no respondió a tiempo' : estados[k.estado] }}</p></div>
                <button type="button" class="ghost" (click)="numero.set(k.numero)" [attr.aria-label]="'Abrir ' + k.numero">Abrir</button></li>
            } @empty { <li class="muted">Todavía no ha abierto ninguno.</li> }
          </ul>
          @if (!r.entrega() || r.caso()) { <p><button type="button" class="ghost" (click)="sinAyuda()">Abrir un caso</button></p> }
        </section>

        <section class="card" aria-labelledby="t-ayudas">
          <h2 id="t-ayudas">Ayudas a su nombre</h2>
          <ul>
            @for (a of y.ayudas; track a.id) {
              <li><div><p><strong>{{ a.item }}</strong></p><p class="small">{{ a.entidad }}, {{ a.municipio }}. {{ etapas[a.etapa] }}.
                  @if (a.respuesta) { {{ respuestas[a.respuesta] ?? '' }} }</p></div>
                <button type="button" class="ghost" (click)="noLlego(a)" [attr.aria-label]="'No me llegó completa: ' + a.item">No me llegó completa</button></li>
            } @empty { <li class="muted">Todavía no tiene ninguna. Agréguela con el código de la orden de entrega.</li> }
          </ul>
          <form class="campos" (submit)="agregar($event)">
            <label>Código del QR de la entrega <input name="codigo" required autocomplete="off" autocapitalize="none" spellcheck="false"></label>
            <button class="ghost" [disabled]="ocupado()">Agregar ayuda</button>
          </form>
        </section>

        <section class="card" aria-labelledby="t-novedad">
          <h2 id="t-novedad">Reportar una novedad</h2>
          <form class="campos" (submit)="reportar($event)">
            <label>Qué está pasando <textarea name="texto" required minlength="3" maxlength="500"></textarea></label>
            <label>Municipio <input name="municipio" required maxlength="120" autocomplete="off" placeholder="Pereira, Risaralda" [value]="y.ayudas[0]?.municipio ?? ''"></label>
            <button class="ghost" [disabled]="ocupado()">Enviar reporte</button>
          </form>
          @if (y.novedades.length) {
            <ul>@for (n of y.novedades; track n.ticket) { <li><p><strong>{{ n.ticket }}</strong> {{ n.texto }}</p></li> }</ul>
          }
        </section>

        <details>
          <summary>Su cuenta</summary>
          @if (clave(); as c) { <p class="small">Con esta clave vuelve a entrar desde otro celular: <span class="clave">{{ c }}</span>. Quien la tenga ve lo suyo.</p> }
          <div class="botones">
            @if (clave()) { <button type="button" class="ghost" (click)="salir()">Salir en este celular</button> }
            @if (!borrando()) { <button type="button" class="link" (click)="borrando.set(true)">Borrar mis casos y mis datos</button> }
            @else { <button type="button" (click)="borrar()" [disabled]="ocupado()">Sí, borrar todo</button> <button type="button" class="ghost" (click)="borrando.set(false)">No</button> }
          </div>
        </details>
      }
    } @else if (!datosReales()) {
      <section class="card">
        <p>Esta es la demo: entra como una persona de ejemplo, con dos ayudas a su nombre. Los datos se borran cada pocas horas.</p>
        <p><button type="button" [disabled]="ocupado()" (click)="demo()">Entrar como persona de ejemplo</button></p>
        <details><summary>Ya tengo una clave</summary>
          <form class="campos" (submit)="conClave($event)">
            <label>Clave <input name="clave" required autocomplete="off" autocapitalize="none" spellcheck="false"></label>
            <button class="ghost">Entrar</button>
          </form></details>
      </section>
    }
    @if (aviso(); as a) { <p class="notice ok" role="status">{{ a }}</p> }
    @if (error(); as e) { <p class="notice bad" role="alert">{{ e }}</p> }
  `,
})
export class CiudadaniaPage implements OnInit {
  private readonly api = inject(Api);
  readonly r = inject(Ciudadania);

  /** ?caso=KC-…: el que abrió la llamada. */
  readonly caso = input<string>();

  readonly nombres = NOMBRES;
  readonly etapas = ETAPAS;
  readonly respuestas = RESPUESTAS;
  readonly estados = ESTADOS;
  readonly datosReales = datosReales;
  readonly rotulo = computed(() => rotuloModo(modo()));

  readonly cargando = signal(true);
  readonly cuenta = signal<Cuenta | null>(null);
  readonly numero = signal<string | null>(null);
  readonly abierto = computed(() => this.cuenta()?.casos.find((k) => k.numero === this.numero()) ?? null);
  readonly clave = signal(localStorage.getItem(CLAVE_CIUDADANO));
  readonly ocupado = signal(false);
  readonly borrando = signal(false);
  readonly error = signal('');
  readonly aviso = signal('');

  constructor() {
    effect(() => this.numero.set(this.caso() ?? null));
    // El que se acaba de abrir aquí entra a la lista y se muestra de una vez.
    effect(() => {
      const nuevo = this.r.caso();
      const y = untracked(this.cuenta);
      if (!nuevo || !y || y.casos.some((k) => k.numero === nuevo.numero)) return;
      this.cuenta.set({ ...y, casos: [nuevo, ...y.casos] });
      this.numero.set(nuevo.numero);
    });
  }

  async ngOnInit(): Promise<void> {
    try {
      modo.set(await this.api.get<Modo>('/modo'));
      if (datosReales() || this.clave()) await this.cargar();
    } catch (err) {
      const e = err as { status?: number; error?: { codigo?: string } };
      if (e.status === 401 && e.error?.codigo !== 'sin_sesion') this.olvidarClave();   // la demo se reinició
      if (e.error?.codigo !== 'sin_sesion') this.error.set(`${apiError(err)}.`);
    } finally {
      this.cargando.set(false);
    }
  }

  private async cargar(): Promise<void> {
    this.cuenta.set(await this.api.get<Cuenta>('/ciudadania/yo'));
  }

  private async hacer(que: () => Promise<string | void>): Promise<void> {
    this.ocupado.set(true);
    this.error.set('');
    this.aviso.set('');
    try {
      this.aviso.set((await que()) ?? '');
    } catch (err) {
      this.error.set(`${apiError(err)}.`);
    } finally {
      this.ocupado.set(false);
    }
  }

  demo(): Promise<void> {
    return this.hacer(async () => {
      this.guardarClave((await this.api.post<{ clave: string }>('/ciudadania/demo', {})).clave);
      await this.cargar();
    });
  }

  conClave(evento: Event): Promise<void> {
    evento.preventDefault();
    const { clave } = campos(evento);
    return this.hacer(async () => {
      this.guardarClave(clave.trim().toLowerCase());
      await this.cargar().catch((err: unknown) => { this.olvidarClave(); throw err; });
    });
  }

  agregar(evento: Event): Promise<void> {
    evento.preventDefault();
    const formulario = evento.currentTarget as HTMLFormElement;
    // Se puede pegar el enlace completo del QR.
    const codigo = campos(evento)['codigo'].trim().split('/').pop() ?? '';
    return this.hacer(async () => {
      await this.api.post('/ciudadania/ayudas', { codigo });
      formulario.reset();
      await this.cargar();
      return 'Ayuda agregada.';
    });
  }

  reportar(evento: Event): Promise<void> {
    evento.preventDefault();
    const formulario = evento.currentTarget as HTMLFormElement;
    const datos = campos(evento);
    return this.hacer(async () => {
      const r = await this.api.post<{ ticket: string; aviso: string }>('/ciudadania/novedades', datos);
      formulario.reset();
      await this.cargar();
      return `Recibimos su reporte ${r.ticket}. ${r.aviso}`;
    });
  }

  noLlego(a: Ayuda): void {
    this.r.iniciar({ ayudaId: a.id, hechos: `No me llegó completa la ayuda «${a.item}».` }, { paso: 'urgente' });
    scrollTo({ top: 0 });
  }

  sinAyuda(): void {
    this.r.iniciar({ hechos: '' }, { paso: 'urgente' });
    scrollTo({ top: 0 });
  }

  /** La petición venció: la tutela se prepara como un caso nuevo, con la entidad y los hechos de ese. */
  tutela(k: Caso): void {
    this.numero.set(null);
    this.r.iniciar({
      ayudaId: k.ayudaId ?? undefined, entidad: k.entidad, municipio: k.municipio, vencida: true,
      hechos: `El ${k.presentadoEl} presenté una petición en ${k.presentadoEn}${k.radicado ? ` (radicado ${k.radicado})` : ''} y la entidad no respondió a tiempo. ${k.hechos}`.slice(0, 500),
    }, { paso: 'elegir' });
    scrollTo({ top: 0 });
  }

  cambio(k: Caso): void {
    this.cuenta.update((y) => y && { ...y, casos: y.casos.map((x) => (x.numero === k.numero ? k : x)) });
  }

  salir(): void {
    this.olvidarClave();
    this.cuenta.set(null);
  }

  borrar(): Promise<void> {
    return this.hacer(async () => {
      await this.api.delete('/ciudadania/yo');
      this.borrando.set(false);
      if (datosReales()) await this.cargar();
      else this.salir();
      return 'Borramos sus casos y sus datos.';
    });
  }

  private guardarClave(clave: string): void {
    localStorage.setItem(CLAVE_CIUDADANO, clave);
    this.clave.set(clave);
  }

  private olvidarClave(): void {
    localStorage.removeItem(CLAVE_CIUDADANO);
    this.clave.set(null);
  }
}
