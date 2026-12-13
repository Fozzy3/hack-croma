/** Lo que responde `/demo/redteam` (ver RedTeamService en el back). */
export type Clase = 'FRENADO' | 'RETENIDO' | 'PASO' | 'ERROR';

export interface Corrida {
  id: number;
  semilla: number;
  n: number;
  origen: 'programada' | 'manual';
  rol: string | null;
  estado: 'corriendo' | 'terminada' | 'fallida';
  procesados: number;
  frenados: number;
  retenidos: number;
  pasaron: number;
  errores: number;
  porRegla: Record<string, number>;
  porTipo: Record<string, Partial<Record<'frenados' | 'retenidos' | 'pasaron' | 'errores', number>>>;
  pesosEnJuego: number;
  pesosQuePasaron: number;
  milisegundos: number;
  error: string | null;
  iniciadaEn: string;
  terminadaEn: string | null;
}

export interface Tablero {
  corridas: Corrida[];
  ultima: Corrida | null;
  enCurso: number | null;
  pendientes: number;
}

export interface Fila {
  numero: number;
  tipo: string;
  variante: string;
  descripcion: string;
  clase: Clase;
  regla: string | null;
  detalle: string;
  pesos: number;
}

export interface Vivo {
  corrida: Corrida;
  intentos: Fila[];
  enMemoria: boolean;
}

export interface Propuesta {
  id: number;
  corridaId: number;
  semilla: number;
  numero: number;
  tipo: string;
  variante: string;
  descripcion: string;
  parametros: Record<string, unknown>;
  pesos: number;
  reglaPropuesta: string;
  estado: 'pendiente' | 'aceptada' | 'descartada';
  revisor: string | null;
  motivo: string | null;
  creadaEn: string;
  resueltaEn: string | null;
}

export const TIPOS_FRAUDE: Record<string, string> = {
  fraccionamiento: 'Fraccionamiento',
  sobrecosto: 'Sobrecosto disfrazado',
  colusion: 'Cotizaciones en colusión',
  factura_duplicada: 'Factura duplicada',
  cufe: 'CUFE reusado',
  factura_dian: 'Factura falsa ante la DIAN',
  exceso_cupo: 'Exceso de cupo',
  empresa_papel: 'Empresa de papel',
  fase: 'Fase de la urgencia',
  recibido_propio: 'Recibido propio',
  pago_sin_llamada: 'Pago sin llamada',
};

export const CLASES: Record<Clase, string> = {
  FRENADO: 'Frenado',
  RETENIDO: 'Retenido',
  PASO: 'Pasó',
  ERROR: 'Error del agente',
};

export function tipo(t: string): string {
  return TIPOS_FRAUDE[t] ?? t.replaceAll('_', ' ');
}

/** «500 intentos, 497 frenados, 3 pasaron → regla propuesta para revisión humana». Retenidos cuentan como frenados. */
export function frase(c: Pick<Corrida, 'procesados' | 'frenados' | 'retenidos' | 'pasaron'>): string {
  const frenados = c.frenados + c.retenidos;
  const base = `${c.procesados} ${c.procesados === 1 ? 'intento' : 'intentos'}, ${frenados} ${frenados === 1 ? 'frenado' : 'frenados'}`;
  if (c.pasaron === 0) {
    return `${base}, ninguno pasó`;
  }
  return `${base}, ${c.pasaron} ${c.pasaron === 1 ? 'pasó' : 'pasaron'} → ${c.pasaron === 1 ? 'regla propuesta' : 'reglas propuestas'} para revisión humana`;
}

/** Las reglas que más frenaron o retuvieron, de mayor a menor. */
export function reglas(porRegla: Record<string, number>, maximo = 8): { regla: string; veces: number }[] {
  return Object.entries(porRegla)
    .map(([regla, veces]) => ({ regla, veces }))
    .sort((a, b) => b.veces - a.veces || a.regla.localeCompare(b.regla))
    .slice(0, maximo);
}

export function duracion(ms: number): string {
  return ms < 1000 ? `${ms} ms` : `${(ms / 1000).toFixed(1).replace('.', ',')} s`;
}
