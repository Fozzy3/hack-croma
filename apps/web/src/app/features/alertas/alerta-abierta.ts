import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, computed, inject, input, output, signal, viewChild } from '@angular/core';

import { apiError, rol } from '../../core/api';
import { campos } from '../../core/formulario';
import { Alerta, Gasto } from '../../core/gasto';
import { paginaImprimible } from '../../core/imprimible';
import { pesos } from '../../core/pesos';

export const TIPOS: Record<string, string | undefined> = {
  antecedentes: 'Antecedentes',
  empresa_reciente: 'Empresa reciente',
  sin_contratos: 'Sin contratos previos',
  sin_beneficiarios: 'Sin beneficiarios finales',
  direccion_repetida: 'Dirección repetida',
  sobreprecio: 'Posible sobreprecio',
  sin_referencia: 'Sin precio de referencia',
  precio_sin_verificar: 'Precio sin verificar',
  actividad_distinta: 'Actividad distinta al rubro',
  posible_duplicada: 'Posible duplicada',
  fecha_anterior: 'Factura anterior a la emergencia',
  cantidad_imposible: 'Cantidad imposible',
  sin_verificar: 'Proveedor sin verificar',
  contratos_no_coinciden: 'Contratos previos que no coinciden',
  matricula_no_coincide: 'Fecha de creación que no coincide',
  multas_secop: 'Multas en SECOP',
  direccion_en_secop: 'Dirección compartida en SECOP',
  posible_duplicidad_entre_actores: 'Otro actor ya compró lo mismo',
  compra_duplicada_actores: 'Compra duplicada entre actores (3W)',
  colusion_rojo: 'Cotizaciones en rojo: posible acuerdo entre empresas',
  colusion_amarillo: 'Cotizaciones con una señal por revisar',
  cobrada_en_secop: 'Ya cobrada en SECOP',
  cobro_sin_verificar: 'Cobro en SECOP sin verificar',
  sin_respuesta: 'Los beneficiarios no contestaron',
  beneficiario_no_recibio: 'Un beneficiario dice que no recibió lo acordado',
  entrega_incompleta: 'Una familia reporta menos de lo facturado',
  atributo_distinto: 'Una familia describe algo distinto a lo facturado',
  telefono_compartido: 'El mismo teléfono para varias familias',
  urgencia_sin_justificacion_reforzada: 'Fase 3 de la urgencia sin justificación reforzada',
  entrega_fantasma: 'La comunidad dice que la entrega no llegó',
};

/** Los motivos que acepta la API, según la decisión. */
export const MOTIVOS: Record<string, string> = {
  riesgo_confirmado: 'Riesgo confirmado',
  sin_soporte: 'Sin soporte que lo explique',
  falso_positivo: 'Falso positivo de la regla',
  justificado: 'Justificado por el contexto',
  dato_erroneo: 'Dato de entrada erróneo',
  otro: 'Otro',
};
const AL_CONFIRMAR = ['riesgo_confirmado', 'sin_soporte', 'otro'];
const AL_LIBERAR = ['falso_positivo', 'justificado', 'dato_erroneo', 'otro'];

