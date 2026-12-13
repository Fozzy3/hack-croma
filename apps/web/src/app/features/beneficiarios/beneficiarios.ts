import { Conteo } from '../../core/conteo';

/** Lo que responde /beneficiarios. Ninguna respuesta trae seudónimos ni cédulas. */

export type Estado = 'sin_ayuda' | 'de_menos' | 'equilibrada' | 'de_mas' | 'sin_dato';

export interface Cobertura {
  divipola: string;
  municipio: string;
  zona: string;
  lat: number | null;
  lon: number | null;
  hogares: number | null;
  /** Con k-anonimato: de 1 a 4 llega «<5», y entonces `indice` llega null. */
  entregas: Conteo;
  atendidos: Conteo;
  duplicados: Conteo;
  protegida?: boolean;
  indice: number | null;
  estado: Estado;
  sintetica: boolean;
}

export interface AlertaAyuda {
  id: number;
  tipo: 'ayuda_duplicada';
  loteId: number;
  divipola: string;
  municipio: string;
  tipoAyuda: string;
  actores: string[];
  beneficiarios: number;
  entregas: number;
  ventanaDias: number;
  estado: string;
  creadaEn: string;
}

export interface Lote {
  id: number;
  actorId: number;
  actor: string;
  entregas: number;
  huella: string;
  sintetico: boolean;
  creadoEn: string | null;
  integro: boolean | null;
  sellado: boolean | null;
  alertas: AlertaAyuda[];
}

export interface Zona {
  id: number;
  divipola: string;
  municipio: string;
  zona: string;
  lat: number | null;
  lon: number | null;
  hogares: number;
  fuente: string;
  sintetica: boolean;
}

export interface Registro {
  id: number;
  loteId: number;
  actorId: number;
  actor: string;
  tipo: string;
  divipola: string;
  municipio: string;
  zona: string;
  fecha: string;
}

export interface Config {
  tipos: string[];
  ventanaDias: number;
  maximoPorLote: number;
  umbrales: { deMenos: number; deMas: number };
}

/**
 * Divergente rojo ↔ azul con gris al medio (falta ↔ sobra). El color nunca va solo: cada estado
 * lleva su signo dentro del círculo y su nombre en la tabla.
 */
export const ESTADOS: Record<Estado, { nombre: string; color: string; signo: string }> = {
  sin_ayuda: { nombre: 'Sin ayuda', color: '#b2182b', signo: '×' },
  de_menos: { nombre: 'Ayuda de menos', color: '#ef8a62', signo: '−' },
  equilibrada: { nombre: 'Equilibrada', color: '#9e9e9e', signo: '=' },
  de_mas: { nombre: 'Ayuda de más', color: '#4393c3', signo: '+' },
  sin_dato: { nombre: 'Sin dato de afectados', color: '#ffffff', signo: '?' },
};

export const ORDEN_ESTADOS: Estado[] = ['sin_ayuda', 'de_menos', 'equilibrada', 'de_mas', 'sin_dato'];

export const TIPOS: Record<string, string> = {
  mercado: 'Mercado', kit: 'Kit', agua: 'Agua', techo: 'Techo', subsidio: 'Subsidio', albergue: 'Albergue', otro: 'Otro',
};

export const lugar = (c: { municipio: string; zona: string }): string => (c.zona ? `${c.zona}, ${c.municipio}` : c.municipio);
