import { ChangeDetectionStrategy, Component, ElementRef, computed, viewChild } from '@angular/core';

import { abrirAyuda, abrirTour } from '../core/guia';
import { pantallaDe } from '../core/modulos';
import { PERFILES } from '../core/perfiles';
import { datosReales, yo } from '../core/sesion';
import { rutaAbierta } from './hilo';

/** Los seis pasos del contrato con el cargo que los hace, como los reparte RolesConfig en el back. */
const PASOS: [string, string][] = [
  ['Contrato', PERFILES['ordenador'].nombre],
  ['Factura', PERFILES['ordenador'].nombre],
  ['Recibido', PERFILES['supervisor'].nombre],
  ['Llamada a la familia', PERFILES['supervisor'].nombre],
  ['Pago', PERFILES['tesorero'].nombre],
  ['Auditoría', 'Se sella sola'],
];

const PREGUNTAS: [string, string][] = [
  ['¿Por qué no puedo hacer algo?', 'Le toca a otro cargo. Toca «Seguir como…» o cámbialo en «Actúas como», en el menú.'],
  ['¿Por qué se bloqueó un contrato?', 'Se pasa del tope del rubro o del saldo de quien paga, o el proveedor no está aprobado. El motivo sale en pantalla y el intento queda en la auditoría.'],
  ['¿Por qué no deja pagar?', 'Falta el recibido, falta preguntarle a la familia o hay una alerta abierta. El contrato muestra cuál de las tres.'],
  ['¿Qué es simulado?', 'Todo lo que diga «simulada»: la consulta a la DIAN, si no está conectada, y cuatro de las cinco respuestas de las familias.'],
];

/** «Ayuda»: la pantalla abierta, quién hace cada paso y las dudas comunes. */
@Component({
  selector: 'app-ayuda',
  template: `
    <dialog #d aria-labelledby="ayuda-titulo" (click)="$event.target === d && d.close()">
      <div class="cabeza">
        <h2 id="ayuda-titulo">{{ pantalla().nombre }}</h2>
        <button type="button" class="link" (click)="d.close()">Cerrar</button>
      </div>
      <p>{{ pantalla().frase }} {{ pantalla().ayuda }}</p>
      @if (cargos(); as texto) { <p class="muted">Actúa aquí: {{ texto }}.</p> }

      <h3>Los pasos de un contrato</h3>
      <ol>
        @for (p of pasos; track p[0]) { <li><strong>{{ p[0] }}</strong><span>{{ p[1] }}</span></li> }
      </ol>

      <h3>Dudas comunes</h3>
      @for (q of preguntas; track q[0]) {
        <details name="dudas"><summary>{{ q[0] }}</summary><p>{{ q[1] }}</p></details>
      }

      <div class="row">
        <button type="button" class="ghost" (click)="d.close(); introduccion()">Ver la introducción</button>
        @if (yo()?.demo && !datosReales()) { <button type="button" class="ghost" (click)="d.close(); tour()">Tour de la demo</button> }
      </div>
    </dialog>
  `,
  styles: `
    dialog { width: min(34rem, calc(100vw - 2rem)); max-height: calc(100dvh - 2rem); overflow-y: auto; padding: 1.25rem 1.5rem; overscroll-behavior: contain; }
    .cabeza { display: flex; align-items: baseline; justify-content: space-between; gap: 1rem; }
    h2 { margin: 0 0 .5rem; font: 600 1.375rem/1.2 var(--sans); letter-spacing: -.02em; text-transform: none; }
    h3 { margin: 1rem 0 .35rem; font-size: 1rem; font-weight: 600; }
    p { margin: 0 0 .4rem; text-wrap: pretty; }
    ol { margin: 0; padding: 0; list-style: none; counter-reset: paso; }
    li { display: grid; grid-template-columns: 1.5rem minmax(0, 1fr) auto; padding: .2rem 0; border-top: 1px solid var(--line); counter-increment: paso; }
    li::before { content: counter(paso); color: var(--muted); font-variant-numeric: tabular-nums; }
    li strong { font-weight: 500; }
    li span { color: var(--muted); text-align: right; }
    details { border-top: 1px solid var(--line); }
    summary { padding: .35rem 0; font-weight: 500; cursor: pointer; }
    .row { margin-top: 1rem; }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Ayuda {
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('d');
  private readonly ruta = rutaAbierta();

  readonly yo = yo;
  readonly datosReales = datosReales;
  readonly pasos = PASOS;
  readonly preguntas = PREGUNTAS;
  readonly pantalla = computed(() => pantallaDe(this.ruta()));
  readonly cargos = computed(() => Object.values(PERFILES)
    .filter((p) => p.rutas.includes(this.pantalla().ruta)).map((p) => p.nombre.toLowerCase()).join(', '));
  readonly introduccion = abrirAyuda;
  readonly tour = () => abrirTour();

  abrir(): void {
    this.dialogo().nativeElement.showModal();
  }
}
