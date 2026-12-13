import { Factura, Llamada } from '../../core/gasto';
import { pesos } from '../../core/pesos';

const BLOQUEOS: Record<string, string> = {
  F1: 'CUFE repetido',
  F2: 'Supera lo que quedaba del contrato',
  F3: 'El NIT no es el del proveedor',
  F6: 'La DIAN no tiene ese CUFE',
  F7: 'Está anulada en la DIAN',
  F8: 'Endosada en RADIAN (037): el pago es de otro',
  F9: 'Con reclamo en RADIAN (031)',
};

const DIAN = { valida: 'válida', no_existe: 'no existe', anulada: 'anulada', sin_respuesta: 'no respondió' };
const SECOP = { sin_cobros: 'sin cobros anteriores', cobrada: 'ya se cobró en otro contrato', sin_consultar: 'sin consultar' };

/** Por qué se bloqueó una factura. */
export const porQueBloqueada = (f: Factura): string =>
  `${BLOQUEOS[f.regla ?? ''] ?? 'Factura bloqueada'}${f.faltante ? `, por ${pesos(f.faltante)}` : ''}`;

/** Lo que dijeron la DIAN y SECOP; vacío en las facturas anteriores a esa verificación. */
export const verificada = (f: Factura): string =>
  f.dian && f.secop ? `DIAN${f.dianSimulada ? ' (simulada)' : ''}: ${DIAN[f.dian]}. SECOP: ${SECOP[f.secop]}.` : '';

/** Las respuestas de las familias de una factura; vacío si todavía no se ha llamado. */
export function respuestas(f: Factura, llamadas: Llamada[]): string {
  const ronda = llamadas.filter((l) => l.facturaId === f.id);
  const cuenta = (r: Llamada['respuesta']) => ronda.filter((l) => l.respuesta === r).length;
  const partes = [[cuenta('si'), 'sí'], [cuenta('no'), 'no'], [cuenta('incompleto'), 'menos de lo acordado'],
    [cuenta('no_sabe'), 'sin saber'], [cuenta('no_contesta'), 'no contestaron'], [cuenta(null), 'sin contestar']] as const;
  const simuladas = ronda.filter((l) => l.simulada).length;
  return partes.filter(([n]) => n).map(([n, texto]) => `${n} ${texto}`).join(', ') + (simuladas ? ` (${simuladas} simuladas)` : '');
}
