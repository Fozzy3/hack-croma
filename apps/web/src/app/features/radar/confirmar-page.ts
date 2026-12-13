import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';

import { Api, apiError } from '../../core/api';
import { achicarFoto } from './foto';

/** Lo que devuelve GET /entregas/confirmar/{token}: sin ids ni proveedor. */
interface Entrega {
  item: string;
  unidad: string;
  cantidad: number;
  municipio: string;
  telegram: string | null;
  aviso: string;
}

interface Recibo {
  ticket: string;
  respuesta: string;
  foto: boolean;
  aviso: string;
}

const OPCIONES = [
  { valor: 'llego', texto: 'Sí, llegó' },
  { valor: 'no_llego', texto: 'No llegó' },
  { valor: 'incompleto', texto: 'Llegó incompleto' },
] as const;

/**
 * /confirmar/{token}: la página que abre el QR impreso en la orden de entrega. Pública, sin sesión ni menú. La foto
 * se achica en el celular antes de mandarla, y la API la vuelve a codificar sin EXIF ni GPS.
 */
@Component({
  selector: 'app-confirmar-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="card confirmar">
      <h1>¿Llegó la ayuda?</h1>
      @if (cargando()) {
        <p class="muted">Buscando la orden de entrega…</p>
      } @else if (entrega(); as e) {
        @if (recibo(); as r) {
          <p class="notice ok" role="status">
            <strong>Gracias. Recibimos tu respuesta {{ r.ticket }}.</strong>
            Si varias personas dicen que no llegó, un supervisor lo mira antes de que se le pague al proveedor.
          </p>
          <p class="muted">{{ r.aviso }}</p>
          @if (respuesta() !== 'llego') { <p><a href="/ciudadania">Ver qué más puedes hacer</a></p> }
        } @else {
          <p>Orden de entrega: <strong>{{ e.cantidad }} {{ e.unidad }} de {{ e.item }}</strong> en {{ e.municipio }}.</p>
          <fieldset>
            <legend>¿Llegó a tu comunidad?</legend>
            @for (o of opciones; track o.valor) {
              <label class="opcion">
                <input type="radio" name="respuesta" [value]="o.valor" [checked]="respuesta() === o.valor"
                  (change)="respuesta.set(o.valor)" /> {{ o.texto }}
              </label>
            }
          </fieldset>
          <label class="foto">
            Foto (opcional)
            <input type="file" accept="image/jpeg,image/png" capture="environment" (change)="elegirFoto($event)" />
          </label>
          <p class="muted">Antes de guardarla le quitamos la ubicación GPS y los datos del celular. Procura que no salgan caras.</p>
          @if (error(); as err) {
            <p class="notice bad" role="alert">{{ err }}</p>
          }
          <button type="button" [disabled]="!respuesta() || enviando() || preparando()" (click)="enviar()">
            {{ preparando() ? 'Preparando la foto…' : enviando() ? 'Enviando…' : 'Enviar respuesta' }}
          </button>
          @if (e.telegram) {
            <p class="muted">¿Prefieres Telegram? <a [href]="e.telegram" rel="noopener">Responde con el bot</a>.</p>
          }
          <p class="muted">No pedimos nombre, teléfono ni cédula. Al enviar autorizas guardar tu respuesta, la foto si la pones y una huella de tu conexión, para no contarte dos veces. <a href="/privacidad" target="_blank">Datos personales</a></p>
          <p class="muted">{{ e.aviso }}</p>
        }
      } @else {
        <p class="notice bad" role="alert">{{ error() ?? 'Ese código de entrega no existe o ya no sirve.' }}</p>
      }
    </section>
  `,
  styles: `
    .confirmar { max-width: 32rem; margin: 1.5rem auto; }
    fieldset { border: 0; padding: 0; margin: 1rem 0; }
    legend { font-weight: 600; margin-bottom: .5rem; }
    .opcion { display: flex; align-items: center; gap: .6rem; min-height: 2.75rem; }
    .opcion input { width: auto; }
    .foto { display: block; margin: .5rem 0; }
    button { width: 100%; margin: 1rem 0; }
  `,
})
export class ConfirmarPage implements OnInit {
  private readonly api = inject(Api);

  readonly token = input.required<string>();
  readonly opciones = OPCIONES;
  readonly entrega = signal<Entrega | null>(null);
  readonly recibo = signal<Recibo | null>(null);
  readonly respuesta = signal<string | null>(null);
  readonly error = signal<string | null>(null);
  readonly cargando = signal(true);
  readonly enviando = signal(false);
  readonly preparando = signal(false);
  private foto: string | null = null;

  async ngOnInit(): Promise<void> {
    try {
      this.entrega.set(await this.api.get<Entrega>(`/entregas/confirmar/${encodeURIComponent(this.token())}`));
    } catch (e) {
      this.error.set(apiError(e));
    } finally {
      this.cargando.set(false);
    }
  }

  async elegirFoto(evento: Event): Promise<void> {
    const archivo = (evento.target as HTMLInputElement).files?.[0];
    this.error.set(null);
    this.foto = null;
    if (!archivo) {
      return;
    }
    this.preparando.set(true);
    try {
      this.foto = await achicarFoto(archivo);
    } catch {
      this.error.set('No pude leer esa foto. Prueba con otra o envía sin foto.');
    } finally {
      this.preparando.set(false);
    }
  }

  async enviar(): Promise<void> {
    this.enviando.set(true);
    this.error.set(null);
    try {
      this.recibo.set(await this.api.post<Recibo>(`/entregas/confirmar/${encodeURIComponent(this.token())}`,
        { respuesta: this.respuesta(), foto: this.foto }));
    } catch (e) {
      this.error.set(apiError(e));
    } finally {
      this.enviando.set(false);
    }
  }
}
