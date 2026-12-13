import type { Municipio } from './municipios';

/** Un contrato de la plataforma o de SECOP, ya listo para el mapa y la tabla. */
export interface Punto {
  clave: string;
  quien: string;
  proveedor: string;
  objeto: string;
  valor: number;
  /** Solo lo aceptado suma valor: un contrato bloqueado o anulado se ve, pero no es plata contratada. */
  cuenta: boolean;
  lugar: string;
  detalle: string;
  estado: string;
  /** Día de la firma, AAAA-MM-DD. Los contratos de la plataforma no la traen. */
  firma: string | null;
  alerta: boolean;
  url: string | null;
  donde: Municipio | undefined;
}

export interface Lugar {
  donde: Municipio;
  propio: number;
  secop: number;
  contratos: number;
  /** Cuántos de esos contratos son de la plataforma. */
  propios: number;
  alerta: boolean;
}

export type Campo = 'objeto' | 'lugar' | 'quien' | 'estado' | 'firma' | 'valor';

const DIA = 86_400_000;
const ESPANOL = new Intl.Collator('es', { sensitivity: 'base', numeric: true });

const plano = (texto: string): string => texto.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();

export const sumar = (puntos: Punto[]): number => puntos.reduce((suma, p) => suma + (p.cuenta ? p.valor : 0), 0);

/** Todas las palabras buscadas, en cualquier orden y sin importar tildes ni mayúsculas. */
export function contiene(frase: string, buscado: string): boolean {
  const texto = plano(frase);
  return plano(buscado).split(/\s+/).every((palabra) => texto.includes(palabra));
}

export function coincide(p: Punto, buscado: string): boolean {
  return contiene(`${p.quien} ${p.proveedor} ${p.objeto} ${p.lugar} ${p.detalle} ${p.estado}`, buscado);
}

/** De mayor a menor valor. Lo que no tiene municipio reconocible queda por fuera. */
export function porMunicipio(propios: Punto[], secop: Punto[]): Lugar[] {
  const lugares = new Map<Municipio, Lugar>();
  const agregar = (puntos: Punto[], fuente: 'propio' | 'secop') => {
    for (const p of puntos) {
      if (!p.donde) {
        continue;
      }
      const lugar = lugares.get(p.donde) ?? { donde: p.donde, propio: 0, secop: 0, contratos: 0, propios: 0, alerta: false };
      lugar[fuente] += p.cuenta ? p.valor : 0;
      lugar.contratos++;
      lugar.propios += fuente === 'propio' ? 1 : 0;
      lugar.alerta ||= p.alerta;
      lugares.set(p.donde, lugar);
    }
  };
  agregar(propios, 'propio');
  agregar(secop, 'secop');
  return [...lugares.values()].sort((a, b) => b.propio + b.secop - a.propio - a.secop);
}

/** Los municipios que juntan el 80 % del valor: unos pocos lejanos no deben alejar todo el mapa. */
export function encuadre(lugares: Lugar[]): Lugar[] {
  const meta = lugares.reduce((suma, l) => suma + l.propio + l.secop, 0) * .8;
  let suma = 0;
  return lugares.filter((l, i) => {
    const entra = i === 0 || suma < meta;
    suma += l.propio + l.secop;
    return entra;
  });
}

export function porDia(firmas: (string | null)[]): { dia: string; contratos: number }[] {
  const cuenta = new Map<string, number>();
  for (const f of firmas) {
    if (f) {
      cuenta.set(f, (cuenta.get(f) ?? 0) + 1);
    }
  }
  const dias = [...cuenta.keys()].sort();
  if (!dias.length) {
    return [];
  }
  const inicio = Date.parse(dias[0]);
  return Array.from({ length: (Date.parse(dias[dias.length - 1]) - inicio) / DIA + 1 }, (_, i) => {
    const dia = new Date(inicio + i * DIA).toISOString().slice(0, 10);
    return { dia, contratos: cuenta.get(dia) ?? 0 };
  });
}

/** `sentido` es 1 (ascendente) o -1. Lo vacío va al final en los dos. */
export function ordenar(puntos: Punto[], campo: Campo, sentido: 1 | -1): Punto[] {
  return [...puntos].sort((a, b) => {
    const x = a[campo];
    const y = b[campo];
    if (x === null || y === null) {
      return Number(x === null) - Number(y === null);
    }
    return sentido * (typeof x === 'number' && typeof y === 'number' ? x - y : ESPANOL.compare(String(x), String(y)));
  });
}
