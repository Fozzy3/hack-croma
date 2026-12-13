/**
 * Tipos y reglas de la comparación de cotizaciones (señales de colusión). Sin Angular: se prueba con
 * `node --test src/app/features/colusion/colusion.test.mjs`. Guía del motor: docs/front-colusion.md.
 */

export type Nivel = 'verde' | 'amarillo' | 'rojo';

export interface Cotizacion {
  nit: string;
  razonSocial: string;
  direccion: string;
  propuesta: string;
  /** Ítem -> precio unitario en pesos enteros. */
  precios: Record<string, number>;
  /** Huella SHA-256 del documento del representante legal. Nunca el número. */
  representante?: string;
}

export interface Senal {
  tipo: 'misma_direccion' | 'texto_copiado' | 'precios_calcados' | 'mismo_representante' | 'red_vinculada';
  proveedores: string[];
  evidencia: string;
}

/** Lo que el back guarda y sella en la cadena. `asignacionId` null: se comparó sin contrato. */
export interface Comparacion {
  id?: number;
  asignacionId?: number | null;
  nivel: Nivel;
  senales: Senal[];
  proveedores?: { nit: string; razonSocial: string }[];
  huella?: string;
  creadaEn?: string;
}

/** Lo que se escribe en el formulario, todo como texto. `precios` va en el orden de los ítems. */
export interface EmpresaBorrador {
  nit: string;
  razonSocial: string;
  direccion: string;
  representante: string;
  propuesta: string;
  precios: string[];
}

export const MINIMO = 2;
export const MAXIMO = 20;

export const NIVELES: Record<Nivel, { titulo: string; icono: string }> = {
  verde: { titulo: 'Verde: sin señales de acuerdo entre las empresas', icono: 'm8 12 3 3 5-6' },
  amarillo: { titulo: 'Amarillo: hay señales por revisar', icono: 'M12 7v5l3 2' },
  rojo: { titulo: 'Rojo: varias señales entre las mismas empresas', icono: 'm9 9 6 6m0-6-6 6' },
};

export const SENALES: Record<Senal['tipo'], string> = {
  misma_direccion: 'Misma dirección',
  texto_copiado: 'Texto copiado',
  precios_calcados: 'Precios calcados',
  mismo_representante: 'Mismo representante legal',
  red_vinculada: 'Vinculadas en el registro',
};

export const vacia = (items: number): EmpresaBorrador => ({
  nit: '', razonSocial: '', direccion: '', representante: '', propuesta: '', precios: Array(items).fill(''),
});

/** Una empresa sin nada escrito no cuenta: así el bloque opcional de /cupo puede quedar vacío. */
export const enBlanco = (e: EmpresaBorrador): boolean =>
  ![e.nit, e.razonSocial, e.direccion, e.representante, e.propuesta, ...e.precios].some((v) => v.trim());

const entero = (texto: string): number | null => {
  const limpio = texto.replace(/[\s$]/g, '');
  return /^(\d+|\d{1,3}(\.\d{3})+)$/.test(limpio) ? Number(limpio.replaceAll('.', '')) : null;
};

const sinTildes = (texto: string): string =>
  texto.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();

/**
 * Valida como el back (docs/front-colusion.md) y arma el cuerpo. El back no dice cuál cotización
 * falló; aquí sí. Los precios vacíos se omiten: no todas las empresas cotizan todos los ítems.
 */
