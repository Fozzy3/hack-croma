import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';

import { Api } from '../core/api';
import { Vivo, enVivo } from '../core/vivo';

interface Entrante {
  id: number;
  item: string;
  municipio: string;
}

/**
 * Avisa en cualquier pantalla cuando suena una llamada al beneficiario, para no tener que dejar
 * abierto el celular de la demo antes. El toque en «Contestar aquí» es además el gesto que el
 * navegador pide para el audio y el micrófono.
 */
@Component({
  selector: 'app-timbre',
  template: `
    @if (llamada(); as l) {
      <aside class="timbre" data-tour="aviso-llamada" role="alert" aria-live="assertive">
        <span class="timbre__icono" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M22 16.9v3a2 2 0 0 1-2.2 2 19.8 19.8 0 0 1-8.6-3.1 19.5 19.5 0 0 1-6-6A19.8 19.8 0 0 1 2.1 4.2 2 2 0 0 1 4.1 2h3a2 2 0 0 1 2 1.7c.1.9.4 1.9.7 2.8a2 2 0 0 1-.5 2.1L8 9.8a16 16 0 0 0 6 6l1.3-1.3a2 2 0 0 1 2.1-.4c.9.3 1.8.6 2.8.7a2 2 0 0 1 1.7 2Z"/></svg>
        </span>
        <div class="timbre__texto">
          <p class="timbre__titulo">Llamada al beneficiario</p>
          <p class="timbre__detalle">¿Recibió {{ l.item }} en {{ l.municipio }}? · también en {{ enlace }}</p>
        </div>
        <button type="button" class="timbre__contestar" (click)="contestar(l)">Contestar aquí</button>
      </aside>
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Timbre {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  readonly llamada = signal<Entrante | null>(null);
  readonly enlace = `${location.host}/llamada`;
  private reloj = 0;
  private enLlamada = this.router.url.startsWith('/llamada');
  private readonly vivo = inject(Vivo);
  /** La llamada suena apenas la API lo avisa por /vivo; la consulta periódica queda de respaldo. */
  private readonly enVivo = enVivo(['llamadas'], () => this.consultar());

  constructor() {
    const sub = this.router.events.pipe(filter((e) => e instanceof NavigationEnd)).subscribe((e) => {
      this.enLlamada = e.urlAfterRedirects.startsWith('/llamada');
      if (this.enLlamada) this.llamada.set(null);
    });
    this.revisar();
    inject(DestroyRef).onDestroy(() => {
      clearTimeout(this.reloj);
      sub.unsubscribe();
    });
  }

  /** De respaldo: cada 3 s solo si /vivo no está conectado; si lo está, una vez por minuto. */
  private async revisar(): Promise<void> {
    await this.consultar();
    this.reloj = window.setTimeout(() => void this.revisar(), this.vivo.estado() === 'en-vivo' ? 60_000 : 3000);
  }

  /** 204 cuando no suena nada. */
  private async consultar(): Promise<void> {
    if (!document.hidden && !this.enLlamada) {
      try {
        this.llamada.set(await this.api.get<Entrante | null>('/llamadas/entrante'));
      } catch {
        this.llamada.set(null);
      }
    }
  }

  contestar(l: Entrante): void {
    this.llamada.set(null);
    void this.router.navigate(['/llamada'], { queryParams: { contestar: l.id } });
  }
}
