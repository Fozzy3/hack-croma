import { interpretar } from './respuesta.ts';

/** La conversación después de «no llegó»: la voz y la pantalla mueven el mismo estado. */
export type Ruta = 'peticion' | 'veeduria' | 'tutela';
export type Paso = 'oferta' | 'urgente' | 'colectivo' | 'elegir' | 'consentir' | 'abrir' | 'persona' | 'fin' | 'pausa';

export interface Estado {
  paso: Paso;
  urgente: boolean;
  /** Les pasó a varias familias. */
  colectivo?: boolean;
  ruta: Ruta | null;
  /** Veces seguidas que no se oyó o no se entendió. A la segunda, la voz calla y quedan los botones. */
  fallos: number;
  silencio: boolean;
  /** Dónde se quedó la voz al rendirse: los botones siguen desde ahí, para no saltarse la urgencia ni el 123. */
  pausaEn?: Paso;
}

export const INICIO: Estado = { paso: 'oferta', urgente: false, ruta: null, fallos: 0, silencio: false };

export const NOMBRES: Record<Ruta, string> = { peticion: 'derecho de petición', veeduria: 'veeduría ciudadana', tutela: 'acción de tutela' };

/** Igual que en el servidor (Ruta.aconsejar): la tutela nunca es el primer paso automático. */
export const recomendada = (e: Pick<Estado, 'urgente' | 'colectivo'>): Ruta => (e.urgente ? 'tutela' : e.colectivo ? 'veeduria' : 'peticion');

const limpio = (frase: string) => frase.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();

const RUTAS: [Ruta, RegExp][] = [
  ['peticion', /\bpeticion\b|\bprimer[ao]?\b/],
  ['veeduria', /\bve+duria\b|\bsegund[ao]\b|\bvigilar\b/],
  ['tutela', /\btutela\b|\btercer[ao]?\b|\bjuez\b/],
];

/** La ruta que nombró. Si nombró más de una, null: mejor preguntar otra vez. */
export function rutaDicha(frase: string): Ruta | null {
  const texto = limpio(frase);
  const dichas = RUTAS.filter(([, patron]) => patron.test(texto));
  return dichas.length === 1 && !/\bno (quiero|la|esa|el)\b/.test(texto) ? dichas[0][0] : null;
}

export function quierePersona(frase: string): boolean {
  return /\b(una|con alguna) persona\b|\bhumano\b|\basesora?\b|\bfuncionari[oa]\b|\bcon alguien\b/.test(limpio(frase));
}

/** «Sí, no tenemos comida» es un sí: aquí un «no» mal leído deja a alguien en peligro sin el 123. */
function hayUrgencia(frase: string): boolean | null {
  const texto = limpio(frase).trim();
  if (/^si\b/.test(texto) || /\b(no|sin) (tenemos |tengo |hay |nos queda )?(que comer|comida|agua|techo|donde|medicina|remedio)/.test(texto)) return true;
  const dicho = interpretar(frase);
  return dicho === 'si' ? true : dicho === 'no' ? false : null;
}

/** «A los vecinos tampoco» es un sí: les pasó a varias familias. Si no sabe, se sigue como si fuera solo la suya. */
function lesPasoAVarias(frase: string): boolean | null {
  const texto = limpio(frase).trim();
  if (/\b(solo|nadie mas)\b/.test(texto)) return false;
  if (/^si\b|\btampoco\b|\bvari[ao]s\b|\btod[ao]s\b|\bvecin[ao]s?\b|\bmuch[ao]s\b/.test(texto)) return true;
  const dicho = interpretar(frase);
  return dicho === 'si' ? true : dicho === 'no' || dicho === 'no_sabe' ? false : null;
}