export function armar(items: string[], empresas: EmpresaBorrador[]): { cotizaciones: Cotizacion[] } | { error: string } {
  const llenas = empresas.filter((e) => !enBlanco(e));
  if (llenas.length < MINIMO || llenas.length > MAXIMO) {
    return { error: `Se comparan entre ${MINIMO} y ${MAXIMO} cotizaciones` };
  }
  const nombres = items.map((i) => i.trim());
  const vistos = new Set<string>();
  for (const [n, nombre] of nombres.entries()) {
    if (!nombre && llenas.some((e) => e.precios[n]?.trim())) {
      return { error: `Falta el nombre del ítem ${n + 1}` };
    }
    if (nombre && vistos.has(sinTildes(nombre))) {
      return { error: `El ítem «${nombre}» está repetido` };
    }
    vistos.add(sinTildes(nombre));
  }
  const nits = new Set<string>();
  const cotizaciones: Cotizacion[] = [];
  for (const [n, e] of llenas.entries()) {
    const cual = e.razonSocial.trim() || `la cotización ${n + 1}`;
    const nit = e.nit.replace(/[\s.]/g, '').replace(/-\d$/, '');
    if (!/^[89]\d{8}$/.test(nit)) {
      return { error: `El NIT de ${cual} debe ser de una empresa: nueve dígitos que empiezan por 8 o 9` };
    }
    if (nits.has(nit)) {
      return { error: `El NIT ${nit} está repetido: cada cotización debe ser de un proveedor distinto` };
    }
    nits.add(nit);
    if (!e.razonSocial.trim() || !e.direccion.trim()) {
      return { error: `Faltan la razón social o la dirección de ${cual}` };
    }
    if (e.razonSocial.trim().length > 500 || e.direccion.trim().length > 500) {
      return { error: `La razón social o la dirección de ${cual} pasan de 500 caracteres` };
    }
    if (e.propuesta.length > 20000) {
      return { error: `La propuesta de ${cual} pasa de 20.000 caracteres` };
    }
    const precios: Record<string, number> = {};
    for (const [i, texto] of e.precios.entries()) {
      if (!texto?.trim() || !nombres[i]) {
        continue;
      }
      const valor = entero(texto);
      if (!valor) {
        return { error: `El precio de «${nombres[i]}» de ${cual} va en pesos enteros mayores que cero` };
      }
      precios[nombres[i]] = valor;
    }
    if (!Object.keys(precios).length) {
      return { error: `Faltan los precios de ${cual}` };
    }
    const cotizacion: Cotizacion = {
      nit, razonSocial: e.razonSocial.trim(), direccion: e.direccion.trim(), propuesta: e.propuesta.trim(), precios,
    };
    if (e.representante.trim()) {
      cotizacion.representante = e.representante.trim();
    }
    cotizaciones.push(cotizacion);
  }
  return { cotizaciones };
}

/** Igual que el back: sin puntos, guiones ni espacios, en mayúsculas. Una huella ya hecha se deja. */
export function normalizarDocumento(documento: string): string {
  const limpio = documento.trim().toLowerCase();
  return /^[0-9a-f]{64}$/.test(limpio) ? limpio : documento.replace(/[^0-9A-Za-z]/g, '').toUpperCase();
}

/**
 * El documento sale del navegador ya convertido en huella SHA-256. Sin `crypto.subtle` (http fuera de
 * localhost) va normalizado y el back calcula la huella: tampoco lo guarda.
 */
export async function huellaDocumento(documento: string): Promise<string> {
  const normalizado = normalizarDocumento(documento);
  if (/^[0-9a-f]{64}$/.test(normalizado) || !globalThis.crypto?.subtle) {
    return normalizado;
  }
  const bytes = await globalThis.crypto.subtle.digest('SHA-256', new TextEncoder().encode(normalizado));
  return [...new Uint8Array(bytes)].map((b) => b.toString(16).padStart(2, '0')).join('');
}

/** Las señales agrupadas por par de empresas: así se lee qué par junta varias. */
export function porPar(senales: Senal[]): { par: string[]; senales: Senal[] }[] {
  const grupos = new Map<string, { par: string[]; senales: Senal[] }>();
  for (const s of senales) {
    const clave = s.proveedores.join('\u0000');
    const grupo = grupos.get(clave) ?? { par: s.proveedores, senales: [] };
    grupo.senales.push(s);
    grupos.set(clave, grupo);
  }
  return [...grupos.values()].sort((a, b) => b.senales.length - a.senales.length);
}

/** El ejemplo en rojo de docs/front-colusion.md. Empresas ficticias. */
export const EJEMPLO: { items: string[]; empresas: EmpresaBorrador[] } = {
  items: ['Tanque 2.000 L', 'Filtro', 'Manguera'],
  empresas: [
    {
      nit: '999000001', razonSocial: 'Acueductos Ejemplo S.A.S.', direccion: 'Calle 10 # 5-20', representante: '',
      propuesta: 'Ofrecemos el suministro de tanques de agua potable para las familias afectadas por el sismo con entrega en diez días y garantía de un año en todos los municipios',
      precios: ['1.100.000', '120.000', '45.000'],
    },
    {
      nit: '999000002', razonSocial: 'Filtros Ejemplo S.A.S.', direccion: 'Cll 10 No. 5-20', representante: '',
      propuesta: 'Ofrecemos el suministro de tanques de agua potable para las familias afectadas por el sismo con entrega en diez días y garantía de un año en todos los municipios',
      precios: ['1.155.000', '126.000', '47.250'],
    },
  ],
};
