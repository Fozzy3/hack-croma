/** Respuesta de GET /analisis/observacion. Montos en pesos. Ninguna fila es una acusación: son señales para revisar. */
export interface GrupoFraccionamiento {
  nit_entidad: string;
  entidad: string | null;
  departamento: string | null;
  municipio: string | null;
  doc_proveedor: string;
  proveedor: string | null;
  clase: string | null;
  mes: string;
  modalidad: string | null;
  contratos: number;
  valor_total: number;
  valor_max: number;
  primera_firma: string;
  ultima_firma: string;
  ids_contrato: string[];
  url: string | null;
}

export interface ConcentracionEntidad {
  nit_entidad: string;
  entidad: string | null;
  departamento: string | null;
  municipio: string | null;
  anno: number;
  proveedores: number;
  total: number;
  hhi: number;
  share_top1: number;
  proveedor_top?: string | null;
  doc_proveedor_top?: string | null;
  contratos_top?: number;
}

export interface ConcentracionMunicipio {
  departamento: string;
  municipio: string;
  proveedores: number;
  contratos: number;
  total: number;
  hhi: number;
  share_top1: number;
  proveedor_top: string | null;
  doc_proveedor_top: string | null;
}

export interface Observacion {
  modo: 'observacion';
  etiqueta: string;
  departamento: string | null;
  desde: string;
  hasta: string;
  fraccionamiento: GrupoFraccionamiento[];
  fraccionamiento_grupos?: number;
  concentracion_entidad: ConcentracionEntidad[];
  anno_concentracion_entidad: number;
  concentracion_municipio: ConcentracionMunicipio[];
  control_preventivo: { regla: string; que_hace: string }[];
  metodologia: string;
  incompleto?: string;
  tiempos_ms: Record<string, number>;
  calculado_en: string;
}

/** Días entre la primera y la última firma del grupo: «en 9 días». */
export function ventana(desde: string, hasta: string): number {
  const ms = Date.parse(hasta) - Date.parse(desde);
  return Number.isFinite(ms) ? Math.max(0, Math.round(ms / 86_400_000)) : 0;
}

/** HHI de 0 a 10.000, con la lectura usual: desde 2.500, muy concentrado. */
export function nivelHhi(hhi: number): string {
  if (hhi >= 5000) {
    return 'extremadamente concentrado';
  }
  if (hhi >= 2500) {
    return 'muy concentrado';
  }
  return hhi >= 1500 ? 'concentrado' : 'competido';
}

export const parte = (f: number | null | undefined): string =>
  f == null ? 'sin dato' : `${(f * 100).toLocaleString('es-CO', { maximumFractionDigits: 1 })} %`;
