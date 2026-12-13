export type Respuesta = 'si' | 'no' | 'incompleto' | 'no_sabe';

/** En orden: gana la primera que coincida. Sobre texto en minúsculas y sin tildes. */
const REGLAS: [Respuesta, RegExp][] = [
  ['no_sabe', /\bno (lo )?se$|\bno (lo )?se[,.]|\bno sabria\b|\bni idea\b|\bno (estoy|me) (segur|acuerd)/],
  ['si', /\bno falt\w+ nada\b/],
  ['incompleto', /\bmenos\b|\bincomplet|\bfalt|\bmitad\b|\bparte\b/],
  ['no', /\bno\b|\bnunca\b|\btampoco\b|\bnadie\b/],
  ['si', /\bsi\b|\bclaro\b|\bcorrecto\b|\bexacto\b|\brecibi\b|\blleg(o|aron)\b/],
];

/** Lo que quiso decir la persona, o null si no se entiende. Quien la usa confirma antes de guardar. */
export function interpretar(frase: string): Respuesta | null {
  const texto = frase.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim();
  return REGLAS.find(([, patron]) => patron.test(texto))?.[0] ?? null;
}

const NUMEROS: Record<string, number> = {
  cero: 0, un: 1, uno: 1, una: 1, dos: 2, tres: 3, cuatro: 4, cinco: 5, seis: 6, siete: 7, ocho: 8, nueve: 9,
  diez: 10, once: 11, doce: 12, trece: 13, catorce: 14, quince: 15, dieciseis: 16, diecisiete: 17, dieciocho: 18,
  diecinueve: 19, veinte: 20, treinta: 30, cuarenta: 40, cincuenta: 50, cien: 100,
};

/**
 * Cuántos dijo la persona: el primer número, en cifras o en palabras («me llegaron tres», «12», «nada»).
 * Null si no dijo ninguno. En «un momento» la palabra «un» no es una cantidad.
 */
export function cantidadDicha(frase: string): number | null {
  const texto = frase.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
  const cifra = texto.match(/\d+/);
  if (cifra) return Number(cifra[0]);
  if (/\bnada\b|\bningun[oa]?\b|\b(no|nunca)\b.*\b(llego|llegaron|recibi|dieron)\b/.test(texto)) return 0;
  const palabras = texto.split(/[^a-z]+/).filter(Boolean);
  for (const [i, palabra] of palabras.entries()) {
    if (!(palabra in NUMEROS) || (palabra === 'un' && palabras[i + 1] === 'momento')) continue;
    const base = NUMEROS[palabra];
    const unidad = palabras[i + 1] === 'y' ? NUMEROS[palabras[i + 2]] : undefined;   // «treinta y cinco»
    return base >= 20 && unidad !== undefined && unidad < 10 ? base + unidad : base;
  }
  return null;
}
