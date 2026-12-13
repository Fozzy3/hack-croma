import { Injectable, inject, signal } from '@angular/core';

import { Api } from '../../core/api';
import { pesos } from '../../core/pesos';

export interface Rubro {
  id: number;
  nombre: string;
  porcentajePb: number;
  tope: number;
  asignado: number;
  facturado: number;
  pagado: number;
  disponible: number;
  excedente: number;
}

export interface Cuadre {
  total: number;
  /** Puntos básicos sin repartir entre rubros. */
  reservaPb: number;
  rubros: Rubro[];
}

export interface Actor {
  id: number;
  nombre: string;
  tipo: string;
  comprometido: number;
  asignado: number;
}

export interface Compromiso {
  id: number;
  actorId: number;
  valor: number;
  respaldo: string;
  vigente: boolean;
  /** Hasta verificarse no mueve los topes. */
  verificado: boolean;
}

/**
 * Fase de la urgencia (Ley 1523 de 2012, art. 66): `numero` 1, 2 o 3, o 0 si la contratación directa ya
 * no la cubre la declaratoria. `dia` cuenta desde 1 el día de la declaratoria.
 */
export interface Fase {
  numero: number;
  nombre: string;
  dia: number;
  declaratoria: string;
  fecha: string;
  hasta: string | null;
  topeDirecto: number;
  porcentajeTope: number;
  exigeJustificacion: boolean;
  /** Caracteres de la justificación reforzada; 0 si la fase no la pide. */
  reforzadaMinimo: number;
  requisitos: string[];
  vigente: boolean;
}

/** Lo que daría la misma asignación otro día de la emergencia. No se guarda nada. */
export interface Simulacion {
  fase: Fase;
  estado: 'aceptada' | 'bloqueada' | 'revision';
  regla: string | null;
  faltante: number;
  mensaje: string | null;
  alertas: { tipo: string; evidencia: string }[];
}

/** Si está bloqueada, `regla` dice por qué: C1 (rubro), C2 (actor), P1 o P2 (proveedor), U1 a U3 (fase de la urgencia). */
export interface Asignacion {
  id: number;
  actorId: number;
  rubroId: number;
  proveedor: string;
  municipio: string;
  item: string;
  unidad: string;
  valor: number;
  precioReferencia: number | null;
  rol: string;
  estado: 'aceptada' | 'bloqueada' | 'revision' | 'rechazada' | 'anulada';
  regla: string | null;
  faltante: number;
}

/** Por qué no se aceptó, o null si no hay nada que explicar. */
export function porQueNo(a: Asignacion): string | null {
  switch (a.regla) {
    case 'P1': return 'El proveedor no está aprobado';
    case 'P2': return `Supera en ${pesos(a.faltante)} el máximo del proveedor`;
    case 'P3': return `Supera en ${pesos(a.faltante)} el cupo que le dejó la comunidad al proveedor`;
    case 'C1': return `Le faltaban ${pesos(a.faltante)} al rubro`;
    case 'C2': return `Le faltaban ${pesos(a.faltante)} al actor`;
    case 'U1': return 'La declaratoria ya no cubría la contratación directa';
    case 'U2': return `Superaba en ${pesos(a.faltante)} el tope de la fase de la urgencia`;
    case 'U3': return 'Le faltaba la justificación que pide la fase de la urgencia';
    default: return null;
  }
}

export interface PrecioReferencia {
  item: string;
  unidad: string;
  mediana: number;
}

@Injectable({ providedIn: 'root' })
export class Cupo {
  private readonly api = inject(Api);

  readonly cuadre = signal<Cuadre | null>(null);
  readonly actores = signal<Actor[]>([]);
  readonly compromisos = signal<Compromiso[]>([]);
  readonly asignaciones = signal<Asignacion[]>([]);
  readonly fase = signal<Fase | null>(null);

  async cargar(): Promise<void> {
    const [cuadre, actores, compromisos, asignaciones] = await Promise.all([
      this.api.get<Cuadre>('/cuadre'),
      this.api.get<Actor[]>('/actores'),
      this.api.get<Compromiso[]>('/compromisos'),
      this.api.get<Asignacion[]>('/asignaciones'),
    ]);
    this.cuadre.set(cuadre);
    this.actores.set(actores);
    this.compromisos.set(compromisos);
    this.asignaciones.set(asignaciones);
    // La fase es una ayuda: si no responde, el cupo se muestra igual.
    this.fase.set(await this.api.get<Fase>('/cupo/fase').catch(() => null));
  }

  /** Fase de otra fecha (AAAA-MM-DD), para la vista previa por día. */
  faseDe(fecha: string): Promise<Fase> {
    return this.api.get<Fase>('/cupo/fase', { fecha });
  }

  /** Evalúa la asignación como si se pidiera el día `dia` de la emergencia. El back deshace todo. */
  simular(cuerpo: unknown, dia: number): Promise<Simulacion> {
    return this.api.post<Simulacion>(`/cupo/simular-fase?dia=${dia}`, cuerpo);
  }

  precios(item: string): Promise<PrecioReferencia[]> {
    return this.api.get<PrecioReferencia[]>('/analisis/precios', { item });
  }

  enviar<T>(ruta: string, cuerpo: unknown): Promise<T> {
    return this.api.post<T>(ruta, cuerpo);
  }
}
