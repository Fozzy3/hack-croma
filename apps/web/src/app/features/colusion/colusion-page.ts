import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal, viewChild } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { Api, apiError } from '../../core/api';
import { datosReales } from '../../core/sesion';
import { Comparacion, EJEMPLO, NIVELES } from './colusion';
import { ColusionResultado } from './colusion-resultado';
import { CotizacionesEditor } from './cotizaciones-editor';
import { RedProveedores } from './red-proveedores';
import { enVivo } from '../../core/vivo';

type Pestana = 'comparar' | 'red';

/**
 * Compara de 2 a 20 cotizaciones de una misma compra. Cada comparación se guarda y se sella en la
 * auditoría, así que sobrevive a una recarga. Al asignar un contrato con cotizaciones (en /cupo),
 * un resultado en rojo lo retiene en revisión.
 *
 * La pestaña «Red» muestra la red de proveedores de un NIT (`/colusion?tab=red&nit=…`, el enlace de /proveedores).
 */
@Component({
  selector: 'app-colusion-page',
  imports: [ColusionResultado, CotizacionesEditor, DatePipe, RedProveedores, RouterLink],
  templateUrl: './colusion-page.html',
  styles: `
    .pestanas { display: flex; gap: .25rem; margin: 0 0 1rem; border-bottom: 1px solid var(--line); }
    .pestanas button { border: 0; border-bottom: 2px solid transparent; margin-bottom: -1px; min-height: 2.5rem; padding: 0 1rem; }
    .pestanas button[aria-selected=true] { border-bottom-color: var(--ink); font-weight: 600; }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ColusionPage implements OnInit {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly editor = viewChild(CotizacionesEditor);

  /** De la URL (`?tab=red&nit=…`). */
  readonly tab = input<string | undefined>();
  readonly nit = input<string | undefined>();
  readonly pestana = signal<Pestana>('comparar');

  readonly niveles = NIVELES;
  /** El ejemplo usa empresas ficticias: con datos reales no se ofrece. */
  readonly datosReales = datosReales;
  readonly resultado = signal<Comparacion | null>(null);
  readonly guardadas = signal<Comparacion[]>([]);
  readonly abierta = signal<number | null>(null);
  readonly enviando = signal(false);
  readonly error = signal('');
  readonly errorCarga = signal('');

  /** En vivo: cuando la API avisa un cambio en estas áreas, se vuelve a pedir en silencio. */
  private readonly enVivo = enVivo(['proveedores'], () => this.cargar());

  ngOnInit(): void {
    this.pestana.set(this.tab() === 'red' ? 'red' : 'comparar');
    void this.cargar();
  }

  cambiar(pestana: Pestana): void {
    this.pestana.set(pestana);
    void this.router.navigate([], { queryParams: { tab: pestana === 'red' ? 'red' : null }, queryParamsHandling: 'merge', replaceUrl: true });
  }

  async cargar(): Promise<void> {
    try {
      this.guardadas.set(await this.api.get<Comparacion[]>('/analisis/colusion'));
      this.errorCarga.set('');
    } catch (err) {
      this.errorCarga.set(`No se pudieron leer las comparaciones guardadas: ${apiError(err)}.`);
    }
  }

  ejemplo(): void {
    this.editor()?.cargar(EJEMPLO);
    this.resultado.set(null);
    this.error.set('');
  }

  limpiar(): void {
    this.editor()?.limpiar();
    this.resultado.set(null);
    this.error.set('');
  }

  async comparar(evento: Event): Promise<void> {
    evento.preventDefault();
    this.error.set('');
    this.resultado.set(null);
    const editor = this.editor();
    if (!editor) {
      return;
    }
    const armado = await editor.armar();
    if ('error' in armado) {
      this.error.set(`${armado.error}.`);
      return;
    }
    this.enviando.set(true);
    try {
      this.resultado.set(await this.api.post<Comparacion>('/analisis/colusion', armado.cotizaciones));
      await this.cargar();
    } catch (err) {
      this.error.set(`No se comparó: ${apiError(err)}.`);
    } finally {
      this.enviando.set(false);
    }
  }

  alternar(id: number | undefined): void {
    this.abierta.update((actual) => (actual === id ? null : id ?? null));
  }
}
