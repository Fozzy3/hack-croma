const PESOS = new Intl.NumberFormat('es-CO', { style: 'currency', currency: 'COP', maximumFractionDigits: 0 });
const DECIMAL = new Intl.NumberFormat('es-CO', { maximumFractionDigits: 2 });

export const pesos = (valor: number): string => PESOS.format(valor);

/** Cifra corta para el mapa: «$ 297.663 M». Debajo del millón va completa. */
export const millones = (valor: number): string => (valor < 1e6 ? pesos(valor)
  : `$\u00a0${(valor / 1e6).toLocaleString('es-CO', { maximumFractionDigits: valor < 1e8 ? 1 : 0 })}\u00a0M`);

/** Los porcentajes viajan en puntos básicos: 3000 es 30 %. */
export const porcentaje = (pb: number): string => `${DECIMAL.format(pb / 100)} %`;

/** Solo pesos enteros, con o sin puntos de miles. Lo ambiguo (50,5 o 1.5) da null. */
export function aPesos(texto: string): number | null {
  const limpio = texto.replace(/[\s$]/g, '');
  return /^(\d+|\d{1,3}(\.\d{3})+)$/.test(limpio) ? Number(limpio.replaceAll('.', '')) : null;
}

export function aPuntosBasicos(texto: string): number | null {
  const limpio = texto.trim().replace(',', '.');
  return /^\d{1,3}(\.\d{1,2})?$/.test(limpio) && Number(limpio) <= 100 ? Math.round(Number(limpio) * 100) : null;
}
