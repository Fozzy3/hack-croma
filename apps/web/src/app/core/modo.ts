/**
 * Qué datos sirve la API a la que entró la persona (GET /modo). Con Google, `real`: solo datos de SECOP y RUES,
 * y nada que invente registros. Con «Probar la demo», `demo`: datos ficticios que se reinician.
 */
export interface Modo {
  modo: 'real' | 'demo';
  fuente: string;
  /** Fecha de corte de la bodega (AAAA-MM-DD), o null si no se pudo leer. */
  corte: string | null;
  /** Con Google y datos reales, quien no está en la lista de escritores solo mira. */
  soloLectura?: boolean;
}

/** Texto del distintivo de la cabecera. */
export function rotuloModo(m: Modo | null): string {
  if (!m) return '';
  if (m.modo === 'demo') return 'Demo con datos ficticios';
  const corte = m.corte?.match(/^(\d{4})-(\d{2})-(\d{2})/);
  return 'Datos reales · SECOP/RUES' + (corte ? ` (corte ${corte[3]}/${corte[2]}/${corte[1]})` : '');
}

/** Lo que se dice cuando una lista está vacía: con datos reales, que todavía no hay reales (no que falte cargar la demo). */
export function vacio(m: Modo | null, real: string, otro: string): string {
  return m?.modo === 'real' ? real : otro;
}