/** Lo siguiente según lo que dijo la persona. Nunca elige por ella: lo que no se entiende se vuelve a preguntar. */
export function avanzar(e: Estado, frase: string): Estado {
  const a = (cambio: Partial<Estado>): Estado => ({ ...e, fallos: 0, silencio: false, ...cambio });
  if (quierePersona(frase)) return a({ paso: 'persona' });
  const dicho = interpretar(frase);
  const ruta = rutaDicha(frase);
  switch (e.paso) {
    case 'oferta':
      if (ruta) return a({ paso: 'urgente', ruta });
      if (dicho === 'si') return a({ paso: 'urgente' });
      if (dicho === 'no') return a({ paso: 'fin' });
      break;
    case 'urgente': {
      const urgente = hayUrgencia(frase);
      if (urgente !== null) return a({ paso: urgente ? 'elegir' : 'colectivo', urgente });
      break;
    }
    case 'colectivo': {
      const colectivo = lesPasoAVarias(frase);
      if (colectivo !== null) return a({ paso: 'elegir', colectivo });
      break;
    }
    case 'elegir':
      if (ruta) return a({ paso: 'consentir', ruta });
      if (/\brecomiend|\bla que (me )?dij/.test(limpio(frase)) || dicho === 'si') return a({ paso: 'consentir', ruta: recomendada(e) });
      if (/\bningun|\bnada\b/.test(limpio(frase))) return a({ paso: 'fin' });
      break;
    case 'consentir':
      if (ruta && ruta !== e.ruta) return a({ ruta });
      if (/\botra\b|\bcambi/.test(limpio(frase))) return a({ paso: 'elegir', ruta: null });
      if (dicho === 'si') return a({ paso: 'abrir' });
      if (dicho === 'no') return a({ paso: 'fin' });
      break;
    default:
      return e;
  }
  return e.fallos ? { ...e, paso: 'pausa', fallos: 0, pausaEn: e.paso } : { ...e, fallos: 1, silencio: !frase.trim() };
}

/** Lo que dice la voz en cada paso. Frases cortas: se oyen una sola vez. */
export function guion(e: Estado): string {
  const antes = e.fallos ? (e.silencio ? 'No le escuché. ' : 'No le entendí bien. ') : '';
  switch (e.paso) {
    case 'oferta':
      return antes + 'Lamento que no le haya llegado completa. Puedo explicarle qué puede hacer. ¿Quiere que le cuente?';
    case 'urgente':
      return antes + '¿Hay ahora un riesgo urgente para la vida, la salud, la comida o el techo de su familia?';
    case 'colectivo':
      return antes + '¿Les pasó lo mismo a otras familias?';
    case 'elegir':
      return antes + (e.urgente ? 'Si hay peligro ahora, cuelgue y llame al uno dos tres. ' : '')
        + 'Hay tres caminos. Derecho de petición: le pide una respuesta a la entidad. Veeduría: varias personas vigilan la entrega y el gasto. '
        + 'Tutela: le pide a un juez que proteja un derecho fundamental. '
        + (e.urgente ? 'Por la urgencia, le recomiendo la tutela. ' : e.colectivo ? 'Como les pasó a varias familias, le recomiendo la veeduría. ' : 'Le recomiendo empezar por la petición: es gratis y obliga a la entidad a responder. ')
        + '¿Cuál prefiere?';
    case 'consentir':
      return antes + `Eligió ${NOMBRES[e.ruta!]}. Para abrir su caso guardo su elección y lo que contó de la entrega. `
        + 'No guardo su nombre, su documento ni su teléfono. ¿Me autoriza?';
    case 'persona':
      return 'Claro. Dejé anotado que quiere hablar con una persona. También puede llamar gratis a la Defensoría del Pueblo: '
        + 'cero uno, ocho mil, nueve catorce, ocho catorce. El número queda en la pantalla.';
    case 'pausa':
      return 'No le pude entender. Le dejo las opciones en la pantalla, sin afán.';
    case 'fin':
      return 'Está bien. Si cambia de opinión, puede retomarlo en la pantalla. Que esté muy bien.';
    case 'abrir':
      return 'Un momento, abro su caso.';
  }
}

/** «KC-4821-0937» dicho cifra por cifra. */
export function casoAbierto(numero: string): string {
  return `Listo. Su caso es el número ${numero.replace(/\D/g, '').split('').join(', ')}. El borrador queda en la pantalla. `
    + 'Nadie lo ha presentado: usted lo revisa, lo autoriza y lo lleva a la entidad. Es orientación y no reemplaza a un abogado.';
}
