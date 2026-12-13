import { DestroyRef, Injectable, inject, signal } from '@angular/core';

import { API_BASE } from './api';
import { Area, espera, leToca, leer, urlVivo } from './vivo-reglas';

export type { Area } from './vivo-reglas';

/** apagado: aún no arrancó (o la página es pública). pausado: la pestaña está oculta. */
export type EstadoVivo = 'apagado' | 'en-vivo' | 'reconectando' | 'pausado';

/** Sin un mensaje en este tiempo (el servidor manda un ping cada 25 s) la conexión se da por muerta. */
const SILENCIO_MAXIMO = 65_000;
/** Junta los avisos que llegan seguidos antes de volver a pedir. */
const JUNTAR_MS = 250;

interface Oyente {
  areas: readonly Area[] | '*';
  refrescar: () => unknown;
  reloj?: ReturnType<typeof setTimeout>;
  corriendo: boolean;
  otraVez: boolean;
}

/**
 * Una sola conexión a `/vivo` para toda la app. La API avisa qué área cambió (nunca datos) y cada pantalla montada
 * vuelve a pedir en silencio solo lo que muestra: sin spinners ni avisos, sin perder el scroll ni lo que se escribe.
 *
 * Reconecta con espera exponencial y azar. Con la pestaña oculta cierra la conexión; al volver reconecta y refresca
 * una vez, porque pudo perderse algún aviso. Lo mismo tras cualquier reconexión.
 */
@Injectable({ providedIn: 'root' })
export class Vivo {
  readonly estado = signal<EstadoVivo>('apagado');

  private readonly oyentes = new Set<Oyente>();
  private socket: WebSocket | null = null;
  private intento = 0;
  private reintento?: ReturnType<typeof setTimeout>;
  private vigia?: ReturnType<typeof setTimeout>;
  private conectadoAntes = false;
  private iniciado = false;

  /** Se llama una vez, con la sesión ya abierta (el handshake pasa por el login como cualquier petición). */
  iniciar(): void {
    if (this.iniciado || typeof WebSocket === 'undefined') return;
    this.iniciado = true;
    document.addEventListener('visibilitychange', () => (document.hidden ? this.pausar() : this.conectar()));
    if (!document.hidden) this.conectar();
    else this.estado.set('pausado');
  }

  /** `refrescar` corre cuando cambia alguna de `areas`. Se da de baja sola al destruir la pantalla. */
  escuchar(areas: readonly Area[] | '*', refrescar: () => unknown, destruir: DestroyRef): void {
    const oyente: Oyente = { areas, refrescar, corriendo: false, otraVez: false };
    this.oyentes.add(oyente);
    destruir.onDestroy(() => {
      clearTimeout(oyente.reloj);
      this.oyentes.delete(oyente);
    });
  }

  private conectar(): void {
    if (this.socket || document.hidden) return;
    clearTimeout(this.reintento);
    let ws: WebSocket;
    try {
      ws = new WebSocket(urlVivo(API_BASE));
    } catch {
      this.programar();
      return;
    }
    this.socket = ws;
    ws.onopen = () => {
      this.intento = 0;
      this.estado.set('en-vivo');
      this.vigilar();
      // Si ya había estado conectada, pudo perderse algo mientras tanto: una vuelta para todos.
      if (this.conectadoAntes) this.oyentes.forEach((o) => this.agendar(o));
      this.conectadoAntes = true;
    };
    ws.onmessage = (m) => {
      this.vigilar();
      const aviso = leer(m.data);
      if (aviso?.tipo === 'cambio') {
        this.oyentes.forEach((o) => leToca(o.areas, aviso.area) && this.agendar(o));
      }
    };
    ws.onclose = () => {
      if (this.socket !== ws) return;
      this.socket = null;
      clearTimeout(this.vigia);
      if (!document.hidden) this.programar();
    };
    ws.onerror = () => ws.close();
  }

  private pausar(): void {
    clearTimeout(this.reintento);
    clearTimeout(this.vigia);
    const ws = this.socket;
    this.socket = null;
    ws?.close(1000, 'pestaña oculta');
    this.estado.set('pausado');
    // Al volver hay que refrescar aunque la conexión no se hubiera caído.
    this.conectadoAntes = this.conectadoAntes || ws !== null;
  }

  private programar(): void {
    this.estado.set('reconectando');
    clearTimeout(this.reintento);
    this.reintento = setTimeout(() => this.conectar(), espera(this.intento++));
  }

  private vigilar(): void {
    clearTimeout(this.vigia);
    this.vigia = setTimeout(() => this.socket?.close(), SILENCIO_MAXIMO);
  }

  /** Junta los avisos seguidos y nunca corre dos veces a la vez el mismo refresco. */
  private agendar(o: Oyente): void {
    if (o.corriendo) {
      o.otraVez = true;
      return;
    }
    clearTimeout(o.reloj);
    o.reloj = setTimeout(async () => {
      o.corriendo = true;
      try {
        await o.refrescar();
      } catch {
        // En silencio: la pantalla ya muestra lo último que tuvo, y el próximo aviso vuelve a intentar.
      } finally {
        o.corriendo = false;
        if (o.otraVez) {
          o.otraVez = false;
          this.agendar(o);
        }
      }
    }, JUNTAR_MS);
  }
}

/**
 * Para usar como campo de una pantalla (contexto de inyección):
 *   `private readonly enVivo = enVivo(['cupo', 'alertas'], () => this.cargar());`
 */
export function enVivo(areas: readonly Area[] | '*', refrescar: () => unknown): void {
  inject(Vivo).escuchar(areas, refrescar, inject(DestroyRef));
}
