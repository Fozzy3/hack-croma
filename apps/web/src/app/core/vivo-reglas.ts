/**
 * Lo que no depende del navegador en `/vivo`: la URL, la espera entre reintentos y a quién le toca un aviso.
 * Va aparte para probarlo con `node --test` (vivo-reglas.test.mjs).
 */

/** Las áreas que avisa la API (ver docs/api-operacion.md, «En vivo»). `cadena` es lo que no cae en otra. */
export type Area = 'cupo' | 'alertas' | 'facturas' | 'proveedores' | 'llamadas' | 'veeduria' | 'beneficiarios' | 'cadena';

/** Lo que manda el servidor. Nunca trae datos del negocio: solo qué área cambió. */
export interface Aviso {
  tipo: 'cambio' | 'ping';
  area?: Area;
  id?: number;
  bloque?: number;
}

/** wss con https y ws con http, en el mismo host que la API. */
export function urlVivo(apiBase: string): string {
  return apiBase.replace(/^http/, 'ws').replace(/\/+$/, '') + '/vivo';
}

/** Espera exponencial con azar (entre la mitad y el total), de 1 s hasta 30 s: tras una caída no vuelven todos a la vez. */
export function espera(intento: number, azar: number = Math.random()): number {
  const tope = Math.min(30_000, 1_000 * 2 ** Math.max(0, intento));
  return Math.round(tope / 2 + (tope / 2) * azar);
}

/** ¿Le interesa este aviso a quien escucha `areas`? `'*'` escucha todo (la cadena cambia con cada aviso). */
export function leToca(areas: readonly Area[] | '*', area: Area | undefined): boolean {
  return area !== undefined && (areas === '*' || areas.includes(area));
}

/** Un mensaje del socket, o null si no se entiende (se ignora). */
export function leer(texto: unknown): Aviso | null {
  if (typeof texto !== 'string') return null;
  try {
    const a = JSON.parse(texto) as Aviso;
    return a && (a.tipo === 'cambio' || a.tipo === 'ping') ? a : null;
  } catch {
    return null;
  }
}
