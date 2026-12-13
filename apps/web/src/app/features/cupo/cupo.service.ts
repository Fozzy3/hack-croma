import { Injectable, inject, signal } from '@angular/core';

import { Api } from '../../core/api';
import type { Comparacion } from '../colusion/colusion';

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

/** Si está bloqueada, `regla` dice por qué: C1 (rubro), C2 (actor), P1 o P2 (proveedor). */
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
  }

  precios(item: string): Promise<PrecioReferencia[]> {
    return this.api.get<PrecioReferencia[]>('/analisis/precios', { item });
  }

  /** La comparación de cotizaciones guardada con una asignación. */
  colusion(asignacionId: number): Promise<Comparacion> {
    return this.api.get<Comparacion>(`/analisis/colusion/asignacion/${asignacionId}`);
  }

  enviar<T>(ruta: string, cuerpo: unknown): Promise<T> {
    return this.api.post<T>(ruta, cuerpo);
  }
}
