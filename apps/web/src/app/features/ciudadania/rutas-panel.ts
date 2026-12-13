import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Api, apiError } from '../../core/api';
import { Ruta } from '../../core/rutas';
import { Ciudadania, Orientacion, PIDE } from './ciudadania';

/**
 * Qué puede hacer quien no recibió su ayuda: petición, veeduría o tutela. Es la misma conversación de la llamada, en la
 * pantalla: se puede empezar por una y terminar por la otra.
 */
@Component({
  selector: 'app-rutas',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    :host { display: block; text-align: left; margin-bottom: 1.25rem; }
    :host(:empty) { display: none; }
    h2 { font: 600 1.25rem/1.2 var(--sans); letter-spacing: -.02em; text-transform: none; }
    .botones { display: flex; flex-wrap: wrap; gap: .5rem; }
    ul.opciones { list-style: none; margin: 0 0 1rem; padding: 0; border-top: 1px solid var(--line); }
    ul.opciones > li { padding: .9rem 0; border-bottom: 1px solid var(--line); }
    .titulo { display: flex; flex-wrap: wrap; align-items: baseline; gap: .15rem .75rem; margin: 0; font-weight: 600; }
    .consejo { font-size: var(--t-small); font-weight: 500; color: var(--dato); }
    ul.opciones p { margin: .2rem 0 .5rem; }
    details { margin-bottom: .6rem; font-size: var(--t-small); }
    summary { min-height: 2rem; cursor: pointer; }
    details ul { margin: .25rem 0 .5rem; padding-left: 1.1rem; }
    textarea { width: 100%; min-height: 5rem; font: 400 1rem/1.45 var(--sans); }
    dl { display: grid; gap: .75rem; margin: 0 0 1rem; }
    dt { font-weight: 600; } dd { margin: 0; }
    .telefono { font-variant-numeric: tabular-nums; }
  `,
  template: `
    @if (c.entrega(); as entrega) {
      <section class="card" aria-labelledby="t-rutas" aria-live="polite">
        @if (c.caso(); as caso) {
          <h2 id="t-rutas">Su caso es {{ caso.numero }}</h2>
          <p>El borrador está listo. Nadie lo ha presentado: léalo, autorícelo y llévelo usted a la entidad.</p>
          <a routerLink="/ciudadania" [queryParams]="{ caso: caso.numero }">Revisar el borrador</a>
        } @else {
          @switch (paso()) {
            @case ('oferta') {
              <h2 id="t-rutas">¿No le llegó lo que le correspondía?</h2>
              <p>Puede pedir una respuesta, vigilar la entrega con otras personas o acudir a un juez.</p>
              <div class="botones">
                <button type="button" (click)="c.tocar({ paso: 'urgente' })">Ver qué puedo hacer</button>
                <button type="button" class="ghost" (click)="c.tocar({ paso: 'persona' })">Hablar con una persona</button>
              </div>
            }
            @case ('urgente') {
              <h2 id="t-rutas">¿Hay un riesgo urgente ahora?</h2>
              <p>Para la vida, la salud, la comida o el techo de su familia.</p>
              <div class="botones">
                <button type="button" class="ghost" (click)="c.tocar({ paso: 'elegir', urgente: true })">Sí</button>
                <button type="button" class="ghost" (click)="c.tocar({ paso: entrega.vencida ? 'elegir' : 'colectivo', urgente: false })">No</button>
              </div>
            }
            @case ('colectivo') {
              <h2 id="t-rutas">¿Les pasó lo mismo a otras familias?</h2>
              <div class="botones">
                <button type="button" class="ghost" (click)="c.tocar({ paso: 'elegir', colectivo: true })">Sí, a varias</button>
                <button type="button" class="ghost" (click)="c.tocar({ paso: 'elegir', colectivo: false })">No, solo a mí</button>
              </div>
            }
            @case ('elegir') {
              <h2 id="t-rutas">Elija un camino</h2>
              @if (c.estado().urgente) { <p class="notice bad">Si hay peligro ahora, llame primero al <a href="tel:123">123</a>.</p> }
              @if (guia(); as g) {
                <ul class="opciones">
                  @for (r of g.rutas; track r.codigo) {
                    <li>
                      <h3 class="titulo">{{ r.nombre }} @if (r.codigo === g.consejo.ruta) { <span class="consejo">Recomendada para su caso</span> }</h3>
                      <p>{{ r.para }} @if (r.codigo === g.consejo.ruta) { {{ g.consejo.porque }} }</p>
                      <details>
                        <summary>Requisitos, plazo y dónde</summary>
                        <ul>@for (q of r.requisitos; track q) { <li>{{ q }}</li> }</ul>
                        <p>{{ r.plazo }}</p>
                        <p>{{ r.donde }}</p>
                        <p>@for (f of r.fuentes; track f.url) { <a [href]="f.url" target="_blank" rel="noopener">{{ f.nombre }}</a>{{ $last ? '' : ' · ' }} }</p>
                      </details>
                      <button type="button" [class.ghost]="r.codigo !== g.consejo.ruta" (click)="elegir(r.codigo)">Elegir {{ r.nombre.toLowerCase() }}</button>
                    </li>
                  }
                </ul>
                <p class="small muted">{{ g.aviso }}</p>
              }
              <button type="button" class="link" (click)="c.tocar({ paso: 'persona' })">Prefiero hablar con una persona</button>
            }
            @case ('persona') {
              <h2 id="t-rutas">Hable con una persona</h2>
              @if (entrega.pase && !c.error()) { <p>El supervisor de la entrega ya sabe que quiere que lo llamen.</p> }
              @if (guia(); as g) {
                <dl>
                  @for (p of g.personas; track p.nombre) {
                    <div><dt>{{ p.nombre }}</dt><dd>@if (p.telefono) { <a class="telefono" [href]="'tel:' + p.telefono.replaceAll(' ', '')">{{ p.telefono }}</a>. } {{ p.cuando }}</dd></div>
                  }
                </dl>
              }
              <button type="button" class="ghost" (click)="c.tocar({ paso: 'urgente' })">Ver los caminos</button>
            }
            @case ('fin') {
              <h2 id="t-rutas">Quedó sin caso abierto</h2>
              <button type="button" class="ghost" (click)="c.tocar({ paso: 'urgente' })">Ver qué puedo hacer</button>
            }
            @default {
              <h2 id="t-rutas">{{ nombre() }}</h2>
              <form class="campos" (submit)="abrir($event)">
                @if (!entrega.pase && !entrega.ayudaId) {
                  <label>¿Qué entidad debe responder? <input name="entidad" required maxlength="200" autocomplete="off" [value]="entrega.entidad ?? ''" placeholder="Alcaldía de Pereira"></label>
                  <label>Municipio <input name="municipio" required maxlength="120" autocomplete="off" [value]="entrega.municipio ?? ''"></label>
                }
                <label>Qué pasó <textarea name="hechos" required maxlength="500">{{ entrega.hechos }}</textarea></label>
                <label>Qué pide <textarea name="pide" required maxlength="500">{{ pide() }}</textarea></label>
                <label class="marca"><input type="checkbox" name="acepto" required> Autorizo guardar lo que escribí para armar y seguir mi caso.</label>
                <p class="small muted">No escriba su nombre, documento ni teléfono: van a mano en el papel. <a href="/privacidad" target="_blank">Datos personales</a></p>
                <div class="botones">
                  <button [disabled]="c.ocupado()">{{ c.ocupado() ? 'Abriendo…' : 'Abrir mi caso' }}</button>
                  <button type="button" class="ghost" (click)="c.tocar({ paso: 'elegir', ruta: null })">Cambiar de camino</button>
                </div>
              </form>
            }
          }
          @if (c.error() || fallo(); as mensaje) { <p class="notice bad" role="alert">{{ mensaje }}</p> }
        }
      </section>
    }
  `,
})
export class RutasPanel {
  private readonly api = inject(Api);
  readonly c = inject(Ciudadania);

  readonly guias = signal<Partial<Record<string, Orientacion>>>({});
  readonly fallo = signal('');
  readonly guia = computed(() => {
    const llave = this.llave();
    if (!this.guias()[llave] && !this.pedidas.has(llave)) void this.pedir(llave);
    return this.guias()[llave] ?? this.guias()['false'];
  });
  /** En «pausa» sigue en la pregunta que la voz no pudo hacer. */
  readonly paso = computed(() => {
    const e = this.c.estado();
    return e.paso === 'pausa' ? (e.pausaEn ?? 'oferta') : e.paso;
  });
  readonly nombre = computed(() => this.guia()?.rutas.find((r) => r.codigo === this.c.estado().ruta)?.nombre ?? 'Su caso');
  readonly pide = computed(() => this.c.pide() || PIDE[this.c.estado().ruta ?? 'peticion']);
  private readonly llave = computed(() => (this.c.estado().urgente ? 'urgente' : this.c.entrega()?.vencida ? 'vencida' : this.c.estado().colectivo ? 'colectivo' : 'false'));
  private readonly pedidas = new Set<string>();

  private async pedir(llave: string): Promise<void> {
    this.pedidas.add(llave);
    await Promise.resolve();   // fuera del computed: aquí sí se escriben señales
    try {
      const g = await this.api.get<Orientacion>('/ciudadania/rutas', llave === 'false' ? {} : { [llave]: true });
      this.guias.update((x) => ({ ...x, [llave]: g }));
      this.fallo.set('');
    } catch (err) {
      this.pedidas.delete(llave);
      this.fallo.set(`No se pudo leer la orientación: ${apiError(err)}.`);
    }
  }

  elegir(ruta: Ruta): void {
    this.c.pide.set('');
    this.c.tocar({ paso: 'consentir', ruta });
  }

  async abrir(evento: Event): Promise<void> {
    evento.preventDefault();
    const datos = new FormData(evento.currentTarget as HTMLFormElement);
    const campo = (n: string) => (datos.has(n) ? String(datos.get(n)) : undefined);
    this.c.pide.set(campo('pide') ?? '');
    this.c.entrega.update((e) => ({ ...e!, hechos: campo('hechos') ?? '', entidad: campo('entidad') ?? e!.entidad, municipio: campo('municipio') ?? e!.municipio }));
    await this.c.abrir();
    if (this.c.caso()) this.c.tocar({ paso: 'abrir' });
  }
}
