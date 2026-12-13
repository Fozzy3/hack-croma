import type { Asignacion } from '../features/cupo/cupo.service';
import type { Alerta, Factura } from './gasto';

/** `aqui`: es lo que sigue. `frenado`: una regla o una alerta lo detuvo. `falta`: todavía no le toca. */
export interface Paso {
  id: 'contrato' | 'factura' | 'recibido' | 'llamada' | 'pago' | 'sello';
  nombre: string;
  estado: 'hecho' | 'aqui' | 'frenado' | 'falta';
  texto: string;
  /** El cargo que lo resuelve, con la llave de PERFILES. Sin cargo, ya no hay nada que hacer. */
  rol?: string;
}

const NOMBRES: [Paso['id'], string][] = [
  ['contrato', 'Contrato'], ['factura', 'Factura'], ['recibido', 'Recibido'], ['llamada', 'Llamada'], ['pago', 'Pago'], ['sello', 'Auditoría'],
];

const CONTRATO: Record<Exclude<Asignacion['estado'], 'aceptada'>, Pick<Paso, 'texto' | 'rol'>> = {
  bloqueada: { texto: 'Bloqueado por una regla' },
  revision: { texto: 'Espera la decisión del supervisor', rol: 'supervisor' },
  rechazada: { texto: 'Rechazado por el supervisor' },
  anulada: { texto: 'Contrato anulado' },
};

/** El recorrido de un contrato con una de sus facturas. Todo lo anterior al paso que sigue está hecho. */
export function hilo(contrato: Pick<Asignacion, 'id' | 'estado'>, f: Factura | undefined, alertas: Alerta[]): Paso[] {
  const en = donde(contrato, f, alertas);
  const i = NOMBRES.findIndex(([id]) => id === en?.id);
  return NOMBRES.map(([id, nombre], n) => !en || n < i
    ? { id, nombre, estado: 'hecho', texto: '' }
    : n > i ? { id, nombre, estado: 'falta', texto: '' } : { nombre, ...en });
}

function donde(contrato: Pick<Asignacion, 'id' | 'estado'>, f: Factura | undefined, alertas: Alerta[]): Omit<Paso, 'nombre'> | null {
  if (contrato.estado !== 'aceptada') return { id: 'contrato', estado: 'frenado', ...CONTRATO[contrato.estado] };
  if (!f) return { id: 'factura', estado: 'aqui', texto: 'Falta registrar la factura', rol: 'ordenador' };
  if (f.estado === 'pagada') return null;
  if (f.estado !== 'registrada') return { id: 'factura', estado: 'frenado', texto: `Factura ${f.estado}`, rol: 'ordenador' };

  const llego = f.recibida >= f.cantidad;
  if (alertas.some((a) => a.estado === 'abierta' && a.facturaId === f.id)) {
    return { id: llego ? 'llamada' : 'factura', estado: 'frenado', texto: 'Una alerta espera al supervisor', rol: 'supervisor' };
  }
  if (!llego) return { id: 'recibido', estado: 'aqui', texto: `Faltan ${f.cantidad - f.recibida} de ${f.cantidad}`, rol: 'supervisor' };
  if (f.pendientes.length) return { id: 'llamada', estado: 'aqui', texto: 'Falta preguntarle a la familia', rol: 'supervisor' };
  return { id: 'pago', estado: 'aqui', texto: 'Lista para pagar', rol: 'tesorero' };
}

/** El paso abierto; nada si el contrato ya terminó. */
export const sigue = (pasos: Paso[]): Paso | undefined => pasos.find((p) => p.estado !== 'hecho');

/** De las facturas de un contrato, la que sigue abierta; si no hay, la pagada más nueva; si no, la última. */
export function facturaQueManda(contratoId: number, facturas: Factura[]): Factura | undefined {
  const suyas = facturas.filter((f) => f.asignacionId === contratoId).sort((x, y) => y.id - x.id);
  return suyas.find((f) => f.estado === 'registrada') ?? suyas.find((f) => f.estado === 'pagada') ?? suyas[0];
}

export const alertasDe = (contratoId: number, facturaId: number | undefined, alertas: Alerta[]): Alerta[] =>
  alertas.filter((a) => a.estado === 'abierta' && (a.asignacionId === contratoId || (facturaId !== undefined && a.facturaId === facturaId)));

/** Los seis pasos en las cuatro etapas de la portada: comprar, entregar, pagar y rendir cuentas. */
const EN_ETAPAS: [Paso['id'][], string][] = [
  [['contrato'], 'Cabe en el cupo y el proveedor pasó'],
  [['factura', 'recibido', 'llamada'], 'Recibido y comprobado'],
  [['pago'], 'Factura pagada'],
  [['sello'], 'Todo el recorrido quedó sellado'],
];

export function enEtapas(pasos: Paso[]): Pick<Paso, 'estado' | 'texto'>[] {
  return EN_ETAPAS.map(([ids, hecho]) => {
    const suyos = pasos.filter((p) => ids.includes(p.id));
    const abierto = suyos.find((p) => p.estado === 'aqui' || p.estado === 'frenado');
    if (abierto) return { estado: abierto.estado, texto: abierto.texto };
    return suyos.every((p) => p.estado === 'hecho') ? { estado: 'hecho', texto: hecho } : { estado: 'falta', texto: 'Aún no le toca' };
  });
}
