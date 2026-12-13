/** Respuesta de GET /rendicion/{municipio} (docs/rendicion.md). */
export interface Rendicion {
  municipio: string;
  departamento: string;
  divipola: string | null;
  guion: string;
  pie: string;
  texto: string;
  hechos: Record<string, unknown>;
  hechosJson: string;
  verificacion: {
    aprobada: boolean;
    fuente: 'deepinfra' | 'plantilla';
    plantillaPorRechazos: boolean;
    maximoRechazos: number;
    cifras: { texto: string; tipo: string; canonica: string }[];
    rechazadas: { frase: string; cifras: string[]; motivo: string }[];
  };
  huella: string;
  sellado: boolean;
  audio: string | null;
  voz: 'elevenlabs' | 'navegador';
}

export interface Fila {
  etiqueta: string;
  valor: string;
}

const NUMERO = new Intl.NumberFormat('es-CO', { maximumFractionDigits: 2 });

/** Lo que no se muestra en la tabla: ya está en el título o es un texto largo. */
const FUERA = new Set(['municipio', 'departamento', 'nota']);

const etiqueta = (ruta: string[]): string => {
  const texto = ruta.join(' · ').replaceAll('_', ' ');
  return texto.charAt(0).toUpperCase() + texto.slice(1);
};

const valor = (v: unknown): string => {
  if (v === null || v === undefined) return 'sin dato';
  if (typeof v === 'boolean') return v ? 'sí' : 'no';
  if (typeof v === 'number') return NUMERO.format(v);
  return String(v);
};

/** Los hechos anidados, en filas de «sección · campo → valor». Las listas de tipos van como «tipo: n». */
export function filas(hechos: Record<string, unknown>, ruta: string[] = []): Fila[] {
  const out: Fila[] = [];
  for (const [clave, v] of Object.entries(hechos)) {
    if (!ruta.length && FUERA.has(clave)) continue;
    if (Array.isArray(v)) {
      const partes = v.map((x) => (x && typeof x === 'object' ? Object.values(x).map(valor).join(': ') : valor(x)));
      out.push({ etiqueta: etiqueta([...ruta, clave]), valor: partes.join(', ') || 'ninguna' });
    } else if (v && typeof v === 'object') {
      out.push(...filas(v as Record<string, unknown>, [...ruta, clave]));
    } else {
      out.push({ etiqueta: etiqueta([...ruta, clave]), valor: valor(v) });
    }
  }
  return out;
}
