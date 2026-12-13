import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';

import { Api, apiError } from '../../core/api';
import { pesos } from '../../core/pesos';
import { Pestana, Pestanas } from '../../shared/pestanas';
import { AgentePanel } from './agente-panel';
import { Ataque, Resultado, TIPOS, marcador } from './ataca';

interface Estado {
  corriendo: boolean;
  /** Cuántos pasos de la traza ya se muestran: se revelan de a uno para que el jurado los lea. */
  visibles: number;
  resultado?: Resultado;
  error?: string;
}

const PAUSA_MS = 650;

/**
 * «Ataca el sistema». Cada botón le pide al back que intente el fraude de verdad: los mismos servicios y reglas de la
 * plataforma, en un simulacro que se borra al terminar. La página solo muestra la traza que vuelve; no inventa nada.
 */
@Component({
  selector: 'app-ataca-page',
  imports: [AgentePanel, Pestanas],
  templateUrl: './ataca-page.html',
  styleUrl: './ataca-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AtacaPage implements OnInit {
  readonly vista = signal('cinco');
  readonly pestanas: Pestana[] = [
    { id: 'cinco', nombre: 'Cinco fraudes' },
    { id: 'agente', nombre: 'Agente atacante' },
  ];
  private readonly api = inject(Api);
  private readonly quieto = matchMedia('(prefers-reduced-motion: reduce)').matches;

  readonly tipos = TIPOS;
  readonly pesos = pesos;
  readonly ataques = signal<Ataque[]>([]);
  readonly estados = signal<Record<number, Estado>>({});
  readonly errorCarga = signal('');
  readonly enSerie = signal(false);

  readonly ocupado = computed(() => this.enSerie() || Object.values(this.estados()).some((e) => e.corriendo));
  readonly marcador = computed(() =>
    marcador(Object.values(this.estados()).flatMap((e) => (e.resultado && !e.corriendo ? [e.resultado] : []))),
  );

  ngOnInit(): void {
    void this.cargar();
  }

  async cargar(): Promise<void> {
    try {
      this.ataques.set(await this.api.get<Ataque[]>('/demo/ataques'));
      this.errorCarga.set('');
    } catch (err) {
      this.errorCarga.set(`No se pudieron leer los ataques: ${apiError(err)}.`);
    }
  }

  estado(numero: number): Estado {
    return this.estados()[numero] ?? { corriendo: false, visibles: 0 };
  }

  async intentar(numero: number): Promise<void> {
    this.poner(numero, { corriendo: true, visibles: 0 });
    document.getElementById(`ataque-${numero}`)?.scrollIntoView({ behavior: this.quieto ? 'auto' : 'smooth', block: 'start' });
    try {
      const r = await this.api.post<Resultado>(`/demo/ataques/${numero}`, {});
      for (let i = 1; i <= r.pasos.length; i++) {
        this.poner(numero, { corriendo: true, visibles: i, resultado: r });
        await this.pausa();
      }
      this.poner(numero, { corriendo: false, visibles: r.pasos.length, resultado: r });
    } catch (err) {
      this.poner(numero, { corriendo: false, visibles: 0, error: `No se pudo correr el ataque: ${apiError(err)}.` });
    }
  }

  /** Para el pitch: uno detrás de otro, y al final el marcador. */
  async correrTodos(): Promise<void> {
    this.enSerie.set(true);
    this.estados.set({});
    try {
      for (const a of this.ataques()) {
        await this.intentar(a.numero);
      }
    } finally {
      this.enSerie.set(false);
    }
  }

  corto(hash: string): string {
    return `${hash.slice(0, 10)}…${hash.slice(-6)}`;
  }

  private poner(numero: number, estado: Estado): void {
    this.estados.update((todos) => ({ ...todos, [numero]: estado }));
  }

  private pausa(): Promise<void> {
    return new Promise((listo) => setTimeout(listo, this.quieto ? 0 : PAUSA_MS));
  }
}
