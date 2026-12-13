import { ChangeDetectionStrategy, Component, ElementRef, OnDestroy, OnInit, computed, inject, signal, viewChild } from '@angular/core';

import { Api, apiError, rol } from '../../core/api';
import { campos, haceDias, hoy } from '../../core/formulario';
import { Factura, Gasto } from '../../core/gasto';
import { aPesos, pesos } from '../../core/pesos';
import { datosReales } from '../../core/sesion';
import { Asignacion, Cupo } from '../cupo/cupo.service';
import { EnlacesQr, hojaQr } from '../radar/hoja-qr';
import { FacturaLeida, leerFactura } from './factura-xml';

const BLOQUEOS: Record<string, string> = {
  F1: 'CUFE repetido',
  F2: 'Supera lo que quedaba del contrato',
  F3: 'El NIT no es el del proveedor',
  F6: 'La DIAN (simulada) no tiene ese CUFE',
  F7: 'Está anulada en la DIAN (simulada)',
  F8: 'Endosada en RADIAN (037): el pago es de otro',
  F9: 'Con reclamo en RADIAN (031)',
};

const DIAN = { valida: 'válida', no_existe: 'no existe', anulada: 'anulada', sin_respuesta: 'no respondió' };
const SECOP = { sin_cobros: 'sin cobros anteriores', cobrada: 'ya se cobró en otro contrato', sin_consultar: 'sin consultar' };

/** Cada nivel tiene su dibujo, para no depender del color. */
const ICONOS = { rojo: 'm9 9 6 6m0-6-6 6', amarillo: 'M12 7v5l3 2', verde: 'm8 12 3 3 5-6' };

