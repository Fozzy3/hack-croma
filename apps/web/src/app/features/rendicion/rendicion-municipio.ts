import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, ElementRef, OnDestroy, effect, inject, input, output, signal, untracked } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { API_BASE, Api, apiError, authHeaders } from '../../core/api';
import { Municipio } from '../../core/municipios';
import { Fila, Rendicion, filas } from './rendicion';

/**
 * «Escuchar rendición de cuentas» de un municipio del geovisor. Pide GET /rendicion/{municipio}, reproduce el MP3
 * si la API lo generó (ElevenLabs) o lee el texto con la voz del navegador, y muestra el guion, los hechos y qué
 * frases descartó el verificador por traer cifras que no estaban en los hechos.
 */
@Component({
  selector: 'app-rendicion-municipio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    :host { display: block; margin-top: 1rem; }
    .guion { font-size: 1.0625rem; line-height: 1.55; margin: 0 0 .5rem; }
    .pie { color: var(--muted); font-size: var(--t-small); overflow-wrap: anywhere; }
    .acciones { display: flex; flex-wrap: wrap; gap: .5rem 1rem; align-items: center; margin: .75rem 0 1rem; }
    .rejilla { display: grid; grid-template-columns: repeat(auto-fit, minmax(18rem, 1fr)); gap: 1rem; }
    table { width: 100%; }
    td.num { text-align: right; font-variant-numeric: tabular-nums; }
    .rechazos { margin: .5rem 0 0; padding-left: 1.1rem; font-size: var(--t-small); }
    .rechazos li { margin-bottom: .4rem; }
    .rechazos q { font-style: italic; }
    h3 { margin: 0 0 .5rem; font-size: 1rem; }
  `,
  template: `
    <section class="card" aria-labelledby="t-rendicion" aria-live="polite">
      <div class="card-head">
        <h2 id="t-rendicion">Rendición de cuentas de {{ municipio()[0] }}, {{ municipio()[1] }}</h2>
        <button type="button" class="link" (click)="cerrar.emit()">Cerrar</button>
      </div>

      @if (error(); as mensaje) {
        <p class="notice" role="alert">{{ mensaje }} <button type="button" class="link" (click)="cargar()">Reintentar</button></p>
      } @else if (!r()) {
        <p class="empty" role="status">Preparando la rendición: se arma con los datos del municipio y se verifica cada cifra…</p>
      } @else {
        @let d = r()!;
        <p class="guion">{{ d.guion }}</p>
        <p class="pie">Huella {{ d.huella }} · {{ d.sellado ? 'sellada en la cadena' : 'sin sellar' }} ·
          {{ d.verificacion.fuente === 'deepinfra' ? 'guion de IA verificado' : 'guion de plantilla, sin IA' }}</p>

        <div class="acciones">
          <button type="button" (click)="sonando() ? detener() : escuchar()">{{ sonando() ? 'Detener' : 'Escuchar rendición de cuentas' }}</button>
          <span class="muted">{{ d.audio ? 'Voz de ElevenLabs' : 'Voz del navegador' }}</span>
        </div>
        @if (avisoVoz(); as aviso) { <p class="notice">{{ aviso }}</p> }

        <div class="rejilla">
          <div>
            <h3>Hechos</h3>
            <table>
              <tbody>
                @for (f of tabla(); track f.etiqueta) {
                  <tr><td>{{ f.etiqueta }}</td><td class="num">{{ f.valor }}</td></tr>
                }
              </tbody>
            </table>
          </div>
          <div>
            <h3>Verificación de cifras</h3>
            <p>{{ d.verificacion.cifras.length }} cifras en el guion, todas en los hechos.
              @if (d.verificacion.plantillaPorRechazos) {
                El borrador de la IA traía más de {{ d.verificacion.maximoRechazos }} frases con cifras que no estaban en los hechos: se leyó la plantilla.
              }
            </p>
            @if (d.verificacion.rechazadas.length) {
              <p>Frases descartadas del borrador:</p>
              <ul class="rechazos">
                @for (x of d.verificacion.rechazadas; track $index) {
                  <li><q>{{ x.frase }}</q> — {{ x.motivo }}.</li>
                }
              </ul>
            } @else {
              <p class="muted">Ninguna frase descartada.</p>
            }
          </div>
        </div>
      }
    </section>
  `,
})
export class RendicionMunicipio implements OnDestroy {
  private readonly api = inject(Api);
  private readonly http = inject(HttpClient);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  readonly municipio = input.required<Municipio>();
  readonly cerrar = output<void>();

  readonly r = signal<Rendicion | undefined>(undefined);
  readonly tabla = signal<Fila[]>([]);
  readonly error = signal('');
  readonly sonando = signal(false);
  readonly avisoVoz = signal('');

  private reproductor?: HTMLAudioElement;
  private urlAudio?: string;
  private pedido = 0;

  constructor() {
    effect(() => {
      this.municipio();
      untracked(() => void this.cargar(true));
    });
  }

  ngOnDestroy(): void {
    this.pedido++;
    this.detener();
    this.soltarAudio();
  }

  async cargar(sonar = false): Promise<void> {
    const n = ++this.pedido;
    this.detener();
    this.soltarAudio();
    this.r.set(undefined);
    this.error.set('');
    this.avisoVoz.set('');
    queueMicrotask(() => this.host.nativeElement.scrollIntoView({ behavior: 'smooth', block: 'nearest' }));
    const [nombre, departamento] = this.municipio();
    try {
      const r = await this.api.get<Rendicion>(`/rendicion/${encodeURIComponent(`${nombre}, ${departamento}`)}`);
      if (n !== this.pedido) {
        return;
      }
      this.r.set(r);
      this.tabla.set(filas(r.hechos));
      if (sonar) {
        await this.escuchar();
      }
    } catch (err) {
      if (n === this.pedido) {
        this.error.set(`No se pudo preparar la rendición: ${apiError(err)}.`);
      }
    }
  }

  async escuchar(): Promise<void> {
    const r = this.r();
    if (!r) {
      return;
    }
    this.detener();
    this.avisoVoz.set('');
    const n = this.pedido;
    if (r.audio) {
      try {
        if (!this.urlAudio) {
          // Con fetch y cookies: un <audio src> a otro origen no manda la sesión del proxy.
          const mp3 = await firstValueFrom(this.http.get(API_BASE + r.audio, { responseType: 'blob', headers: authHeaders(), withCredentials: true }));
          if (n !== this.pedido) return;   // cerraron o cambiaron de municipio
          this.urlAudio = URL.createObjectURL(mp3);
        }
        this.reproductor = new Audio(this.urlAudio);
        this.reproductor.onended = () => this.sonando.set(false);
        await this.reproductor.play();
        this.sonando.set(true);
        return;
      } catch {
        // Sigue con la voz del navegador.
        if (n !== this.pedido) return;
      }
    }
    this.leerEnVozAlta(r.texto);
  }

  detener(): void {
    this.reproductor?.pause();
    this.reproductor = undefined;
    if ('speechSynthesis' in window) {
      speechSynthesis.cancel();
    }
    this.sonando.set(false);
  }

  private leerEnVozAlta(texto: string): void {
    if (!('speechSynthesis' in window)) {
      this.avisoVoz.set('Este navegador no lee en voz alta: el guion está arriba.');
      return;
    }
    const frase = new SpeechSynthesisUtterance(texto);
    frase.lang = 'es-CO';
    const voces = speechSynthesis.getVoices();
    frase.voice = voces.find((v) => v.lang === 'es-CO') ?? voces.find((v) => v.lang.startsWith('es')) ?? null;
    frase.rate = 1;
    frase.onend = () => this.sonando.set(false);
    frase.onerror = () => this.sonando.set(false);
    speechSynthesis.speak(frase);
    this.sonando.set(true);
  }

  private soltarAudio(): void {
    if (this.urlAudio) {
      URL.revokeObjectURL(this.urlAudio);
      this.urlAudio = undefined;
    }
  }
}
