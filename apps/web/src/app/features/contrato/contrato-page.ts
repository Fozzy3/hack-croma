import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { ChangeDetectionStrategy, Component, OnInit, computed, effect, inject, input, signal, untracked, viewChild } from '@angular/core';

import { Api, apiError, rol } from '../../core/api';
import { campos, hoy } from '../../core/formulario';
import { Gasto, Llamada } from '../../core/gasto';
import { Paso, alertasDe, facturaQueManda, hilo, sigue } from '../../core/hilo';
import { aPesos, pesos } from '../../core/pesos';
import { datosReales } from '../../core/sesion';
import { enVivo } from '../../core/vivo';
import { MarcaPaso } from '../../shared/hilo';
import { SeguirComo } from '../../shared/seguir-como';
import { AlertaAbierta } from '../alertas/alerta-abierta';
import { Asignacion, Cupo, porQueNo } from '../cupo/cupo.service';
import { RegistrarFactura } from '../facturas/registrar-factura';
import { porQueBloqueada, respuestas, verificada } from '../facturas/textos';
import { Ciudadania } from '../ciudadania/ciudadania';
import { RutasPanel } from '../ciudadania/rutas-panel';
import { Celular } from '../llamada/celular';
import { DenunciaAsistida } from '../llamada/denuncia-asistida';
import { EnlacesQr, hojaQr } from '../radar/hoja-qr';

