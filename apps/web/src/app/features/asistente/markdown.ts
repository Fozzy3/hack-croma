/** Un trozo de texto, en negrita o no. */
export interface Trozo {
  texto: string;
  negrita: boolean;
}

/** Párrafo (líneas con salto) o lista. Se pintan con nodos: nunca pasa por innerHTML. */
export type Bloque =
  | { tipo: 'p'; lineas: Trozo[][] }
  | { tipo: 'ul' | 'ol'; items: Trozo[][] };

const VINETA = /^\s*[-*•]\s+(.*)$/;
const NUMERO = /^\s*\d+[.)]\s+(.*)$/;

/** Markdown simple: párrafos, listas con viñeta o número y **negritas**. Lo demás queda como texto. */
export function bloques(texto: string): Bloque[] {
  const salida: Bloque[] = [];
  let lista: { tipo: 'ul' | 'ol'; items: Trozo[][] } | null = null;
  let parrafo: { tipo: 'p'; lineas: Trozo[][] } | null = null;
  for (const linea of texto.replace(/\r/g, '').split('\n')) {
    const item = VINETA.exec(linea) ?? NUMERO.exec(linea);
    if (item) {
      const tipo = VINETA.test(linea) ? 'ul' : 'ol';
      parrafo = null;
      if (lista?.tipo !== tipo) {
        lista = { tipo, items: [] };
        salida.push(lista);
      }
      lista.items.push(trozos(item[1]));
    } else if (!linea.trim()) {
      lista = parrafo = null;
    } else {
      lista = null;
      if (!parrafo) {
        parrafo = { tipo: 'p', lineas: [] };
        salida.push(parrafo);
      }
      parrafo.lineas.push(trozos(linea.trim()));
    }
  }
  return salida;
}

function trozos(linea: string): Trozo[] {
  // Los impares de un split por ** quedaron entre dos marcas: van en negrita.
  const partes = linea.split('**');
  if (partes.length % 2 === 0) {
    return [{ texto: linea, negrita: false }];   // marcas sin cerrar: texto tal cual
  }
  return partes.map((texto, i) => ({ texto, negrita: i % 2 === 1 })).filter((t) => t.texto);
}

/** Lo que se lee en voz alta: sin marcas de Markdown. */
export function plano(texto: string): string {
  return texto.replace(/\*\*/g, '').replace(/^\s*(?:[-*•]|\d+[.)])\s+/gm, '').replace(/\s+/g, ' ').trim();
}