@Component({
  selector: 'app-facturas-page',
  templateUrl: './facturas-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FacturasPage implements OnInit, OnDestroy {
  private readonly gasto = inject(Gasto);
  private readonly cupo = inject(Cupo);
  private readonly api = inject(Api);
  private readonly ventana = viewChild.required<ElementRef<HTMLDialogElement>>('ventana');

  readonly pesos = pesos;
  /** La llamada trae cuatro respuestas simuladas: con datos reales no se ofrece. */
  readonly datosReales = datosReales;
  readonly haceDias = haceDias;
  readonly hoy = hoy();
  readonly rol = rol;
  readonly dian = DIAN;
  readonly secop = SECOP;
  readonly iconos = ICONOS;
  readonly facturas = this.gasto.facturas;
  readonly contratos = computed(() => this.cupo.asignaciones().filter((a) => a.estado === 'aceptada'));

  readonly cargado = signal(false);
  readonly errorCarga = signal('');
  readonly enviando = signal(false);
  readonly error = signal('');
  readonly aviso = signal('');
  readonly leida = signal('');
  readonly leyendo = signal(false);
  readonly contratoId = signal(0);
  readonly recibiendo = signal<Factura | null>(null);
  readonly errorRecibido = signal('');

  /** Las horas de maquinaria piden máquinas y días, para comprobar que sean posibles. */
  readonly porHoras = computed(() => /^horas?$/i.test(this.contrato(this.contratoId())?.unidad ?? ''));

  readonly resumen = computed(() => {
    const frenadas = this.facturas().filter((f) => f.pendientes.length).length;
    const listas = this.facturas().filter((f) => f.estado === 'registrada' && !f.pendientes.length).length;
    return `${frenadas} con el pago frenado y ${listas} ${listas === 1 ? 'lista' : 'listas'} para pagar.`;
  });

  private reloj = 0;

  ngOnInit(): void {
    void this.cargar();
    // Mientras una llamada espera respuesta, la pantalla se actualiza sola.
    this.reloj = window.setInterval(() => {
      if (this.gasto.llamadas().some((l) => l.respuesta === null)) {
        void this.cargar();
      }
    }, 2000);
  }

  ngOnDestroy(): void {
    clearInterval(this.reloj);
  }

  async cargar(): Promise<void> {
    try {
      await Promise.all([this.gasto.cargarFacturas(), this.gasto.cargarLlamadas(), this.cupo.cargar()]);
      this.cargado.set(true);
      this.errorCarga.set('');
    } catch (err) {
      this.errorCarga.set(`No se pudieron leer las facturas: ${apiError(err)}.`);
    }
  }

  estado(f: Factura): string {
    switch (f.estado) {
      case 'pagada': return 'Pagada';
      case 'rechazada': return 'Rechazada por el revisor';
      case 'bloqueada': return `Bloqueada. ${BLOQUEOS[f.regla ?? '']}${f.faltante ? `, por ${pesos(f.faltante)}` : ''}.`;
      default: return f.nivel === 'verde' ? 'Lista para pagar' : f.nivel === 'rojo' ? 'Pago frenado por una alerta'
        : f.recibida < f.cantidad ? 'Falta el recibido' : this.enLlamada(f) ? 'Llamando a los beneficiarios'
        : 'Recibida, sin confirmar con los beneficiarios';
    }
  }

  /** Vacío si todavía no se ha llamado. */
  beneficiarios(f: Factura): string {
    const ronda = this.gasto.llamadas().filter((l) => l.facturaId === f.id);
    const cuenta = (r: string) => ronda.filter((l) => l.respuesta === r).length;
    const partes = [[cuenta('si'), 'sí'], [cuenta('no'), 'no'], [cuenta('incompleto'), 'menos de lo acordado'],
      [cuenta('no_sabe'), 'sin saber'], [cuenta('no_contesta'), 'no contestaron'], [ronda.filter((l) => l.respuesta === null).length, 'sin contestar']] as const;
    return ronda.length ? `${ronda.length} beneficiarios (${ronda.filter((l) => l.simulada).length} simulados). ¿Recibieron? `
      + partes.filter(([n]) => n).map(([n, texto]) => `${n} ${texto}`).join(', ') + '.' : '';
  }

  /** Hay una llamada de esta factura que nadie ha contestado. */
  enLlamada(f: Factura): boolean {
    return this.gasto.llamadas().some((l) => l.facturaId === f.id && l.respuesta === null);
  }

  llamar(factura: Factura): Promise<void> {
    return this.ronda(`/facturas/${factura.id}/llamadas`, 'No se llamó');
  }

  /** Nadie contestó: el pago pasa a decisión del revisor. */
  cerrarLlamadas(factura: Factura): Promise<void> {
    return this.ronda(`/facturas/${factura.id}/llamadas/cerrar`, 'No se cerró la llamada');
  }

  private async ronda(ruta: string, siFalla: string): Promise<void> {
    this.enviando.set(true);
    this.error.set('');
    this.aviso.set('');
    try {
      await this.gasto.enviar(ruta);
    } catch (err) {
      this.error.set(`${siFalla}: ${apiError(err)}.`);
    } finally {
      await this.cargar();
      this.enviando.set(false);
    }
  }

  contrato(id: number): Asignacion | undefined {
    return this.cupo.asignaciones().find((a) => a.id === id);
  }

  porFacturar(a: Asignacion): number {
    return a.valor - this.facturas()
      .filter((f) => f.asignacionId === a.id && (f.estado === 'registrada' || f.estado === 'pagada'))
      .reduce((suma, f) => suma + f.total, 0);
  }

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
    this.aviso.set('');
    if (!cantidad || !precioUnitario) {
      this.error.set('La cantidad y el precio van en números enteros mayores que cero, por ejemplo 1.500.000.');
      return;
    }
    this.enviando.set(true);
    try {
      const nueva = await this.gasto.enviar<Factura>('/facturas', {
        ...datos, cantidad, precioUnitario, asignacionId: Number(datos['asignacionId']),
        maquinas: Number(datos['maquinas']) || null, dias: Number(datos['dias']) || null,
      });
      formulario.reset();
      this.contratoId.set(0);
      this.leida.set('');
      this.aviso.set(`Factura ${nueva.numero} registrada por ${pesos(nueva.total)}. El pago está frenado hasta resolver lo pendiente.`);
    } catch (err) {
      const { regla, faltante } = (err as { error?: { regla?: string; faltante?: number } }).error ?? {};
      this.error.set(
        `${regla ? 'Factura bloqueada' : 'No se registró'}: ${apiError(err)}${faltante ? `, por ${pesos(faltante)}` : ''}.` +
          (regla ? ' El intento quedó en la auditoría.' : ''),
      );
    } finally {
      await this.cargar();
      this.enviando.set(false);
    }
  }

  abrirRecibido(factura: Factura): void {
    this.errorRecibido.set('');
    this.recibiendo.set(factura);
    this.ventana().nativeElement.showModal();
  }

  async recibir(evento: Event): Promise<void> {
    evento.preventDefault();
    const formulario = evento.currentTarget as HTMLFormElement;
    const datos = campos(evento);
    this.enviando.set(true);
    this.errorRecibido.set('');
    try {
      await this.gasto.enviar(`/facturas/${this.recibiendo()?.id}/recibido`, { ...datos, cantidad: aPesos(datos['cantidad']) ?? 0 });
      formulario.reset();
      this.ventana().nativeElement.close();
      this.aviso.set('');
      await this.cargar();
    } catch (err) {
      this.errorRecibido.set(`No se guardó: ${apiError(err)}.`);
    } finally {
      this.enviando.set(false);
    }
  }

  /**
   * La hoja con el QR de la orden de entrega (radar ciudadano), para imprimirla y dejarla con la comunidad. La ventana
   * se abre antes de esperar a la API, como el expediente: si no, el navegador la bloquea.
   */
  async imprimirQr(factura: Factura): Promise<void> {
    const vista = window.open('', '_blank');
    this.error.set('');
    try {
      const id = factura.asignacionId;
      const [svg, enlaces] = await Promise.all([
        this.api.textoConRol(`/entregas/qr/${id}.svg`),
        this.api.textoConRol(`/entregas/qr/${id}`).then((t) => JSON.parse(t) as EnlacesQr),
      ]);
      const a = this.contrato(id);
      const pagina = URL.createObjectURL(new Blob([hojaQr(svg, enlaces, a ? `${a.item} en ${a.municipio}` : 'Orden de entrega')],
        { type: 'text/html;charset=utf-8' }));
      if (vista) {
        vista.location.href = pagina;
      }
      setTimeout(() => URL.revokeObjectURL(pagina), 60_000);
    } catch (err) {
      vista?.close();
      this.error.set(`No se pudo sacar el QR de la entrega: ${apiError(err)}.`);
    }
  }

  async pagar(factura: Factura): Promise<void> {
    this.enviando.set(true);
    this.error.set('');
    try {
      await this.gasto.enviar(`/facturas/${factura.id}/pagar`);
      this.aviso.set(`Pago de la factura ${factura.numero} registrado por ${pesos(factura.total)}.`);
    } catch (err) {
      this.error.set(`No se pagó: ${apiError(err)}.`);
    } finally {
      await this.cargar();
      this.enviando.set(false);
    }
  }
}
