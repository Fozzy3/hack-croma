import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core';
import { DatePipe } from '@angular/common';

import { Api, apiError } from '../../core/api';
import { campos, hoy } from '../../core/formulario';
import { NOMBRES } from '../../core/rutas';
import { Caso } from './ciudadania';

/** Un caso: el documento, lo que falta por hacer y su historia. KUPO nunca lo presenta. */
@Component({
  selector: 'app-caso-detalle',
  imports: [DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    :host { display: block; }
    h2 { font: 600 1.25rem/1.2 var(--sans); letter-spacing: -.02em; text-transform: none; }
    .documento { max-height: 26rem; overflow-y: auto; padding: 1rem; border: 1px solid var(--line); background: var(--bg); overflow-wrap: anywhere; }
    .documento h3 { margin: 0 0 .75rem; font-size: 1.1rem; } .documento h4 { margin: 1rem 0 .25rem; } .documento p { margin: 0 0 .4rem; }
    .botones { display: flex; flex-wrap: wrap; gap: .5rem; margin: 1rem 0; }
    ol { margin: 0; padding-left: 1.2rem; font-size: var(--t-small); }
    textarea { width: 100%; min-height: 5rem; font: 400 1rem/1.45 var(--sans); }
  `,
  template: `
    @let k = caso();
    <section class="card" aria-labelledby="t-caso">
      <h2 id="t-caso">{{ k.numero }}: {{ nombres[k.ruta] }}</h2>
      @switch (k.estado) {
        @case ('borrador') { <p>Es un borrador. Léalo completo; si está bien, autorícelo.</p> }
        @case ('autorizado') { <p>Ya lo autorizó. Descárguelo, llene a mano sus datos, fírmelo y llévelo a la entidad. KUPO no lo presenta por usted.</p> }
        @case ('presentado') {
          <p>Usted lo presentó el {{ k.presentadoEl | date: 'd/M/y' }} en {{ k.presentadoEn }}{{ k.radicado ? ', radicado ' + k.radicado : '' }}.</p>
          @if (k.vencido) {
            <p class="notice bad">La entidad tenía hasta el {{ k.limite | date: 'd/M/y' }} para responder. Puede acudir a la tutela para que le respondan.</p>
            <button type="button" (click)="tutela.emit(k)">Preparar la tutela</button>
          } @else if (k.limite) {
            <p>La entidad tiene hasta el {{ k.limite | date: 'd/M/y' }} para responder. Ese día puede correrse si la entidad avisa que necesita más tiempo o suspendió plazos por el sismo.</p>
          }
        }
        @case ('respondido') { <p>Usted dijo que ya le respondieron.</p> }
        @case ('cerrado') { <p>Está cerrado.</p> }
      }

      @if (editando()) {
        <form class="campos" (submit)="corregir($event)">
          <label>Camino
            <select name="ruta">@for (r of rutas; track r[0]) { <option [value]="r[0]" [selected]="r[0] === k.ruta">{{ r[1] }}</option> }</select></label>
          @if (!k.ayudaId) {
            <label>Entidad <input name="entidad" required maxlength="200" [value]="k.entidad"></label>
            <label>Municipio <input name="municipio" required maxlength="120" [value]="k.municipio"></label>
          }
          <label>Qué pasó <textarea name="hechos" required maxlength="500">{{ k.hechos }}</textarea></label>
          <label>Qué pide <textarea name="pide" required maxlength="500">{{ k.pide }}</textarea></label>
          <div class="botones">
            <button [disabled]="ocupado()">Guardar</button>
            <button type="button" class="ghost" (click)="editando.set(false)">Cancelar</button>
          </div>
        </form>
      } @else {
        <div class="documento" tabindex="0" role="region" aria-label="Documento">
          @for (l of lineas(); track $index) {
            @switch (l.tipo) {
              @case ('t') { <h3>{{ l.texto }}</h3> } @case ('s') { <h4>{{ l.texto }}</h4> } @default { <p>{{ l.texto }}</p> }
            }
          }
        </div>
        <div class="botones">
          @if (k.estado === 'borrador') { <button type="button" [disabled]="ocupado()" (click)="autorizar()">Lo leí y lo autorizo</button> }
          <button type="button" [class.ghost]="k.estado === 'borrador'" [disabled]="ocupado()" (click)="descargar()">Descargar PDF</button>
          @if (k.estado === 'borrador' || k.estado === 'autorizado') {
            <button type="button" class="ghost" (click)="editando.set(true)">Corregir o cambiar de camino</button>
          }
        </div>
      }

      @if (k.estado === 'autorizado' && !editando()) {
        <form class="campos" (submit)="presentado($event)">
          <h3>¿Ya lo presentó?</h3>
          <label>Fecha <input name="fecha" type="date" required [max]="hoy" [value]="hoy"></label>
          <label>Dónde <input name="donde" required maxlength="200" autocomplete="off" placeholder="Ventanilla de la alcaldía"></label>
          <label>Radicado (opcional) <input name="radicado" maxlength="80" autocomplete="off"></label>
          <button class="ghost" [disabled]="ocupado()">Anotar que lo presenté</button>
        </form>
      }
      @if (k.estado !== 'cerrado' && !editando()) {
        <div class="botones">
          @if (k.estado === 'presentado') { <button type="button" class="ghost" [disabled]="ocupado()" (click)="pasar('respondido')">Ya me respondieron</button> }
          <button type="button" class="link" [disabled]="ocupado()" (click)="pasar('cerrar')">Cerrar el caso</button>
        </div>
      }
      @if (error(); as e) { <p class="notice bad" role="alert">{{ e }}</p> }
      <details><summary>Historia</summary>
        <ol>@for (e of k.eventos; track $index) { <li>{{ e.cuando | date: 'd/M/y, h:mm a' }}: {{ e.que }}</li> }</ol>
      </details>
    </section>
  `,
})
export class CasoDetalle {
  private readonly api = inject(Api);

  readonly caso = input.required<Caso>();
  readonly cambio = output<Caso>();
  readonly tutela = output<Caso>();

  readonly nombres = NOMBRES;
  readonly rutas = Object.entries(NOMBRES);
  readonly hoy = hoy();
  readonly editando = signal(false);
  readonly ocupado = signal(false);
  readonly error = signal('');
  readonly lineas = computed(() => this.caso().documento.split('\n').filter(Boolean).map((l) =>
    l.startsWith('# ') ? { tipo: 't', texto: l.slice(2) } : l.startsWith('## ') ? { tipo: 's', texto: l.slice(3) }
      : { tipo: 'p', texto: l.replace(/^- /, '• ') }));

  async corregir(evento: Event): Promise<void> {
    evento.preventDefault();
    const k = this.caso();
    await this.hacer(() => this.api.put<Caso>(this.ruta(), { entidad: k.entidad, municipio: k.municipio, ...campos(evento), ayudaId: k.ayudaId, urgente: k.urgente, consentimiento: true }));
    if (!this.error()) this.editando.set(false);
  }

  /** Con la huella del texto que está en la pantalla: si cambió por otro lado, el servidor no lo acepta. */
  async autorizar(): Promise<void> {
    await this.hacer(async () => {
      const bytes = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(this.caso().documento));
      const huella = [...new Uint8Array(bytes)].map((b) => b.toString(16).padStart(2, '0')).join('');
      return this.api.post<Caso>(`${this.ruta()}/autorizar`, { huella });
    });
  }

  async presentado(evento: Event): Promise<void> {
    evento.preventDefault();
    const datos = campos(evento);
    await this.hacer(() => this.api.post<Caso>(`${this.ruta()}/presentado`, datos));
  }

  async pasar(accion: 'respondido' | 'cerrar'): Promise<void> {
    await this.hacer(() => this.api.post<Caso>(`${this.ruta()}/${accion}`, {}));
  }

  async descargar(): Promise<void> {
    await this.hacer(async () => {
      const enlace = document.createElement('a');
      enlace.href = URL.createObjectURL(await this.api.archivo(`${this.ruta()}/documento.pdf`));
      enlace.download = `${this.caso().numero}.pdf`;
      enlace.click();
      setTimeout(() => URL.revokeObjectURL(enlace.href), 1000);
    });
  }

  private ruta(): string {
    return `/ciudadania/casos/${this.caso().numero}`;
  }

  private async hacer(que: () => Promise<Caso | void>): Promise<void> {
    this.ocupado.set(true);
    this.error.set('');
    try {
      const caso = await que();
      if (caso) this.cambio.emit(caso);
    } catch (err) {
      this.error.set(`${apiError(err)}.`);
    } finally {
      this.ocupado.set(false);
    }
  }
}
