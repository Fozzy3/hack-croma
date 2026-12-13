import {
  ChangeDetectionStrategy, Component, ElementRef, Injector, OnInit, afterNextRender, computed, inject, signal, viewChild,
} from '@angular/core';

import { apiError, rol } from '../../core/api';
import { Campos, campos } from '../../core/formulario';
import { Gasto } from '../../core/gasto';
import { Municipio, cargarMunicipios } from '../../core/municipios';
import { cortar } from '../../core/paginas';
import { aPesos, aPuntosBasicos, pesos, porcentaje } from '../../core/pesos';
import { Paginador } from '../../shared/paginador';
import { RouterLink } from '@angular/router';

import { Comparacion, Cotizacion } from '../colusion/colusion';
import { ColusionResultado } from '../colusion/colusion-resultado';
import { CotizacionesEditor } from '../colusion/cotizaciones-editor';
import { PrecioGeografico } from './precio-geografico';
import { PrecioReferencia, Asignacion, Compromiso, Cupo, Fase, Rubro, Simulacion } from './cupo.service';
import { CuadreEnFecha } from './cuadre-en-fecha';
import { LimiteReputacion } from './limite-reputacion';
import { enVivo } from '../../core/vivo';

type Dialogo =
  | { tipo: 'actor' }
  | { tipo: 'rubro' }
  | { tipo: 'compromiso'; actorId?: number }
  | { tipo: 'puntos'; destinoId?: number }
  | { tipo: 'retirar'; compromiso: Compromiso }
  | { tipo: 'anular'; contrato: Asignacion };

interface Bloqueo {
  regla: string;
  faltante: number;
  rubro: Rubro;
  actorId: number;
  /** El texto del back; P3 dice qué reportó la comunidad y cuánto bajó el cupo. */
  mensaje?: string;
}

const UNIDADES = ['unidad', 'hora', 'día', 'kg', 'm²', 'm³', 'global'];

/** Días de ejemplo para la vista previa: el mismo contrato el día 3 y el mes 8 de la emergencia. */
const DIAS_EJEMPLO = [
  { dia: 3, etiqueta: 'Día 3' },
  { dia: 40, etiqueta: 'Día 40' },
  { dia: 244, etiqueta: 'Mes 8' },
  { dia: 370, etiqueta: 'Día 370' },
];

/** AAAA-MM-DD más `dias`, sin zona horaria. */
function sumarDias(fecha: string, dias: number): string {
  const [a, m, d] = fecha.split('-').map(Number);
  return new Date(Date.UTC(a, m - 1, d + dias)).toISOString().slice(0, 10);
}

