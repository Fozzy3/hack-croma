import { Injectable, inject, signal } from '@angular/core';

import { Api, apiError, rol } from '../../core/api';
import { Bloque, bloques } from './markdown';

export type Canal = 'web' | 'voz';
export type Motivo = 'fuera_de_alcance' | 'datos_sensibles' | 'instrucciones' | 'vacio';

/** `POST /asistente` (docs/asistente.md). */
export interface RespuestaAsistente {
  conversacion: string;
  respuesta: string;
  bloqueado: boolean;
  motivo: Motivo | null;
  guardia?: { fuente: string; ms: number };
}

/** `GET /asistente/config`. */
export interface ConfigAsistente {
  ia: boolean;
  voz: { elevenlabs: boolean; agente: string | null };
}

export interface Mensaje {
  id: number;
  quien: 'persona' | 'asistente';
  texto: string;
  bloques: Bloque[];
  /** Llegó por el modo voz. */
  voz: boolean;
  bloqueado: boolean;
  motivo: Motivo | null;
}

/** El motivo del guardrail, dicho para la persona. */
export const MOTIVOS: Record<Motivo, string> = {
  fuera_de_alcance: 'Solo respondo sobre el gasto de la emergencia: cupo, rubros, proveedores, facturas, alertas y auditoría.',
  datos_sensibles: 'La pregunta traía datos personales, como un documento o una tarjeta, y no los proceso.',
  instrucciones: 'La pregunta intentaba cambiar las reglas del asistente.',
  vacio: 'No llegó ninguna pregunta.',
};

const CLAVE_ID = 'asistente.conversacion';
const CLAVE_MENSAJES = 'asistente.mensajes';
/** Lo que se guarda en la pestaña para no perder el hilo al recargar. */
const GUARDADOS = 40;

/** El chat del asistente: una sola conversación por pestaña, la comparten el texto y la voz. */
@Injectable({ providedIn: 'root' })
export class AsistenteService {
  private readonly api = inject(Api);

  readonly mensajes = signal<Mensaje[]>(leer());
  readonly escribiendo = signal(false);
  readonly error = signal('');
  readonly config = signal<ConfigAsistente | null>(null);
  readonly errorConfig = signal('');

  private conversacion: string | null = sessionStorage.getItem(CLAVE_ID);
  private pedidoConfig: Promise<ConfigAsistente | null> | null = null;

  /** Se pide una vez; si falla, se reintenta la siguiente vez que se abra el panel. */
  cargarConfig(): Promise<ConfigAsistente | null> {
    this.pedidoConfig ??= this.api.get<ConfigAsistente>('/asistente/config').then(
      (c) => {
        this.config.set(c);
        this.errorConfig.set('');
        return c;
      },
      (err) => {
        this.errorConfig.set(falla(err));
        this.pedidoConfig = null;
        return null;
      },
    );
    return this.pedidoConfig;
  }

  /** Pregunta sin tocar el chat: la usa la herramienta de ElevenLabs. */
  async consultar(texto: string, canal: Canal): Promise<RespuestaAsistente> {
    const r = await this.api.post<RespuestaAsistente>('/asistente', {
      conversacion: this.conversacion,
      texto,
      canal,
      rol: rol(),
    });
    this.conversacion = r.conversacion;
    sessionStorage.setItem(CLAVE_ID, r.conversacion);
    return r;
  }

  /** Pregunta y deja la pregunta y la respuesta en el chat. Null si falló (el motivo queda en `error`). */
  async preguntar(texto: string, canal: Canal): Promise<RespuestaAsistente | null> {
    this.error.set('');
    this.agregar('persona', texto, canal === 'voz');
    this.escribiendo.set(true);
    try {
      const r = await this.consultar(texto, canal);
      this.agregar('asistente', r.respuesta, canal === 'voz', r.bloqueado, r.motivo);
      return r;
    } catch (err) {
      this.error.set(falla(err));
      return null;
    } finally {
      this.escribiendo.set(false);
    }
  }

  /** Audio grabado a texto, con Whisper en la API. */
  async transcribir(audio: Blob): Promise<string> {
    const { texto } = await this.api.post<{ texto: string }>('/asistente/voz/texto', audio);
    return texto.trim();
  }

  agregar(quien: Mensaje['quien'], texto: string, voz: boolean, bloqueado = false, motivo: Motivo | null = null): void {
    const mensajes = this.mensajes();
    const id = (mensajes.at(-1)?.id ?? 0) + 1;
    this.mensajes.set([...mensajes, { id, quien, texto, bloques: bloques(texto), voz, bloqueado, motivo }]);
    sessionStorage.setItem(CLAVE_MENSAJES, JSON.stringify(this.mensajes().slice(-GUARDADOS)));
  }

  /** Conversación nueva: el asistente olvida el hilo anterior. */
  nueva(): void {
    this.conversacion = null;
    this.mensajes.set([]);
    this.error.set('');
    sessionStorage.removeItem(CLAVE_ID);
    sessionStorage.removeItem(CLAVE_MENSAJES);
  }
}

/** Sin la key de la IA la API responde 503 `servicio_no_disponible`. */
export function falla(err: unknown): string {
  const e = err as { error?: { codigo?: string } };
  return e?.error?.codigo === 'servicio_no_disponible' ? 'el asistente no está disponible ahora' : apiError(err);
}

function leer(): Mensaje[] {
  try {
    const guardados = JSON.parse(sessionStorage.getItem(CLAVE_MENSAJES) ?? '[]') as Mensaje[];
    return Array.isArray(guardados) ? guardados.map((m) => ({ ...m, bloques: bloques(String(m.texto)) })) : [];
  } catch {
    return [];
  }
}
