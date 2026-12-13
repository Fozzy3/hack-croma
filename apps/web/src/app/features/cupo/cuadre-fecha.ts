import type { Cuadre } from './cupo.service';

/** Respuesta de GET /cupo/cuadre?fecha=: el cuadre como estaba en ese instante. */
export interface FotoCuadre {
  fecha: string;
  /** false si la fecha es anterior a cuando se empezó a guardar la historia (ver `nota`). */
  exacto: boolean;
  nota: string | null;
  cuadre: Cuadre;
  actores: { id: number; nombre: string; tipo: string; comprometido: number; asignado: number; saldo: number }[];
  ultimoBloque: { id: number; hash: string; en: string } | null;
}

/** Ahora en Bogotá como lo pide un `<input type="datetime-local">`: AAAA-MM-DDTHH:mm. */
export function ahoraEnBogota(fecha = new Date()): string {
  const partes = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'America/Bogota', year: 'numeric', month: '2-digit', day: '2-digit',
    hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).formatToParts(fecha);
  const p = (tipo: string) => partes.find((x) => x.type === tipo)?.value ?? '';
  return `${p('year')}-${p('month')}-${p('day')}T${p('hour')}:${p('minute')}`;
}

/** «2026-12-12T10:30» → «12 de diciembre de 2026, 10:30». */
export function fechaLegible(valor: string): string {
  const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(valor);
  if (!m) {
    return valor;
  }
  const meses = ['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto', 'septiembre', 'octubre',
    'noviembre', 'diciembre'];
  return `${Number(m[3])} de ${meses[Number(m[2]) - 1]} de ${m[1]}, ${m[4]}:${m[5]}`;
}
