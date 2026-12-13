/** Lo que responde `/demo/ataques` (ver AtaqueService en el back). */
export interface Ataque {
  numero: number;
  titulo: string;
  intento: string;
  llave: string;
  caso: string;
  fuente: string;
  /** A: norma, fallo u órgano de control. B: prensa. */
  evidencia: 'A' | 'B';
}

export interface Paso {
  tipo: 'preparacion' | 'ataque' | 'freno';
  rol: string;
  accion: string;
  resultado: string;
}

export interface Resultado {
  numero: number;
  titulo: string;
  pasos: Paso[];
  frenado: boolean;
  llave: string | null;
  regla: string | null;
  mensaje: string | null;
  bloque: { id: number; contenido: string; hash: string } | null;
  cadenaIntegra: boolean;
  bloquesSellados: number;
  pesosEnJuego: number;
  pesosGirados: number;
  milisegundos: number;
  escenario: string;
}

export const TIPOS: Record<Paso['tipo'], string> = {
  preparacion: 'Preparación',
  ataque: 'Intento',
  freno: 'Freno',
};

/** Marcador: cuántos intentos, cuánto se intentó sacar y cuánto salió de verdad. */
export function marcador(resultados: Resultado[]): { intentos: number; frenados: number; enJuego: number; girados: number } {
  return resultados.reduce(
    (m, r) => ({
      intentos: m.intentos + 1,
      frenados: m.frenados + (r.frenado ? 1 : 0),
      enJuego: m.enJuego + r.pesosEnJuego,
      girados: m.girados + r.pesosGirados,
    }),
    { intentos: 0, frenados: 0, enJuego: 0, girados: 0 },
  );
}
