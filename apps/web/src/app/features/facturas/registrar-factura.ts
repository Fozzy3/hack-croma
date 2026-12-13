import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core';

import { apiError } from '../../core/api';
import { campos, hoy } from '../../core/formulario';
import { Factura, Gasto } from '../../core/gasto';
import { aPesos, pesos } from '../../core/pesos';
import { Asignacion } from '../cupo/cupo.service';
import { FacturaLeida, leerFactura } from './factura-xml';

/** La factura de un contrato: se lee del XML o del PDF, o se llena a mano. */
@Component({
  selector: 'app-registrar-factura',
  templateUrl: './registrar-factura.html',
  styles: `
    form { grid-template-columns: repeat(2, minmax(0, 1fr)); align-items: start; }
    .ancho { grid-column: 1 / -1; }
    button { justify-self: start; }
    @media (max-width: 760px) { form { grid-template-columns: minmax(0, 1fr); } button { justify-self: stretch; } }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RegistrarFactura {
  private readonly gasto = inject(Gasto);

  readonly contrato = input.required<Asignacion>();
  /** False si una regla la bloqueó: el intento también queda guardado. */
  readonly registrada = output<boolean>();

  readonly hoy = hoy();
  readonly enviando = signal(false);
  readonly error = signal('');
  readonly leida = signal('');
  readonly leyendo = signal(false);
  /** Las horas de maquinaria piden máquinas y días, para comprobar que sean posibles. */
  readonly porHoras = computed(() => /^horas?$/i.test(this.contrato().unidad));

  async leerArchivo(evento: Event, formulario: HTMLFormElement): Promise<void> {
    const entrada = evento.target as HTMLInputElement;
    const archivo = entrada.files?.[0];
    if (!archivo) {
      return;
    }
    this.leida.set('');
    this.error.set('');
    const esPdf = archivo.type === 'application/pdf';
    let datos: (FacturaLeida & { item?: string }) | null;
    this.leyendo.set(esPdf);
    try {
      datos = esPdf ? await this.gasto.enviar<FacturaLeida & { item: string }>('/ai/facturas', archivo) : leerFactura(await archivo.text());
    } catch (err) {
      this.error.set(`No se leyó el PDF: ${apiError(err)}. Puedes llenar los campos a mano.`);
      return;
    } finally {
      this.leyendo.set(false);
      entrada.value = '';
    }
    if (!datos) {
      this.error.set('Ese archivo no es una factura electrónica en XML. Puedes llenar los campos a mano.');
      return;
    }
    const { item, ...campos } = datos;
    for (const [nombre, valor] of Object.entries(campos)) {
      (formulario.elements.namedItem(nombre) as HTMLInputElement).value = valor;
    }
    this.leida.set(esPdf
      ? `La IA leyó ${archivo.name}${item ? ` (${item})` : ''} y puede equivocarse. Compara cada dato con la factura y completa lo vacío.`
      : `Datos leídos de ${archivo.name}. Revísalos antes de registrar.`);
  }

  async registrar(evento: Event): Promise<void> {
    evento.preventDefault();
    const formulario = evento.currentTarget as HTMLFormElement;
    const datos = campos(evento);
    const cantidad = aPesos(datos['cantidad']);
    const precioUnitario = aPesos(datos['precioUnitario']);
    this.error.set('');
    if (!cantidad || !precioUnitario) {
      this.error.set('La cantidad y el precio van en números enteros mayores que cero, por ejemplo 1.500.000.');
      return;
    }
    this.enviando.set(true);
    try {
      await this.gasto.enviar<Factura>('/facturas', {
        ...datos, cantidad, precioUnitario, asignacionId: this.contrato().id,
        maquinas: Number(datos['maquinas']) || null, dias: Number(datos['dias']) || null,
      });
      formulario.reset();
      this.leida.set('');
      this.registrada.emit(true);
    } catch (err) {
      const { regla, faltante } = (err as { error?: { regla?: string; faltante?: number } }).error ?? {};
      this.error.set(
        `${regla ? 'Factura bloqueada' : 'No se registró'}: ${apiError(err)}${faltante ? `, por ${pesos(faltante)}` : ''}.` +
          (regla ? ' El intento quedó en la auditoría.' : ''),
      );
      if (regla) this.registrada.emit(false);
    } finally {
      this.enviando.set(false);
    }
  }
}
