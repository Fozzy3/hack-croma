/**
 * Red de proveedores (`GET /analisis/red?nit=`): tipos y el acomodo del grafo. Sin Angular ni librerías: se prueba con
 * `node --test src/app/features/colusion/red.test.mjs`. Las personas nunca llegan aquí: el back solo dice «mismo
 * representante legal», sin documento ni huella.
 */

export type TipoVinculo = 'mismo_representante' | 'socio_comun' | 'mismo_telefono' | 'misma_direccion' | 'cotizan_juntas';

export interface Bandera {
  tipo: 'creada_despues_sismo' | 'objeto_incoherente';
  evidencia: string;
}

export interface Nodo {
  nit: string;
  razonSocial: string | null;
  /** 0 la empresa consultada, 1 sus vecinas, 2 las vecinas de estas. */
  nivel: number;
  matricula: string | null;
  ciiu: string | null;
  actividad: string | null;
  fuente: string;
  banderas: Bandera[];
}

export interface Arista {
  origen: string;
  destino: string;
  vinculos: { tipo: TipoVinculo; evidencia: string }[];
}

export interface Red {
  raiz: string;
  nodos: Nodo[];
  aristas: Arista[];
  fuentes: string[];
  recortada: boolean;
}

export const VINCULOS: Record<TipoVinculo, string> = {
  mismo_representante: 'Mismo representante legal',
  socio_comun: 'Socio común',
  mismo_telefono: 'Mismo teléfono',
  misma_direccion: 'Misma dirección',
  cotizan_juntas: 'Cotizaron juntas',
};

export const BANDERAS: Record<Bandera['tipo'], string> = {
  creada_despues_sismo: 'Creada después del sismo',
  objeto_incoherente: 'Actividad que no cuadra',
};

/** Cotizar juntas es normal entre competidores: la línea va punteada y no cuenta como vínculo de registro. */
export const soloCotizan = (a: Arista): boolean => a.vinculos.every((v) => v.tipo === 'cotizan_juntas');

/** «Acueductos Ejemplo S.A.S.» → «Acueductos Ejemplo»: en un celular no cabe más. */
export function etiqueta(n: Pick<Nodo, 'razonSocial' | 'nit'>, maximo = 18): string {
  const nombre = (n.razonSocial ?? '').replace(/\s+(S\.?\s?A\.?\s?S\.?|S\.?A\.?|LTDA\.?|E\.?S\.?P\.?)\s*$/i, '').trim();
  if (!nombre) {
    return `NIT ${n.nit}`;
  }
  return nombre.length > maximo ? `${nombre.slice(0, maximo - 1).trimEnd()}…` : nombre;
}

export interface Punto {
  nit: string;
  x: number;
  y: number;
}

/**
 * Acomodo por fuerzas (Fruchterman-Reingold), determinista: la misma red sale igual en cada recarga. Arranca con la
 * raíz al centro y cada nivel en un anillo; las aristas atraen y los nodos se repelen. Devuelve posiciones dentro de
 * `ancho` × `alto` con `margen` libre para las etiquetas.
 */
export function acomodar(red: Pick<Red, 'nodos' | 'aristas' | 'raiz'>, ancho = 100, alto = 80, margen = 12): Punto[] {
  const n = red.nodos.length;
  if (!n) {
    return [];
  }
  const cx = ancho / 2;
  const cy = alto / 2;
  const porNivel = new Map<number, string[]>();
  for (const nodo of red.nodos) {
    porNivel.set(nodo.nivel, [...(porNivel.get(nodo.nivel) ?? []), nodo.nit]);
  }
  const pos = new Map<string, { x: number; y: number }>();
  for (const [nivel, nits] of porNivel) {
    nits.forEach((nit, i) => {
      if (nivel === 0) {
        pos.set(nit, { x: cx, y: cy });
        return;
      }
      const angulo = (2 * Math.PI * i) / nits.length + nivel * 0.6;
      const radio = Math.min(ancho, alto) * (nivel === 1 ? 0.22 : 0.4);
      pos.set(nit, { x: cx + radio * Math.cos(angulo), y: cy + radio * Math.sin(angulo) });
    });
  }
  const k = Math.sqrt(((ancho - 2 * margen) * (alto - 2 * margen)) / n) * 0.9;
  const nits = red.nodos.map((x) => x.nit);
  let temperatura = ancho / 8;
  for (let paso = 0; paso < 250; paso++) {
    const mov = new Map(nits.map((nit) => [nit, { x: 0, y: 0 }]));
    for (let i = 0; i < n; i++) {
      for (let j = i + 1; j < n; j++) {
        const a = pos.get(nits[i])!;
        const b = pos.get(nits[j])!;
        let dx = a.x - b.x;
        let dy = a.y - b.y;
        let d = Math.hypot(dx, dy);
        if (d < 0.01) {
          dx = 0.01 * (i + 1);
          dy = 0.01 * (j + 1);
          d = Math.hypot(dx, dy);
        }
        const f = (k * k) / d;
        mov.get(nits[i])!.x += (dx / d) * f;
        mov.get(nits[i])!.y += (dy / d) * f;
        mov.get(nits[j])!.x -= (dx / d) * f;
        mov.get(nits[j])!.y -= (dy / d) * f;
      }
    }
    for (const arista of red.aristas) {
      const a = pos.get(arista.origen);
      const b = pos.get(arista.destino);
      if (!a || !b) {
        continue;
      }
      const dx = a.x - b.x;
      const dy = a.y - b.y;
      const d = Math.max(Math.hypot(dx, dy), 0.01);
      const f = (d * d) / k;
      mov.get(arista.origen)!.x -= (dx / d) * f;
      mov.get(arista.origen)!.y -= (dy / d) * f;
      mov.get(arista.destino)!.x += (dx / d) * f;
      mov.get(arista.destino)!.y += (dy / d) * f;
    }
    for (const nit of nits) {
      const p = pos.get(nit)!;
      const m = mov.get(nit)!;
      const d = Math.max(Math.hypot(m.x, m.y), 0.01);
      // La raíz se queda cerca del centro: es la que se está mirando.
      const freno = nit === red.raiz ? 0.3 : 1;
      p.x = Math.min(ancho - margen, Math.max(margen, p.x + (m.x / d) * Math.min(d, temperatura) * freno));
      p.y = Math.min(alto - margen / 2, Math.max(margen / 2, p.y + (m.y / d) * Math.min(d, temperatura) * freno));
    }
    temperatura *= 0.97;
  }
  return nits.map((nit) => ({ nit, x: redondear(pos.get(nit)!.x), y: redondear(pos.get(nit)!.y) }));
}

const redondear = (v: number): number => Math.round(v * 100) / 100;
