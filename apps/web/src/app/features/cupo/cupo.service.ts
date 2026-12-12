import { Injectable, inject, signal } from '@angular/core';

import { Api } from '../../core/api';

export interface Rubro {
  id: number;
  nombre: string;
  porcentajePb: number;
  tope: number;
  asignado: number;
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
}

/** `regla` es null si se aceptó; si no, dice qué regla la bloqueó (C1 o C2). */
export interface Asignacion {
  id: number;
  actorId: number;
  rubroId: number;
  proveedor: string;
  municipio: string;
  item: string;
  valor: number;
  regla: string | null;
  faltante: number;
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

  enviar<T>(ruta: string, cuerpo: unknown): Promise<T> {
    return this.api.post<T>(ruta, cuerpo);
  }
}
