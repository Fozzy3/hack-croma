import { Injectable, inject, signal } from '@angular/core';

import { Api } from './api';

/**
 * Lo que dijeron las fuentes al inscribirlo. `fuente` nombra las que respondieron («SECOP y RUES», «SECOP, RUES (Croma) y
 * Procuraduría», «SECOP»…) o es «simulado» (empresas ficticias). `sanciones`: antecedentes en la Procuraduría; null si no se consultó.
 */
export interface Verificacion {
  fuente: string;
  contratos: number;
  matricula: string | null;
  corte: string | null;
  sanciones?: number | null;
}

export interface Proveedor {
  id: number;
  nit: string;
  razonSocial: string;
  fechaCreacion: string;
  ciiu: string;
  contratosPrevios: number;
  inscritoEn: string;
  /** Null si se inscribió a tiempo: no tiene límite propio. */
  montoMaximo: number | null;
  asignado: number;
  estado: 'aprobado' | 'revision' | 'rechazado';
  /** Null si ninguna fuente respondió. */
  verificacion: Verificacion | null;
}

export interface Politica {
  fechaCorte: string;
  maximoTardio: number;
}

export interface Alerta {
  id: number;
  tipo: string;
  proveedorId: number | null;
  asignacionId: number | null;
  facturaId: number | null;
  sobre: string;
  evidencia: string;
  estado: 'abierta' | 'liberada' | 'confirmada';
  justificacion: string | null;
  creadaEn: string;
  /** Por qué la decidió el supervisor; null si sigue abierta o se cerró en cascada. */
  motivo?: string | null;
}

/** Calibración humana de una regla: precisión = confirmadas / (confirmadas + descartadas). */
export interface PrecisionRegla {
  tipo: string;
  confirmadas: number;
  descartadas: number;
  abiertas: number;
  precision: number | null;
  motivos: Record<string, number>;
}

export interface Factura {
  id: number;
  asignacionId: number;
  numero: string;
  fecha: string;
  cantidad: number;
  total: number;
  estado: 'registrada' | 'bloqueada' | 'rechazada' | 'pagada';
  nivel: 'rojo' | 'amarillo' | 'verde';
  regla: string | null;
  faltante: number;
  recibida: number;
  /** Null en las facturas anteriores a esta verificación. */
  dian: 'valida' | 'no_existe' | 'anulada' | 'sin_respuesta' | null;
  /** Respondió la simulación y no la DIAN. */
  dianSimulada: boolean;
  secop: 'sin_cobros' | 'cobrada' | 'sin_consultar' | null;
  pendientes: { motivo: string; responsable: string; dias: number }[];
}

/** Solo le falta la llamada: con el recibido completo y sin alertas. */
export const porLlamar = (f: Factura): boolean =>
  f.estado === 'registrada' && f.pendientes.length === 1 && f.pendientes[0].motivo === 'Falta llamar a los beneficiarios';

/** `respuesta` es null mientras no contesten. */
export interface Llamada {
  id: number;
  facturaId: number;
  simulada: boolean;
  respuesta: 'si' | 'no' | 'incompleto' | 'no_sabe' | 'no_contesta' | null;
  /** Código de la familia en la lista; null en las anteriores a la verificación por cantidad. */
  familia?: string | null;
  pregunta?: string;
  /** Lo esperado llega null mientras no contesten. */
  cantidadEsperada?: number | null;
  cantidadReportada?: number | null;
  atributoTipo?: string | null;
  atributoEsperado?: string | null;
  atributoReportado?: string | null;
  veredicto?: 'confirmado' | 'entrega_incompleta' | 'atributo_distinto' | 'no_recibio' | null;
  /** Familias con el mismo teléfono de contacto (comparado por HMAC). */
  familiasMismoTelefono?: number;
  /** Quien contestó quiere que le hable una persona. */
  pidioPersona?: boolean;
}

/** Proveedores, alertas y facturas: lo que comparten las pantallas de control previo. */
@Injectable({ providedIn: 'root' })
export class Gasto {
  private readonly api = inject(Api);

  readonly proveedores = signal<Proveedor[]>([]);
  readonly politica = signal<Politica | null>(null);
  readonly alertas = signal<Alerta[]>([]);
  readonly precision = signal<PrecisionRegla[]>([]);
  readonly facturas = signal<Factura[]>([]);
  readonly llamadas = signal<Llamada[]>([]);

  async cargarProveedores(): Promise<void> {
    this.proveedores.set(await this.api.get<Proveedor[]>('/proveedores'));
  }

  async cargarPolitica(): Promise<void> {
    this.politica.set(await this.api.get<Politica>('/proveedores/politica'));
  }

  async cargarAlertas(): Promise<void> {
    this.alertas.set(await this.api.get<Alerta[]>('/alertas'));
  }

  async cargarPrecision(): Promise<void> {
    this.precision.set(await this.api.get<PrecisionRegla[]>('/alertas/precision'));
  }

  async cargarFacturas(): Promise<void> {
    this.facturas.set(await this.api.get<Factura[]>('/facturas'));
  }

  async cargarLlamadas(): Promise<void> {
    this.llamadas.set(await this.api.get<Llamada[]>('/llamadas'));
  }

  /** El expediente de una alerta para la Contraloría: `json` para descargar, `md` para imprimir. */
  expediente(alertaId: number, formato: 'json' | 'md'): Promise<string> {
    return this.api.textoConRol(`/alertas/${alertaId}/expediente.${formato}`);
  }

  enviar<T>(ruta: string, cuerpo: unknown = {}): Promise<T> {
    return this.api.post<T>(ruta, cuerpo);
  }
}
