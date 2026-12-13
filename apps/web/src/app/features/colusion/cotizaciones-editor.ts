import { ChangeDetectionStrategy, Component, OnInit, computed, input, signal } from '@angular/core';

import { Cotizacion, EmpresaBorrador, MAXIMO, MINIMO, armar, enBlanco, huellaDocumento, vacia } from './colusion';

type Campo = Exclude<keyof EmpresaBorrador, 'precios'>;

/**
 * Las cotizaciones de una misma compra: los ítems se escriben una sola vez y cada empresa pone su
 * precio. Los campos no llevan `name`: así puede ir dentro de otro formulario (el de /cupo) sin
 * mezclarse con sus datos. Quien lo usa llama a {@link armar} al enviar.
 */
@Component({
  selector: 'app-cotizaciones',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <fieldset>
      <legend>Ítems que se cotizan</legend>
      <div class="items">
        @for (item of items(); track $index; let i = $index) {
          <div class="row">
            <input class="grow" [value]="item" (input)="ponerItem(i, $event)" maxlength="200" autocomplete="off"
                   [attr.aria-label]="'Ítem ' + (i + 1)" placeholder="Tanque 2.000 L">
            <button type="button" class="link" [disabled]="items().length === 1" (click)="quitarItem(i)"
                    [attr.aria-label]="'Quitar ítem ' + (i + 1)">Quitar</button>
          </div>
        }
      </div>
      <p class="ayuda">Los precios se comparan desde tres ítems en común.</p>
      <button type="button" class="link" (click)="agregarItem()">Agregar ítem</button>
    </fieldset>

    @for (e of empresas(); track $index; let n = $index) {
      <fieldset class="empresa">
        <legend>Cotización {{ n + 1 }}{{ e.razonSocial ? ': ' + e.razonSocial : '' }}</legend>
        <div class="datos">
          <label>NIT <input [value]="e.nit" (input)="poner(n, 'nit', $event)" inputmode="numeric" autocomplete="off"
                            placeholder="900123456"></label>
          <label>Razón social <input [value]="e.razonSocial" (input)="poner(n, 'razonSocial', $event)" maxlength="500"
                                     autocomplete="off"></label>
          <label>Dirección <input [value]="e.direccion" (input)="poner(n, 'direccion', $event)" maxlength="500"
                                  autocomplete="off"></label>
        </div>
        <div class="precios">
          @for (item of items(); track $index; let i = $index) {
            <label>{{ item || 'Ítem ' + (i + 1) }}
              <input [value]="e.precios[i] ?? ''" (input)="ponerPrecio(n, i, $event)" inputmode="numeric"
                     autocomplete="off" placeholder="Precio unitario"></label>
          }
        </div>
        <details>
          <summary>Documento y propuesta (opcional){{ e.representante || e.propuesta ? ', con datos' : '' }}</summary>
          <label>Documento del representante legal
            <input [value]="e.representante" (input)="poner(n, 'representante', $event)" maxlength="100"
                   autocomplete="off" spellcheck="false"></label>
          <p class="ayuda">El documento no se guarda, solo su huella.</p>
          <label>Texto de la propuesta
            <textarea rows="3" [value]="e.propuesta" (input)="poner(n, 'propuesta', $event)" maxlength="20000"></textarea>
          </label>
        </details>
        @if (empresas().length > minimo) {
          <button type="button" class="link" (click)="quitarEmpresa(n)">Quitar cotización {{ n + 1 }}</button>
        }
      </fieldset>
    }
    @if (empresas().length < maximo) {
      <button type="button" class="ghost" (click)="agregarEmpresa()">Agregar cotización</button>
    }
  `,
  styles: `
    :host { display: grid; gap: .85rem; }
    fieldset { border: 1px solid var(--line); border-radius: var(--r-control); padding: .85rem; margin: 0; display: grid; gap: .65rem; min-width: 0; }
    legend { font: 500 .6875rem/1.4 var(--mono); text-transform: uppercase; letter-spacing: .06em; padding: 0 .3rem; }
    textarea { font: inherit; font-size: .9375rem; font-weight: 400; padding: .5rem .65rem; resize: vertical; }
    .items, .datos, .precios { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 11rem), 1fr)); gap: .65rem; }
    summary { cursor: pointer; font-size: var(--t-small); }
    details[open] { display: grid; gap: .65rem; }
    .ayuda { margin: 0 !important; }
    :host > button, fieldset > button.link { justify-self: start; }
  `,
})
export class CotizacionesEditor implements OnInit {
  /** Cuántas empresas aparecen al empezar. En /cupo el bloque es opcional y puede quedar vacío. */
  readonly inicial = input(MINIMO);

  readonly minimo = MINIMO;
  readonly maximo = MAXIMO;
  readonly items = signal<string[]>(['', '', '']);
  readonly empresas = signal<EmpresaBorrador[]>([]);
  /** Si escribieron algo en alguna cotización. */
  readonly conDatos = computed(() => this.items().some((i) => i.trim()) || this.empresas().some((e) => !enBlanco(e)));

  ngOnInit(): void {
    this.limpiar();
  }

  limpiar(): void {
    this.items.set(['', '', '']);
    this.empresas.set(Array.from({ length: this.inicial() }, () => vacia(3)));
  }

  cargar(datos: { items: string[]; empresas: EmpresaBorrador[] }): void {
    this.items.set([...datos.items]);
    this.empresas.set(datos.empresas.map((e) => ({ ...e, precios: [...e.precios] })));
  }

  /** Valida y arma el cuerpo. El documento del representante sale de aquí ya convertido en huella. */
  async armar(): Promise<{ cotizaciones: Cotizacion[] } | { error: string }> {
    const resultado = armar(this.items(), this.empresas());
    if ('error' in resultado) {
      return resultado;
    }
    for (const c of resultado.cotizaciones) {
      if (c.representante) {
        c.representante = await huellaDocumento(c.representante);
      }
    }
    return resultado;
  }

  poner(n: number, campo: Campo, evento: Event): void {
    const valor = (evento.target as HTMLInputElement).value;
    this.empresas.update((lista) => lista.map((e, i) => (i === n ? { ...e, [campo]: valor } : e)));
  }

  ponerPrecio(n: number, item: number, evento: Event): void {
    const valor = (evento.target as HTMLInputElement).value;
    this.empresas.update((lista) => lista.map((e, i) =>
      (i === n ? { ...e, precios: e.precios.map((p, j) => (j === item ? valor : p)) } : e)));
  }

  ponerItem(i: number, evento: Event): void {
    const valor = (evento.target as HTMLInputElement).value;
    this.items.update((lista) => lista.map((x, j) => (j === i ? valor : x)));
  }

  agregarItem(): void {
    this.items.update((lista) => [...lista, '']);
    this.empresas.update((lista) => lista.map((e) => ({ ...e, precios: [...e.precios, ''] })));
  }

  quitarItem(i: number): void {
    this.items.update((lista) => lista.filter((_, j) => j !== i));
    this.empresas.update((lista) => lista.map((e) => ({ ...e, precios: e.precios.filter((_, j) => j !== i) })));
  }

  agregarEmpresa(): void {
    this.empresas.update((lista) => [...lista, vacia(this.items().length)]);
  }

  quitarEmpresa(n: number): void {
    this.empresas.update((lista) => lista.filter((_, i) => i !== n));
  }
}
