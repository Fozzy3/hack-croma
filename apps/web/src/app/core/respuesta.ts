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
