import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Api, apiError } from '../../core/api';
import { Comparacion, EJEMPLO, NIVELES } from './colusion';
import { ColusionResultado } from './colusion-resultado';
import { CotizacionesEditor } from './cotizaciones-editor';

/**
 * Compara de 2 a 20 cotizaciones de una misma compra. Cada comparación se guarda y se sella en la
 * auditoría, así que sobrevive a una recarga. Al asignar un contrato con cotizaciones (en /cupo),
 * un resultado en rojo lo retiene en revisión.
 */
@Component({
  selector: 'app-colusion-page',
  imports: [ColusionResultado, CotizacionesEditor, DatePipe, RouterLink],
  templateUrl: './colusion-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ColusionPage implements OnInit {
  private readonly api = inject(Api);
  private readonly editor = viewChild.required(CotizacionesEditor);

  readonly niveles = NIVELES;
  readonly resultado = signal<Comparacion | null>(null);
  readonly guardadas = signal<Comparacion[]>([]);
  readonly abierta = signal<number | null>(null);
  readonly enviando = signal(false);
  readonly error = signal('');
  readonly errorCarga = signal('');

  ngOnInit(): void {
    void this.cargar();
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
    this.editor().cargar(EJEMPLO);
    this.resultado.set(null);
    this.error.set('');
  }

  limpiar(): void {
    this.editor().limpiar();
    this.resultado.set(null);
    this.error.set('');
  }

  async comparar(evento: Event): Promise<void> {
    evento.preventDefault();
    this.error.set('');
    this.resultado.set(null);
    const armado = await this.editor().armar();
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