/** Una alerta abierta con lo que se puede hacer con ella. La usan Alertas y la página del contrato. */
@Component({
  selector: 'app-alerta-abierta',
  imports: [DatePipe],
  templateUrl: './alerta-abierta.html',
  styles: `
    :host { display: block; }
    .sobre { font-weight: 400; color: var(--muted); } .sobre::before { content: '· '; }
    @media (max-width: 560px) { .acciones-alerta { display: grid; grid-template-columns: 1fr 1fr; width: 100%; } .acciones-alerta .link { text-align: left; } .acciones-alerta .ghost:nth-last-child(2) { grid-column: 1; } }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AlertaAbierta {
  private readonly gasto = inject(Gasto);
  private readonly ventana = viewChild.required<ElementRef<HTMLDialogElement>>('ventana');

  readonly alerta = input.required<Alerta>();
  readonly resuelta = output<void>();

  readonly tipos = TIPOS;
  readonly motivos = MOTIVOS;
  readonly rol = rol;
  /** El expediente para la Contraloría lo exportan el supervisor y el coordinador. */
  readonly puedeExportar = computed(() => rol() === 'supervisor' || rol() === 'coordinador');
  readonly liberar = signal(true);
  readonly motivosPosibles = computed(() => (this.liberar() ? AL_LIBERAR : AL_CONFIRMAR));
  readonly enviando = signal(false);
  readonly exportando = signal(false);
  readonly error = signal('');
  readonly errorAccion = signal('');
  /** Texto de la IA, o «…» mientras llega. */
  readonly explicacion = signal('');

  /** Lo que pasa con cada decisión, para decirlo antes de tomarla. */
  efecto(liberar: boolean): string {
    const alerta = this.alerta();
    if (alerta.proveedorId) {
      return liberar ? 'El proveedor podrá recibir contratos si no le quedan más alertas.' : 'El proveedor quedará rechazado.';
    }
    if (alerta.asignacionId && alerta.tipo === 'colusion_amarillo' && liberar) {
      return 'El contrato ya usa el cupo: solo se cierra la alerta.';
    }
    if (alerta.asignacionId) {
      return liberar ? 'El contrato pasará a usar el cupo del rubro, si todavía alcanza.' : 'El contrato quedará rechazado.';
    }
    return liberar ? 'Esta alerta dejará de frenar el pago.' : 'La factura quedará rechazada.';
  }

  async explicar(): Promise<void> {
    this.explicacion.set('…');
    this.errorAccion.set('');
    try {
      this.explicacion.set((await this.gasto.enviar<{ texto: string }>(`/ai/alertas/${this.alerta().id}/explicacion`)).texto);
    } catch (err) {
      this.explicacion.set('');
      this.errorAccion.set(`No se pudo explicar la alerta: ${apiError(err)}.`);
    }
  }

  async exportar(): Promise<void> {
    this.exportando.set(true);
    this.errorAccion.set('');
    try {
      await exportarExpediente(this.gasto, this.alerta().id);
    } catch (err) {
      this.errorAccion.set(`No se pudo exportar el expediente: ${apiError(err)}.`);
    } finally {
      this.exportando.set(false);
    }
  }

  abrir(liberar: boolean): void {
    this.error.set('');
    this.liberar.set(liberar);
    this.ventana().nativeElement.showModal();
  }

  async resolver(evento: Event): Promise<void> {
    evento.preventDefault();
    const formulario = evento.currentTarget as HTMLFormElement;
    const datos = campos(evento);
    this.enviando.set(true);
    this.error.set('');
    try {
      await this.gasto.enviar(`/alertas/${this.alerta().id}/${this.liberar() ? 'liberar' : 'confirmar'}`, datos);
      formulario.reset();
      this.ventana().nativeElement.close();
      this.resuelta.emit();
    } catch (err) {
      const faltante = (err as { error?: { faltante?: number } }).error?.faltante;
      this.error.set(`No se guardó: ${apiError(err)}${faltante ? `, faltan ${pesos(faltante)}` : ''}.`);
    } finally {
      this.enviando.set(false);
    }
  }
}

/**
 * Descarga el JSON (con su SHA-256) y abre la vista para imprimir. La ventana se abre antes de esperar a la API:
 * si se abre después, el navegador la toma por una ventana emergente y la bloquea.
 */
export async function exportarExpediente(gasto: Gasto, id: number): Promise<void> {
  const vista = window.open('', '_blank');
  try {
    const [json, md] = await Promise.all([gasto.expediente(id, 'json'), gasto.expediente(id, 'md')]);
    descargar(json, `expediente-alerta-${id}.json`, 'application/json');
    const pagina = URL.createObjectURL(
      new Blob([paginaImprimible(md, `Expediente alerta #${id}`)], { type: 'text/html;charset=utf-8' }),
    );
    if (vista) {
      vista.location.href = pagina;
    } else {
      descargar(md, `expediente-alerta-${id}.md`, 'text/markdown');
    }
    setTimeout(() => URL.revokeObjectURL(pagina), 60_000);
  } catch (err) {
    vista?.close();
    throw err;
  }
}

function descargar(contenido: string, nombre: string, tipo: string): void {
  const url = URL.createObjectURL(new Blob([contenido], { type: `${tipo};charset=utf-8` }));
  const enlace = document.createElement('a');
  enlace.href = url;
  enlace.download = nombre;
  enlace.click();
  setTimeout(() => URL.revokeObjectURL(url), 10_000);
}
