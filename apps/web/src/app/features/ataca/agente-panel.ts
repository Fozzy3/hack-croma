import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { Api, apiError, rol } from '../../core/api';
import { pesos } from '../../core/pesos';
import { CLASES, Corrida, Fila, Propuesta, Tablero, Vivo, duracion, reglas, tipo } from './agente';

const RAFAGA = 50;
const CADA_MS = 700;
/** Cuántos intentos de la ráfaga se ven a la vez: los más nuevos arriba. */
const VISIBLES = 60;

/**
 * El agente atacante: cada noche (y con el botón, en vivo) genera cientos de fraudes distintos y los corre contra las
 * reglas de verdad en simulacros que se borran. Lo que pasa no se esconde: va a la cola para que el supervisor decida la
 * regla que lo cerraría.
 */
@Component({
  selector: 'app-agente-panel',
  imports: [FormsModule],
  templateUrl: './agente-panel.html',
  styleUrl: './agente-panel.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AgentePanel implements OnInit {
  private readonly api = inject(Api);
  private readonly destruido = signal(false);

  readonly pesos = pesos;
  readonly tipo = tipo;
  readonly clases = CLASES;
  readonly duracion = duracion;
  readonly rol = rol;
  readonly rafaga = RAFAGA;

  readonly tablero = signal<Tablero | null>(null);
  readonly propuestas = signal<Propuesta[]>([]);
  readonly vivo = signal<Corrida | null>(null);
  readonly feed = signal<Fila[]>([]);
  readonly error = signal('');
  readonly lanzando = signal(false);
  readonly motivos = signal<Record<number, string>>({});
  readonly resolviendo = signal<number | null>(null);

  /** Lo que se muestra en el marcador: la ráfaga en curso o la última corrida terminada. */
  readonly marcador = computed(() => this.vivo() ?? this.tablero()?.ultima ?? null);
  readonly reglas = computed(() => reglas(this.marcador()?.porRegla ?? {}));
  readonly tipos = computed(() =>
    Object.entries(this.marcador()?.porTipo ?? {})
      .map(([t, c]) => ({ tipo: t, frenados: (c.frenados ?? 0) + (c.retenidos ?? 0), pasaron: c.pasaron ?? 0 }))
      .sort((a, b) => b.pasaron - a.pasaron || b.frenados - a.frenados),
  );
  readonly corriendo = computed(() => this.vivo()?.estado === 'corriendo' || this.lanzando());
  readonly progreso = computed(() => {
    const v = this.vivo();
    return v ? Math.round((v.procesados * 100) / v.n) : 0;
  });

  constructor() {
    inject(DestroyRef).onDestroy(() => this.destruido.set(true));
  }

  ngOnInit(): void {
    void this.cargar();
  }

  async cargar(): Promise<void> {
    try {
      const [t, p] = await Promise.all([
        this.api.get<Tablero>('/demo/redteam'),
        this.api.get<Propuesta[]>('/demo/redteam/propuestas', { estado: 'pendiente' }),
      ]);
      this.tablero.set(t);
      this.propuestas.set(p);
      this.error.set('');
      if (t.enCurso && !this.vivo()) {
        void this.seguir(t.enCurso);
      }
    } catch (err) {
      this.error.set(`No se pudo leer el agente atacante: ${apiError(err)}.`);
    }
  }

  async lanzar(): Promise<void> {
    this.lanzando.set(true);
    this.error.set('');
    try {
      const c = await this.api.post<Corrida>(`/demo/redteam?n=${RAFAGA}`, {});
      this.feed.set([]);
      this.vivo.set(c);
      await this.seguir(c.id);
    } catch (err) {
      this.error.set(`No se pudo lanzar la ráfaga: ${apiError(err)}.`);
    } finally {
      this.lanzando.set(false);
    }
  }

  /** Consulta la corrida hasta que termina; cada vuelta trae solo los intentos nuevos. */
  private async seguir(id: number): Promise<void> {
    let visto = 0;
    while (!this.destruido()) {
      let v: Vivo;
      try {
        v = await this.api.get<Vivo>(`/demo/redteam/${id}`, { desde: visto });
      } catch (err) {
        this.vivo.set(null);   // si no, el botón se queda en «Atacando…»
        this.error.set(`Se cortó la ráfaga: ${apiError(err)}.`);
        return;
      }
      visto += v.intentos.length;
      this.vivo.set(v.corrida);
      if (v.intentos.length) {
        this.feed.update((f) => [...[...v.intentos].reverse(), ...f].slice(0, VISIBLES));
      }
      if (v.corrida.estado !== 'corriendo') {
        await this.cargar();
        return;
      }
      await new Promise((listo) => setTimeout(listo, CADA_MS));
    }
  }

  motivo(id: number, texto: string): void {
    this.motivos.update((m) => ({ ...m, [id]: texto }));
  }

  async resolver(p: Propuesta, aceptar: boolean): Promise<void> {
    this.resolviendo.set(p.id);
    try {
      await this.api.post(`/demo/redteam/propuestas/${p.id}/${aceptar ? 'aceptar' : 'descartar'}`, {
        motivo: this.motivos()[p.id] ?? null,
      });
      this.propuestas.update((todas) => todas.filter((x) => x.id !== p.id));
      this.tablero.update((t) => (t ? { ...t, pendientes: Math.max(0, t.pendientes - 1) } : t));
    } catch (err) {
      this.error.set(`No se pudo resolver la propuesta: ${apiError(err)}.`);
    } finally {
      this.resolviendo.set(null);
    }
  }

  parametros(p: Propuesta): string {
    const { traza, ...resto } = p.parametros;
    void traza;
    return JSON.stringify(resto, null, 2);
  }

  traza(p: Propuesta): string[] {
    return Array.isArray(p.parametros['traza']) ? (p.parametros['traza'] as string[]) : [];
  }

  fecha(iso: string): string {
    return new Date(iso).toLocaleString('es-CO', { dateStyle: 'short', timeStyle: 'short' });
  }
}