@Component({
  selector: 'app-cupo-page',
  imports: [ColusionResultado, CotizacionesEditor, CuadreEnFecha, LimiteReputacion, Paginador, PrecioGeografico, RouterLink],
  templateUrl: './cupo-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CupoPage implements OnInit {
  private readonly cupo = inject(Cupo);
  private readonly gasto = inject(Gasto);
  private readonly injector = inject(Injector);
  private readonly ventana = viewChild.required<ElementRef<HTMLDialogElement>>('ventana');

  readonly pesos = pesos;
  readonly porcentaje = porcentaje;
  readonly rol = rol;

  readonly cuadre = this.cupo.cuadre;
  readonly actores = this.cupo.actores;
  readonly compromisos = computed(() => this.cupo.compromisos().filter((c) => c.vigente));
  readonly asignaciones = this.cupo.asignaciones;
  readonly proveedores = this.gasto.proveedores;
  readonly alertasAbiertas = computed(() => this.gasto.alertas().filter((a) => a.estado === 'abierta').length);

  readonly errorCarga = signal('');
  readonly enviando = signal(false);
  readonly pagina = signal(1);
  readonly porPagina = signal(10);

  /** Lo escrito en el formulario, para mostrar el efecto en el rubro antes de enviar. */
  readonly borrador = signal<Campos>({});
  readonly municipios = signal<Municipio[]>([]);
  readonly sugerencias = signal<PrecioReferencia[]>([]);
  private readonly itemEscrito = signal('');
  /** Si el ítem tiene precio de referencia, primero las unidades en que se mide. */
  readonly unidades = computed(() => {
    const suyas = this.sugerencias().filter((p) => p.item.toLowerCase() === this.itemEscrito()).map((p) => p.unidad);
    return [...new Set([...suyas, ...UNIDADES])];
  });
  private espera?: ReturnType<typeof setTimeout>;

  readonly aceptada = signal('');
  readonly enRevision = signal('');
  /** Resultado de las cotizaciones de la última asignación, si las trajo. */
  readonly colusion = signal<Comparacion | null>(null);
  private readonly cotizaciones = viewChild(CotizacionesEditor);
  readonly bloqueo = signal<Bloqueo | null>(null);
  readonly errorAsignar = signal('');
  readonly errorVerificar = signal('');

  /** Fase de la urgencia hoy. La vista previa por día es solo para la demo: no cambia ninguna operación. */
  readonly fase = this.cupo.fase;
  readonly diasEjemplo = DIAS_EJEMPLO;
  readonly diaVista = signal<number | null>(null);
  readonly faseVista = signal<Fase | null>(null);
  readonly simulacion = signal<Simulacion | null>(null);
  readonly errorSimular = signal('');
  readonly largoJustificacion = computed(() => (this.borrador()['justificacion'] ?? '').trim().length);

  readonly dialogo = signal<Dialogo | null>(null);
  readonly errorDialogo = signal('');

  readonly asignado = computed(() => this.cuadre()?.rubros.reduce((suma, r) => suma + r.asignado, 0) ?? 0);
  readonly hoja = computed(() => cortar(this.asignaciones(), this.pagina(), this.porPagina()));

  readonly valorBorrador = computed(() => {
    const { cantidad = '', precioUnitario = '' } = this.borrador();
    return (aPesos(cantidad) ?? 0) * (aPesos(precioUnitario) ?? 0);
  });
  readonly rubroBorrador = computed(() => this.rubro(Number(this.borrador()['rubroId'])));
  readonly actorBorrador = computed(() => this.actores().find((a) => a.id === Number(this.borrador()['actorId'])));

  /** Todos los rubros comparten la misma escala en pesos: así se ve crecer el tope. */
  private readonly escala = computed(() => {
    const rubros = this.cuadre()?.rubros ?? [];
    const mayores = rubros.map((r) => Math.max(r.tope, r.asignado + this.propuesto(r)));
    return Math.max(1, ...mayores);
  });

  readonly resumen = computed(() => {
    const rubros = this.cuadre()?.rubros ?? [];
    const excedidos = rubros.filter((r) => r.excedente > 0);
    if (excedidos.length === 1) {
      return `${excedidos[0].nombre} supera su tope en ${pesos(excedidos[0].excedente)} y no admite contratos nuevos.`;
    }
    if (excedidos.length > 1) {
      return `${excedidos.length} rubros superan su tope y no admiten contratos nuevos.`;
    }
    const llenos = rubros.filter((r) => r.disponible === 0).length;
    return llenos === 0
      ? 'Todos los rubros tienen cupo.'
      : `${llenos} de ${rubros.length} rubros no ${llenos === 1 ? 'tiene' : 'tienen'} cupo.`;
  });

  /** En vivo: cuando la API avisa un cambio en estas áreas, se vuelve a pedir en silencio. */
  private readonly enVivo = enVivo(['cupo', 'proveedores', 'alertas'], () => this.cargar());

  ngOnInit(): void {
    void this.cargar();
    // Solo sugiere nombres: sin la lista, el municipio se escribe a mano.
    cargarMunicipios().then((m) => this.municipios.set(m), () => undefined);
  }

  async cargar(): Promise<void> {
    try {
      await Promise.all([this.cupo.cargar(), this.gasto.cargarProveedores(), this.gasto.cargarAlertas()]);
      this.errorCarga.set('');
    } catch (err) {
      this.errorCarga.set(`No se pudo leer el cupo: ${apiError(err)}.`);
    }
  }

  /** Valor del borrador si apunta a este rubro. */
  propuesto(r: Rubro): number {
    return this.rubroBorrador()?.id === r.id ? this.valorBorrador() : 0;
  }

  ancho(valor: number): number {
    return (valor / this.escala()) * 100;
  }

  faltaEnRubro(r: Rubro): number {
    return Math.max(0, r.asignado + this.valorBorrador() - r.tope);
  }

  /** Ítems de la Tienda Virtual parecidos a lo escrito. Es una ayuda: si falla, se sigue escribiendo a mano. */
  sugerir(texto: string): void {
    this.itemEscrito.set(texto.trim().toLowerCase());
    clearTimeout(this.espera);
    if (texto.trim().length < 3) {
      return;
    }
    this.espera = setTimeout(async () => {
      const precios = await this.cupo.precios(texto.trim()).catch(() => []);
      if (texto.trim().toLowerCase() === this.itemEscrito()) {
        this.sugerencias.set(precios);
      }
    }, 300);
  }

  nombreActor(id: number): string {
    return this.actores().find((a) => a.id === id)?.nombre ?? `Actor ${id}`;
  }

  nombreRubro(id: number): string {
    return this.rubro(id)?.nombre ?? `Rubro ${id}`;
  }

  /** Por qué no se aceptó, o null si no hay nada que explicar. */
  motivo(a: Asignacion): string | null {
    if (a.estado === 'revision') {
      return 'Tiene alertas y no usa cupo';
    }
    switch (a.regla) {
      case 'P1': return 'El proveedor no está aprobado';
      case 'P2': return `Supera en ${pesos(a.faltante)} el máximo del proveedor`;
      case 'P3': return `Supera en ${pesos(a.faltante)} el cupo que le dejó la comunidad al proveedor`;
      case 'C1': return `Le faltaban ${pesos(a.faltante)} al rubro`;
      case 'C2': return `Le faltaban ${pesos(a.faltante)} al actor`;
      case 'U1': return 'La declaratoria ya no cubría la contratación directa';
      case 'U2': return `Superaba en ${pesos(a.faltante)} el tope de la fase de la urgencia`;
      case 'U3': return 'Le faltaba la justificación que pide la fase de la urgencia';
      default: return null;
    }
  }

  escribir(evento: Event): void {
    this.borrador.set(campos(evento));
    this.aceptada.set('');
    this.enRevision.set('');
    this.colusion.set(null);
    this.bloqueo.set(null);
    this.errorAsignar.set('');
  }

  async asignar(evento: Event): Promise<void> {
    evento.preventDefault();
    const formulario = evento.currentTarget as HTMLFormElement;
    const datos = campos(evento);
    const cantidad = aPesos(datos['cantidad']);
    const precioUnitario = aPesos(datos['precioUnitario']);
    const rubro = this.rubro(Number(datos['rubroId']));
    this.aceptada.set('');
    this.enRevision.set('');
    this.bloqueo.set(null);
    this.errorAsignar.set('');
    if (!cantidad || !precioUnitario || !rubro) {
      this.errorAsignar.set('La cantidad y el precio van en números enteros mayores que cero, por ejemplo 1.500.000.');
      return;
    }
    const actorId = Number(datos['actorId']);
    // Las cotizaciones son opcionales: si escribieron algo, se validan antes de enviar.
    let cotizaciones: Cotizacion[] | undefined;
    const editor = this.cotizaciones();
    if (editor?.conDatos()) {
      const armado = await editor.armar();
      if ('error' in armado) {
        this.errorAsignar.set(`Cotizaciones: ${armado.error}.`);
        return;
      }
      cotizaciones = armado.cotizaciones;
    }
    this.colusion.set(null);
    this.enviando.set(true);
    try {
      const nueva = await this.cupo.enviar<Asignacion>('/asignaciones', {
        ...datos, actorId, rubroId: rubro.id, proveedorId: Number(datos['proveedorId']), cantidad, precioUnitario,
        cotizaciones,
      });
      formulario.reset();
      editor?.limpiar();
      this.borrador.set({});
      await this.cargar();
      const comparacion = cotizaciones ? await this.cupo.colusion(nueva.id).catch(() => null) : null;
      this.colusion.set(comparacion);
      if (nueva.estado === 'revision' && comparacion?.nivel === 'rojo') {
        this.enRevision.set(`La asignación ${nueva.id} quedó retenida en revisión: las cotizaciones salieron en rojo. `
          + 'No usa cupo hasta que el revisor resuelva sus alertas.');
        return;
      }
      if (nueva.estado === 'revision') {
        this.enRevision.set(`La asignación ${nueva.id} quedó en revisión. No usa cupo hasta que el revisor resuelva sus alertas.`);
        return;
      }
      this.aceptada.set(
        `Asignación ${nueva.id} aceptada por ${pesos(nueva.valor)}. A ${rubro.nombre} le quedan ${pesos(this.rubro(rubro.id)?.disponible ?? 0)}.`,
      );
    } catch (err) {
      const { regla, faltante, error: mensaje } = (err as { error?: { regla?: string; faltante?: number; error?: string } }).error ?? {};
      if (regla) {
        await this.cargar();
        this.bloqueo.set({ regla, faltante: faltante ?? 0, rubro, actorId, mensaje });
      } else {
        this.errorAsignar.set(`No se asignó: ${apiError(err)}.`);
      }
    } finally {
      this.enviando.set(false);
    }
  }

  /** Vista previa: la fase de otro día de la emergencia. */
  async verDia(dia: number): Promise<void> {
    const hoy = this.fase();
    if (!hoy || !Number.isInteger(dia)) {
      return;
    }
    this.diaVista.set(dia);
    this.simulacion.set(null);
    this.errorSimular.set('');
    try {
      this.faseVista.set(await this.cupo.faseDe(sumarDias(hoy.declaratoria, dia - 1)));
    } catch (err) {
      this.errorSimular.set(`No se leyó la fase de ese día: ${apiError(err)}.`);
    }
  }

  verHoy(): void {
    this.diaVista.set(null);
    this.faseVista.set(null);
    this.simulacion.set(null);
    this.errorSimular.set('');
  }

  /** La asignación escrita, evaluada como si se pidiera el día elegido. El back no guarda nada. */
  async simular(formulario: HTMLFormElement): Promise<void> {
    const dia = this.diaVista() ?? this.fase()?.dia;
    const datos = Object.fromEntries(new FormData(formulario)) as Campos;
    const cantidad = aPesos(datos['cantidad']);
    const precioUnitario = aPesos(datos['precioUnitario']);
    this.simulacion.set(null);
    this.errorSimular.set('');
    if (!dia || !cantidad || !precioUnitario || !datos['rubroId'] || !datos['actorId'] || !datos['proveedorId']) {
      this.errorSimular.set('Llena la nueva asignación (rubro, actor, proveedor, cantidad y precio) para probarla ese día.');
      return;
    }
    this.enviando.set(true);
    try {
      this.simulacion.set(await this.cupo.simular({
        ...datos, actorId: Number(datos['actorId']), rubroId: Number(datos['rubroId']),
        proveedorId: Number(datos['proveedorId']), cantidad, precioUnitario,
      }, dia));
    } catch (err) {
      this.errorSimular.set(`No se pudo simular: ${apiError(err)}.`);
    } finally {
      this.enviando.set(false);
    }
  }

  async verificar(c: Compromiso): Promise<void> {
    this.enviando.set(true);
    this.errorVerificar.set('');
    try {
      await this.cupo.enviar(`/compromisos/${c.id}/verificar`, {});
      this.bloqueo.set(null);
    } catch (err) {
      this.errorVerificar.set(`No se verificó: ${apiError(err)}.`);
    } finally {
      await this.cargar();
      this.enviando.set(false);
    }
  }

  abrir(dialogo: Dialogo): void {
    this.errorDialogo.set('');
    this.dialogo.set(dialogo);
    // Se abre después de dibujar el contenido, para que el foco caiga en el primer campo.
    afterNextRender(() => this.ventana().nativeElement.showModal(), { injector: this.injector });
  }

  async guardar(evento: Event): Promise<void> {
    evento.preventDefault();
    const dialogo = this.dialogo();
    const envio = dialogo && this.envio(dialogo, campos(evento));
    if (!envio) {
      return;
    }
    this.enviando.set(true);
    this.errorDialogo.set('');
    try {
      await this.cupo.enviar(envio.ruta, envio.cuerpo);
      this.ventana().nativeElement.close();
      // Lo dicho sobre el intento anterior ya no vale con los topes nuevos.
      this.bloqueo.set(null);
      this.aceptada.set('');
      await this.cargar();
    } catch (err) {
      const faltante = (err as { error?: { faltante?: number } }).error?.faltante;
      this.errorDialogo.set(`No se guardó: ${apiError(err)}${faltante ? `, por ${pesos(faltante)}` : ''}.`);
    } finally {
      this.enviando.set(false);
    }
  }

  private envio(dialogo: Dialogo, datos: Campos): { ruta: string; cuerpo: unknown } | null {
    switch (dialogo.tipo) {
      case 'actor':
        return { ruta: '/actores', cuerpo: datos };
      case 'anular':
        return { ruta: `/asignaciones/${dialogo.contrato.id}/anular`, cuerpo: datos };
      case 'retirar': {
        const valor = aPesos(datos['valor']);
        if (!valor) {
          this.errorDialogo.set('Escribe el valor en pesos enteros, por ejemplo 200.000.000.');
          return null;
        }
        return { ruta: `/compromisos/${dialogo.compromiso.id}/retirar`, cuerpo: { valor, motivo: datos['motivo'] } };
      }
      case 'compromiso': {
        const valor = aPesos(datos['valor']);
        if (!valor) {
          this.errorDialogo.set('Escribe el valor en pesos enteros, por ejemplo 200.000.000.');
          return null;
        }
        return { ruta: '/compromisos', cuerpo: { ...datos, actorId: Number(datos['actorId']), valor } };
      }
      case 'rubro':
      case 'puntos': {
        const puntosPb = aPuntosBasicos(datos['porcentaje']);
        if (!puntosPb) {
          this.errorDialogo.set('Escribe un número mayor que 0 y hasta 100, con máximo dos decimales.');
          return null;
        }
        const origenId = Number(datos['origenId']) || null;
        const disponible = origenId === null ? this.cuadre()?.reservaPb : this.rubro(origenId)?.porcentajePb;
        if (puntosPb > (disponible ?? 0)) {
          const origen = origenId === null ? 'La reserva' : this.nombreRubro(origenId);
          this.errorDialogo.set(`${origen} solo tiene ${porcentaje(disponible ?? 0)}.`);
          return null;
        }
        return dialogo.tipo === 'rubro'
          ? { ruta: '/rubros', cuerpo: { nombre: datos['nombre'], porcentajePb: puntosPb, ciiu: datos['ciiu'] } }
          : {
              ruta: '/rubros/mover-puntos',
              cuerpo: { origenId, destinoId: Number(datos['destinoId']) || null, puntosPb, motivo: datos['motivo'] },
            };
      }
    }
  }

  private rubro(id: number): Rubro | undefined {
    return this.cuadre()?.rubros.find((r) => r.id === id);
  }
}
