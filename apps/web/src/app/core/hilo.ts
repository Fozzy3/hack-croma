import type { Asignacion } from '../features/cupo/cupo.service';
import type { Alerta, Factura } from './gasto';

/** `aqui`: es lo que sigue. `frenado`: una regla o una alerta lo detuvo. `falta`: todavía no le toca. */
export interface Paso {
  estado: 'hecho' | 'aqui' | 'frenado' | 'falta';
  texto: string;
  /** La pantalla donde se resuelve. */
  ruta: string;
}

type Contrato = Pick<Asignacion, 'id' | 'estado' | 'regla'>;

const COMPRAR: Record<Asignacion['estado'], Paso> = {
  aceptada: { estado: 'hecho', texto: 'Cabe en el cupo y el proveedor pasó', ruta: '/cupo' },
  bloqueada: { estado: 'frenado', texto: 'Bloqueado por una regla', ruta: '/cupo' },
  revision: { estado: 'frenado', texto: 'El supervisor debe decidir', ruta: '/alertas' },
  rechazada: { estado: 'frenado', texto: 'Rechazado por el supervisor', ruta: '/cupo' },
  anulada: { estado: 'frenado', texto: 'Contrato anulado', ruta: '/cupo' },
};

/**
 * En qué va un contrato en cada etapa del proceso de ETAPAS: comprar, entregar, pagar y rendir cuentas.
 * ponytail: con varias facturas manda la que sigue abierta, o la última; un hilo por factura cuando un contrato tenga muchas.
 */
export function hilo(contrato: Contrato, facturas: Factura[], alertas: Alerta[]): Paso[] {
  const comprar = COMPRAR[contrato.estado];
  const entregar: Paso = { estado: 'falta', texto: 'Aún no le toca', ruta: '/facturas' };
  const pagar: Paso = { estado: 'falta', texto: 'Aún no le toca', ruta: '/facturas' };
  const rendir: Paso = { estado: 'falta', texto: 'Lo que va ya quedó sellado', ruta: '/cadena' };
  const pasos = [comprar, entregar, pagar, rendir];
  if (comprar.estado !== 'hecho') return pasos;

  const f = facturaQueManda(contrato.id, facturas);
  if (!f) {
    Object.assign(entregar, { estado: 'aqui', texto: 'Falta registrar la factura' });
    return pasos;
  }
  if (f.estado === 'bloqueada' || f.estado === 'rechazada') {
    Object.assign(pagar, { estado: 'frenado', texto: `Factura ${f.estado}` });
    return pasos;
  }
  if (f.estado === 'pagada') {
    Object.assign(entregar, { estado: 'hecho', texto: 'Recibido y comprobado' });
    Object.assign(pagar, { estado: 'hecho', texto: 'Factura pagada' });
    Object.assign(rendir, { estado: 'hecho', texto: 'Todo el recorrido quedó sellado' });
    return pasos;
  }
  const llego = f.recibida >= f.cantidad;
  Object.assign(entregar, llego
    ? { estado: 'hecho', texto: 'Recibido completo' }
    : { estado: 'aqui', texto: `Falta confirmar ${f.cantidad - f.recibida} de ${f.cantidad}` });
  if (alertas.some((a) => a.estado === 'abierta' && a.facturaId === f.id) || f.pendientes.some((p) => p.motivo.startsWith('Alerta: '))) {
    Object.assign(pagar, { estado: 'frenado', texto: 'Una alerta espera al supervisor', ruta: '/alertas' });
  } else if (llego) {
    Object.assign(pagar, { estado: 'aqui', texto: f.pendientes[0]?.motivo ?? 'Lista para pagar' });
  }
  return pasos;
}

/** El que va en medio del proceso; si no hay, uno aceptado; si no, el primero. */
export function porDefecto<T extends Contrato>(contratos: T[], facturas: Factura[]): T | null {
  const aceptados = contratos.filter((c) => c.estado === 'aceptada');
  return aceptados.find((c) => facturas.some((f) => f.asignacionId === c.id) && facturaQueManda(c.id, facturas)?.estado !== 'pagada')
    ?? aceptados[0] ?? contratos[0] ?? null;
}

function facturaQueManda(contratoId: number, facturas: Factura[]): Factura | undefined {
  const suyas = facturas.filter((f) => f.asignacionId === contratoId).sort((x, y) => y.id - x.id);
  return suyas.find((f) => f.estado === 'registrada') ?? suyas[0];
}
