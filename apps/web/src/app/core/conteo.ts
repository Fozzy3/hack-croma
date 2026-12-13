/**
 * Conteo publicado con k-anonimato (KAnonimato en la API, k = 5): el número tal cual, «<5» si es de 1 a 4 personas,
 * o «≥5» cuando se oculta para que otra celda no se despeje restando del total.
 */
export type Conteo = number | string;

const NUMERO = new Intl.NumberFormat('es-CO', { maximumFractionDigits: 2 });

export function verConteo(c: Conteo | null | undefined): string {
  return typeof c === 'number' ? NUMERO.format(c) : (c ?? '—');
}

/** Para tamaños en el mapa y sumas aproximadas: «<5» vale 1 (lo mínimo) y «≥5», 5. */
export function aproximar(c: Conteo | null | undefined): number {
  if (typeof c === 'number') {
    return c;
  }
  return c === '<5' ? 1 : c === '≥5' ? 5 : 0;
}

/** Para el singular: solo un 1 exacto. «<5» se lee en plural («<5 reportes»). */
export function esUno(c: Conteo | null | undefined): boolean {
  return c === 1;
}
