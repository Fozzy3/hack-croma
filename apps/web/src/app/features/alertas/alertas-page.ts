import { DatePipe, KeyValuePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';

import { apiError, rol } from '../../core/api';
import { campos } from '../../core/formulario';
import { Alerta, Gasto } from '../../core/gasto';
import { paginaImprimible } from '../../core/imprimible';
import { pesos } from '../../core/pesos';
import { ReportesCiudadanos } from '../veeduria/reportes-ciudadanos';
import { ProtegidoBanner } from './protegido-banner';
import { enVivo } from '../../core/vivo';

const TIPOS: Record<string, string | undefined> = {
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
  entrega_fantasma: 'La comunidad dice que la entrega no llegó (radar ciudadano, F10)',
};

/** Los motivos que acepta la API, según la decisión. */
const MOTIVOS: Record<string, string> = {
  riesgo_confirmado: 'Riesgo confirmado',
  sin_soporte: 'Sin soporte que lo explique',
  falso_positivo: 'Falso positivo de la regla',
  justificado: 'Justificado por el contexto',
  dato_erroneo: 'Dato de entrada erróneo',
  otro: 'Otro',
};
const AL_CONFIRMAR = ['riesgo_confirmado', 'sin_soporte', 'otro'];
const AL_LIBERAR = ['falso_positivo', 'justificado', 'dato_erroneo', 'otro'];

@Component({
  selector: 'app-alertas-page',
  imports: [DatePipe, KeyValuePipe, ReportesCiudadanos, ProtegidoBanner],
  templateUrl: './alertas-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AlertasPage implements OnInit {
  private readonly gasto = inject(Gasto);
  private readonly ventana = viewChild.required<ElementRef<HTMLDialogElement>>('ventana');

  readonly tipos = TIPOS;
  readonly motivos = MOTIVOS;
  readonly precision = this.gasto.precision;
  readonly motivosDe = (liberar: boolean): string[] => (liberar ? AL_LIBERAR : AL_CONFIRMAR);
  readonly rol = rol;
  /** El expediente para la Contraloría lo exportan el revisor y el coordinador. */
  readonly puedeExportar = computed(() => rol() === 'revisor' || rol() === 'coordinador');
  readonly exportando = signal<number | null>(null);
  readonly abiertas = computed(() => this.gasto.alertas().filter((a) => a.estado === 'abierta'));
  readonly resueltas = computed(() => this.gasto.alertas().filter((a) => a.estado !== 'abierta'));

  readonly cargado = signal(false);
  readonly errorCarga = signal('');
  readonly decision = signal<{ alerta: Alerta; liberar: boolean } | null>(null);
  readonly enviando = signal(false);
  readonly error = signal('');
  /** Texto de la IA por alerta, o «…» mientras llega. */
  readonly explicaciones = signal<Record<number, string | undefined>>({});

  /** En vivo: cuando la API avisa un cambio en estas áreas, se vuelve a pedir en silencio. */
  private readonly enVivo = enVivo(['alertas'], () => this.cargar());

  ngOnInit(): void {
    void this.cargar();
  }

  async cargar(): Promise<void> {
    try {
      await Promise.all([this.gasto.cargarAlertas(), this.gasto.cargarPrecision()]);
      this.cargado.set(true);
      this.errorCarga.set('');
    } catch (err) {
      this.errorCarga.set(`No se pudieron leer las alertas: ${apiError(err)}.`);
    }
  }

  /** 0,75 → «75 %»; sin decisiones todavía, «—». */
  porcentaje(valor: number | null): string {
    return valor === null ? '—' : `${Math.round(valor * 100)} %`;
  }

  /** Lo que pasa con cada decisión, para decirlo antes de tomarla. */
  efecto(alerta: Alerta, liberar: boolean): string {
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

  async explicar(alerta: Alerta): Promise<void> {
    const poner = (texto: string | undefined) => this.explicaciones.update((e) => ({ ...e, [alerta.id]: texto }));
    poner('…');
    this.errorCarga.set('');
    try {
      poner((await this.gasto.enviar<{ texto: string }>(`/ai/alertas/${alerta.id}/explicacion`)).texto);
    } catch (err) {
      poner(undefined);
      this.errorCarga.set(`No se pudo explicar la alerta: ${apiError(err)}.`);
    }
  }

  /**
   * Descarga el JSON (con su SHA-256) y abre la vista para imprimir. La ventana se abre antes de esperar a la API:
   * si se abre después, el navegador la toma por una ventana emergente y la bloquea.
   */
  async exportar(alerta: Alerta): Promise<void> {
    const vista = window.open('', '_blank');
    this.exportando.set(alerta.id);
    this.errorCarga.set('');
    try {
      const [json, md] = await Promise.all([this.gasto.expediente(alerta.id, 'json'), this.gasto.expediente(alerta.id, 'md')]);
      descargar(json, `expediente-alerta-${alerta.id}.json`, 'application/json');
      const pagina = URL.createObjectURL(
        new Blob([paginaImprimible(md, `Expediente alerta #${alerta.id}`)], { type: 'text/html;charset=utf-8' }),
      );
      if (vista) {
        vista.location.href = pagina;
      } else {
        descargar(md, `expediente-alerta-${alerta.id}.md`, 'text/markdown');
      }
      setTimeout(() => URL.revokeObjectURL(pagina), 60_000);
    } catch (err) {
      vista?.close();
      this.errorCarga.set(`No se pudo exportar el expediente: ${apiError(err)}.`);
    } finally {
      this.exportando.set(null);
    }
  }

  abrir(alerta: Alerta, liberar: boolean): void {
    this.error.set('');
    this.decision.set({ alerta, liberar });
    this.ventana().nativeElement.showModal();
  }

  async resolver(evento: Event): Promise<void> {
    evento.preventDefault();
    const formulario = evento.currentTarget as HTMLFormElement;
    const datos = campos(evento);
    const decision = this.decision();
    if (!decision) {
      return;
    }
    this.enviando.set(true);
    this.error.set('');
    try {
      await this.gasto.enviar(`/alertas/${decision.alerta.id}/${decision.liberar ? 'liberar' : 'confirmar'}`, datos);
      formulario.reset();
      this.ventana().nativeElement.close();
      await this.cargar();
    } catch (err) {
      const faltante = (err as { error?: { faltante?: number } }).error?.faltante;
      this.error.set(`No se guardó: ${apiError(err)}${faltante ? `, faltan ${pesos(faltante)}` : ''}.`);
    } finally {
      this.enviando.set(false);
    }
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
