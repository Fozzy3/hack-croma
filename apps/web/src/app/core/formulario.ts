export type Campos = Record<string, string>;

/** Los campos de un formulario nativo, por su `name`. */
export function campos(evento: Event): Campos {
  return Object.fromEntries(new FormData(evento.currentTarget as HTMLFormElement)) as Campos;
}

/** Hoy en Bogotá como AAAA-MM-DD, que es lo que usa `<input type="date">`. */
export const hoy = (): string => new Date().toLocaleDateString('en-CA', { timeZone: 'America/Bogota' });

export const haceDias = (dias: number): string => (dias === 0 ? 'desde hoy' : `hace ${dias} ${dias === 1 ? 'día' : 'días'}`);
