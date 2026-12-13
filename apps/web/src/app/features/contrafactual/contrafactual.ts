/** Respuesta de GET /analisis/contrafactual. Montos en pesos enteros. */
export interface Totales {
  contratos: number;
  valor: number;
  facturado: number;
  pagado: number;
  contratos_con_pagos: number;
}

export interface CausaResumen extends Totales {
  causa: string;
  nombre: string;
  control: string;
  etapa: string;
  criterio: string;
  solo_esta_causa: number;
}

export interface ContratoRetenido {
  id_contrato: string;
  entidad: string | null;
  departamento: string | null;
  municipio: string | null;
  fecha_firma: string | null;
  valor: number;
  facturado: number;
  pagado: number;
  primer_pago: string | null;
  url: string | null;
  causas: string[];
}

export interface Contrafactual {
  corte: string;
  desde: string;
  universo: Totales;
  retenidos: Totales & {
    fraccion_contratos: number | null;
    fraccion_valor: number | null;
    con_dos_o_mas_causas: Totales;
  };
  por_causa: CausaResumen[];
  por_numero_de_causas: (Totales & { causas: number })[];
  contratos: ContratoRetenido[];
  no_aplicadas: { regla: string; motivo: string }[];
  metodologia: string;
  fuentes: { tabla: string; fuente: string; fecha_corte: string }[] | null;
  calculado_en: string;
}

/** Ancho de la barra en %, sobre la causa de mayor valor. Un valor positivo nunca queda invisible. */
export function ancho(valor: number, maximo: number): number {
  if (maximo <= 0 || valor <= 0) {
    return 0;
  }
  return Math.max(1, Math.round((valor / maximo) * 100));
}

/** Como en el geovisor: solo enlaces https; lo demás se muestra como texto. */
export function enlaceSecop(url: string | null): string | null {
  return url?.startsWith('https://') ? url : null;
}

export const fraccion = (f: number | null): string =>
  f == null ? 'sin dato' : `${(f * 100).toLocaleString('es-CO', { maximumFractionDigits: 1 })} %`;
