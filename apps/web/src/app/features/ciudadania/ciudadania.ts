import { Injectable, effect, inject, signal } from '@angular/core';

import { Api, CLAVE_CIUDADANO, apiError } from '../../core/api';
import { Estado, INICIO, Ruta, avanzar, casoAbierto, guion } from '../../core/rutas';
import type { VozDispositivo } from '../llamada/voz-dispositivo';

export interface RutaInfo {
  codigo: Ruta;
  nombre: string;
  para: string;
  requisitos: string[];
  plazo: string;
  donde: string;
  fuentes: { nombre: string; url: string }[];
}

export interface Contacto {
  nombre: string;
  telefono: string | null;
  cuando: string;
}

export interface Orientacion {
  consejo: { ruta: Ruta; porque: string };
  rutas: RutaInfo[];
  personas: Contacto[];
  aviso: string;
}

export interface Caso {
  numero: string;
  ruta: Ruta;
  estado: 'borrador' | 'autorizado' | 'presentado' | 'respondido' | 'cerrado';
  urgente: boolean;
  ayudaId: number | null;
  entidad: string;
  municipio: string;
  hechos: string;
  pide: string;
  documento: string;
  huella: string | null;
  creadoEn: string;
  presentadoEl: string | null;
  presentadoEn: string | null;
  radicado: string | null;
  limite: string | null;
  vencido: boolean;
  eventos: { que: string; cuando: string }[];
}

export interface Ayuda {
  id: number;
  item: string;
  unidad: string;
  municipio: string;
  entidad: string;
  etapa: 'contratada' | 'facturada' | 'recibida' | 'pagada';
  respuesta: string | null;
}

export interface Cuenta {
  ayudas: Ayuda[];
  novedades: { ticket: string; tipo: string; texto: string; creadaEn: string }[];
  casos: Caso[];
}

/** De qué entrega se habla. El pase es de un solo uso y viene de la llamada; la ayuda, de la página. */
export interface Entrega {
  factura?: number;
  pase?: string;
  ayudaId?: number;
  hechos: string;
  entidad?: string;
  municipio?: string;
  vencida?: boolean;
}

/** Lo que se suele pedir en cada ruta. La persona lo cambia antes de abrir el caso. */
export const PIDE: Record<Ruta, string> = {
  peticion: 'Que me digan por escrito por qué no llegó completa la ayuda y en qué fecha y lugar me la entregan.',
  veeduria: 'Copia del contrato, la factura y la lista de entregas de esta ayuda.',
  tutela: 'Que se ordene a la entidad proteger mi derecho y responder sobre la ayuda que me corresponde.',
};

const EN_CURSO = 'kupo-ruta-en-curso';

/**
 * La ruta que se está eligiendo y la identidad de la persona. La voz de la llamada y la pantalla mueven el mismo estado;
 * si la llamada se corta o se recarga la página, se retoma donde iba.
 */
@Injectable({ providedIn: 'root' })
export class Ciudadania {
  private readonly api = inject(Api);

  readonly entrega = signal<Entrega | null>(null);
  readonly estado = signal<Estado>(INICIO);
  readonly pide = signal('');
  readonly caso = signal<Caso | null>(null);
  readonly error = signal('');
  readonly ocupado = signal(false);
  private voz: VozDispositivo | null = null;
  private abriendo: Promise<void> | null = null;

  constructor() {
    try {
      const guardado = JSON.parse(sessionStorage.getItem(EN_CURSO) ?? 'null') as { entrega: Entrega; estado: Estado } | null;
      if (guardado) {
        this.entrega.set(guardado.entrega);
        this.estado.set(guardado.estado);
      }
    } catch {
      sessionStorage.removeItem(EN_CURSO);
    }
    effect(() => {
      const entrega = this.entrega();
      const estado = this.estado();
      if (entrega && !this.caso()) sessionStorage.setItem(EN_CURSO, JSON.stringify({ entrega, estado }));
      else sessionStorage.removeItem(EN_CURSO);
    });
  }

  iniciar(entrega: Entrega, estado: Partial<Estado> = {}): void {
    this.caso.set(null);
    this.error.set('');
    this.pide.set('');
    this.entrega.set(entrega);
    this.estado.set({ ...INICIO, ...estado });
  }

  /** Con un botón: la voz se calla y sigue desde ahí. */
  tocar(cambio: Partial<Estado>): void {
    this.error.set('');
    this.estado.update((e) => ({ ...e, fallos: 0, silencio: false, ...cambio }));
    this.voz?.callar();
    if (cambio.paso === 'persona') void this.pedirPersona();
  }

  async conversar(voz: VozDispositivo): Promise<void> {
    this.voz = voz;
    while (voz.viva) {
      const e = this.estado();
      await voz.decir(guion(e));
      if (!voz.viva) break;
      if (this.estado() !== e) continue;
      if (e.paso === 'abrir') {
        await this.abrir();
        const caso = this.caso();
        await voz.decir(caso ? casoAbierto(caso.numero) : 'No pude abrir el caso. Inténtelo de nuevo en la pantalla.');
        break;
      }
      if (e.paso === 'persona' || e.paso === 'pausa' || e.paso === 'fin') break;
      const frase = await voz.escuchar();
      if (!voz.viva) break;
      if (this.estado() !== e) continue;
      const sigue = avanzar(e, frase);
      this.estado.set(sigue);
      if (sigue.paso === 'persona') void this.pedirPersona();
    }
    this.voz = null;
  }

  /** Para el supervisor. Los teléfonos se muestran igual: si esto falla, la persona no se queda sin a quién llamar. */
  private async pedirPersona(): Promise<void> {
    const pase = this.entrega()?.pase;
    if (!pase) return;
    await this.api.post('/ciudadania/persona', { pase }).catch((err) => this.error.set(`No quedó anotado para el supervisor: ${apiError(err)}.`));
  }

  /** Una sola vez aunque lo pidan la voz y el botón a la vez. */
  abrir(): Promise<void> {
    this.abriendo ??= this.crear().finally(() => (this.abriendo = null));
    return this.abriendo;
  }

  private async crear(): Promise<void> {
    const entrega = this.entrega();
    const { ruta, urgente } = this.estado();
    if (!entrega || !ruta || this.caso()) return;
    this.ocupado.set(true);
    this.error.set('');
    try {
      let ayudaId = entrega.ayudaId;
      if (entrega.pase) {
        const e = await this.api.post<{ clave: string | null; ayudaId: number }>('/ciudadania/entrar', { pase: entrega.pase });
        if (e.clave) localStorage.setItem(CLAVE_CIUDADANO, e.clave);
        ayudaId = e.ayudaId;
        this.entrega.set({ ...entrega, pase: undefined, ayudaId });   // el pase ya se gastó: si lo que sigue falla, se reintenta sin él
      }
      this.caso.set(await this.api.post<Caso>('/ciudadania/casos', {
        ruta, urgente, ayudaId: ayudaId ?? null, entidad: entrega.entidad ?? null, municipio: entrega.municipio ?? null,
        hechos: entrega.hechos, pide: this.pide() || PIDE[ruta], consentimiento: true,
      }));
    } catch (err) {
      this.error.set(`No se abrió el caso: ${apiError(err)}.`);
      this.estado.update((e) => ({ ...e, paso: 'consentir' }));
    } finally {
      this.ocupado.set(false);
    }
  }
}