/** Un contrato de principio a fin: a la izquierda el recorrido, a la derecha solo el paso que sigue. */
@Component({
  selector: 'app-contrato-page',
  imports: [AlertaAbierta, Celular, DenunciaAsistida, MarcaPaso, RegistrarFactura, RouterLink, RutasPanel, SeguirComo],
  templateUrl: './contrato-page.html',
  styleUrl: './contrato-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ContratoPage implements OnInit {
  private readonly api = inject(Api);
  private readonly gasto = inject(Gasto);
  private readonly cupo = inject(Cupo);
  readonly ciudadania = inject(Ciudadania);

  /** De la dirección: /contrato/:id. */
  readonly id = input.required<string>();

  readonly pesos = pesos;
  /** Con datos reales nada es simulado: solo llama el supervisor y contesta una persona. */
  readonly datosReales = datosReales;
  readonly hoy = hoy();
  readonly rol = rol;
  readonly porQueNo = porQueNo;
  readonly porQueBloqueada = porQueBloqueada;

  readonly cargado = signal(false);
  readonly errorCarga = signal('');
  readonly enviando = signal(false);
  readonly error = signal('');
  /** La factura que se mira, si no es la que manda. 0: se va a registrar otra. */
  readonly elegida = signal<number | null>(null);
  readonly contestada = signal<number | null>(null);

  readonly contrato = computed(() => this.cupo.asignaciones().find((a) => a.id === Number(this.id())));
  readonly facturas = computed(() => this.gasto.facturas().filter((f) => f.asignacionId === Number(this.id())));
  readonly factura = computed(() => {
    const id = this.elegida();
    return id === null ? facturaQueManda(Number(this.id()), this.facturas()) : this.facturas().find((f) => f.id === id);
  });
  readonly alertas = computed(() => alertasDe(Number(this.id()), this.factura()?.id, this.gasto.alertas()));
  readonly pasos = computed(() => {
    const c = this.contrato();
    return c ? hilo(c, this.factura(), this.gasto.alertas()) : [];
  });
  readonly sigue = computed(() => sigue(this.pasos()));
  readonly porFacturar = computed(() => (this.contrato()?.valor ?? 0)
    - this.facturas().filter((f) => f.estado === 'registrada' || f.estado === 'pagada').reduce((suma, f) => suma + f.total, 0));
  readonly ronda = computed(() => this.gasto.llamadas().filter((l) => l.facturaId === this.factura()?.id).sort((x, y) => x.id - y.id));
  readonly sonando = computed(() => this.ronda().some((l) => l.respuesta === null));

  private readonly celular = viewChild(Celular);
  /** En vivo. En plena llamada solo las respuestas: recargar todo cambiaría de paso y la cortaría; al colgar se recarga. */
  private readonly enVivo = enVivo(['cupo', 'facturas', 'llamadas', 'alertas'],
    () => this.celular()?.fase() === 'hablando' ? this.gasto.cargarLlamadas() : this.cargar());

  constructor() {
    const titulo = inject(Title);
    effect(() => {
      const c = this.contrato();
      if (c) titulo.setTitle(c.item);
    });
    // El asistente o un enlace puede pasar de un contrato a otro sin salir de la página.
    effect(() => {
      this.id();
      untracked(() => {
        this.elegida.set(null);
        this.contestada.set(null);
        this.error.set('');
      });
    });
  }

  ngOnInit(): void {
    void this.cargar();
  }

  async cargar(): Promise<void> {
    try {
      await Promise.all([this.cupo.cargar(), this.gasto.cargarFacturas(), this.gasto.cargarAlertas(), this.gasto.cargarLlamadas()]);
      this.cargado.set(true);
      this.errorCarga.set('');
    } catch (err) {
      this.errorCarga.set(`No se pudo leer el contrato: ${apiError(err)}.`);
    }
  }

  /** Lo que queda escrito bajo cada paso ya hecho. */
  resultado(id: Paso['id']): string {
    const f = this.factura();
    switch (id) {
      case 'contrato': return pesos(this.contrato()?.valor ?? 0);
      case 'factura': return f ? `${f.numero}, ${pesos(f.total)}` : '';
      case 'recibido': return f ? `${f.recibida} de ${f.cantidad}` : '';
      case 'llamada': return f ? respuestas(f, this.gasto.llamadas()) : '';
      case 'pago': return f ? pesos(f.total) : '';
      case 'sello': return '';
    }
  }

  verificada(): string {
    const f = this.factura();
    return f ? verificada(f) : '';
  }

  /** Sin cantidades: quien contesta después no debe saber cuánto dijeron las otras. */
  dijo(l: Llamada): string {
    const texto = { si: 'Le llegó', no: 'No le llegó', incompleto: 'Le llegó menos', no_sabe: 'No sabe', no_contesta: 'No contestó' };
    return l.respuesta ? texto[l.respuesta] + (l.simulada ? ' (simulada)' : '') + (l.pidioPersona ? '. Pide que la llame una persona' : '') : 'Falta que conteste';
  }

  /** Si se bloqueó, el formulario sigue abierto con el motivo. */
  registrada(paso: boolean): void {
    if (paso) this.elegida.set(null);
    void this.cargar();
  }

  async colgada(llamada: number | null): Promise<void> {
    this.contestada.set(llamada);
    await this.cargar();
  }

  async recibir(evento: Event): Promise<void> {
    evento.preventDefault();
    const datos = campos(evento);
    await this.hacer('No se guardó', 'recibido', { ...datos, cantidad: aPesos(datos['cantidad']) ?? 0 });
  }

  cerrarLlamadas(): Promise<void> {
    return this.hacer('No se cerró la llamada', 'llamadas/cerrar');
  }

  pagar(): Promise<void> {
    return this.hacer('No se pagó', 'pagar');
  }

  private async hacer(falla: string, accion: string, cuerpo: unknown = {}): Promise<void> {
    this.enviando.set(true);
    this.error.set('');
    try {
      await this.gasto.enviar(`/facturas/${this.factura()?.id}/${accion}`, cuerpo);
    } catch (err) {
      this.error.set(`${falla}: ${apiError(err)}.`);
    } finally {
      await this.cargar();
      this.enviando.set(false);
    }
  }

  /**
   * La hoja con el QR de la orden de entrega (radar ciudadano), para imprimirla y dejarla con la comunidad. La ventana
   * se abre antes de esperar a la API, como el expediente: si no, el navegador la bloquea.
   */
  async imprimirQr(a: Asignacion): Promise<void> {
    const vista = window.open('', '_blank');
    this.error.set('');
    try {
      const id = a.id;
      const [svg, enlaces] = await Promise.all([
        this.api.textoConRol(`/entregas/qr/${id}.svg`),
        this.api.textoConRol(`/entregas/qr/${id}`).then((t) => JSON.parse(t) as EnlacesQr),
      ]);
      const pagina = URL.createObjectURL(new Blob([hojaQr(svg, enlaces, `${a.item} en ${a.municipio}`)],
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
}
