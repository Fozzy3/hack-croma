import { ChangeDetectionStrategy, Component, effect, inject, input, signal } from '@angular/core';

import { Api, apiError } from '../../core/api';

interface Entidad {
  codigo: string;
  nombre: string;
  cuando: string;
  canal: string;
  url: string | null;
  recomendada: boolean;
}

interface Borrador {
  llamadaId: number;
  aplica: boolean;
  veredicto: string | null;
  motivo: string | null;
  entidades: Entidad[];
  markdown: string | null;
  aviso: string;
}

/**
 * Denuncia asistida: cuando la familia dice que no recibió (o recibió menos), orienta a qué entidad acudir y
 * prepara un borrador con los datos del caso. El borrador se edita, se copia o se descarga aquí; nunca se envía.
 * No lleva datos de la familia: si quiere, los escribe ella misma en el borrador.
 */
@Component({
  selector: 'app-denuncia-asistida',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    :host { display: block; text-align: left; margin-top: 1rem; }
    ul { padding-left: 1.1rem; }
    li { margin-bottom: .4rem; }
    textarea { width: 100%; min-height: 18rem; font: .85rem/1.4 ui-monospace, monospace; }
    .acciones { display: flex; flex-wrap: wrap; gap: .5rem; margin-top: .5rem; }
  `,
  template: `
    @if (borrador(); as b) {
      @if (b.aplica) {
        <section class="card" aria-labelledby="t-denuncia">
          <h2 id="t-denuncia">¿No llegó lo que le correspondía?</h2>
          <p class="small">Puede presentar una queja. Estas son las entidades y cuándo acudir a cada una:</p>
          <ul class="small">
            @for (e of b.entidades; track e.codigo) {
              <li><strong>{{ e.nombre }}</strong>{{ e.recomendada ? ' (recomendada)' : '' }}: {{ e.cuando }} {{ e.canal }}
                @if (e.url) { <a [href]="e.url" target="_blank" rel="noopener">{{ e.url.replace('https://', '') }}</a> }
              </li>
            }
          </ul>
          @if (!abierto()) {
            <button type="button" (click)="abierto.set(true)">Preparar denuncia</button>
          } @else {
            <p class="notice small">{{ b.aviso }}</p>
            <label class="small">Borrador (puede editarlo antes de copiarlo)
              <textarea #texto [value]="b.markdown" (input)="editado.set(texto.value)"></textarea></label>
            <div class="acciones">
              <button type="button" (click)="copiar()">Copiar</button>
              <button type="button" class="ghost" (click)="descargar()">Descargar (.md)</button>
              <button type="button" class="ghost" (click)="abierto.set(false)">Cerrar</button>
            </div>
            @if (copiado()) { <p class="small" role="status">{{ copiado() }}</p> }
          }
        </section>
      }
    }
    @if (error(); as e) { <p class="notice small">{{ e }}</p> }
  `,
})
export class DenunciaAsistida {
  private readonly api = inject(Api);

  /** La llamada ya contestada; null no muestra nada. */
  readonly llamada = input<number | null>(null);

  readonly borrador = signal<Borrador | null>(null);
  readonly abierto = signal(false);
  readonly editado = signal<string | null>(null);
  readonly copiado = signal('');
  readonly error = signal('');

  constructor() {
    effect(() => void this.cargar(this.llamada()));
  }

  private async cargar(id: number | null): Promise<void> {
    this.borrador.set(null);
    this.abierto.set(false);
    this.editado.set(null);
    this.copiado.set('');
    this.error.set('');
    if (id === null) return;
    try {
      const b = await this.api.get<Borrador>(`/llamadas/${id}/denuncia`);
      if (id === this.llamada()) this.borrador.set(b);
    } catch (err) {
      if (id === this.llamada()) this.error.set(`No se pudo preparar la orientación: ${apiError(err)}.`);
    }
  }

  private texto(): string {
    return this.editado() ?? this.borrador()?.markdown ?? '';
  }

  async copiar(): Promise<void> {
    try {
      await navigator.clipboard.writeText(this.texto());
      this.copiado.set('Copiado. Péguelo en el formulario o el correo de la entidad que eligió.');
    } catch {
      this.copiado.set('No se pudo copiar: seleccione el texto y cópielo a mano.');
    }
  }

  descargar(): void {
    const enlace = document.createElement('a');
    enlace.href = URL.createObjectURL(new Blob([this.texto()], { type: 'text/markdown;charset=utf-8' }));
    enlace.download = `denuncia-llamada-${this.llamada()}.md`;
    enlace.click();
    setTimeout(() => URL.revokeObjectURL(enlace.href), 1000);
  }
}
