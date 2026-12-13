import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { Api, rol } from './core/api';
import { abrirAyuda, abrirTour, alEntrar } from './core/guia';
import { ETAPAS } from './core/modulos';
import { PERFILES } from './core/perfiles';
import { LOCAL, Yo, rutaDeSalida, yo } from './core/sesion';
import { AsistentePanel } from './features/asistente/asistente-panel';
import { Fumo } from './shared/fumo';
import { HiloBarra } from './shared/hilo';
import { PrimerosPasos } from './shared/primeros-pasos';
import { Timbre } from './shared/timbre';
import { Tour } from './shared/tour';

/** Portada pública: en local la sirve el sistema de diseño en :4321. */
const PORTADA = LOCAL ? 'http://localhost:4321/landing' : '/';

/** Cascarón: navegación entre módulos y el outlet donde se cargan. */
@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, Fumo, HiloBarra, AsistentePanel, Timbre, PrimerosPasos, Tour],
  templateUrl: './app.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class App {
  readonly cargos = Object.entries(PERFILES);
  readonly rol = rol;
  readonly etapas = ETAPAS;
  readonly yo = yo;

  readonly perfil = computed(() => PERFILES[rol()]);

  /** La página del QR de una entrega la abre cualquier vecino desde el celular: no pide sesión ni muestra el menú. */
  readonly publica = location.pathname.startsWith('/confirmar/');
  readonly abrirAyuda = abrirAyuda;
  readonly abrirTour = abrirTour;

  /**
   * Sin sesión el interceptor ya está mandando a /ingresar: no se dibuja nada mientras tanto.
   * Cualquier otro error (la API caída, en local) deja entrar igual.
   */
  constructor() {
    if (this.publica) {
      return;
    }
    inject(Api).get<Yo>('/yo').then(
      (y) => {
        yo.set(y);
        alEntrar();
      },
      (e: { status?: number; error?: { codigo?: string } }) => {
        if (!(e?.status === 401 && e.error?.codigo === 'sin_sesion')) {
          yo.set({ correo: null, demo: false });
          alEntrar();
        }
      },
    );
  }

  /** Las pantallas donde el rol elegido tiene algo que hacer llevan una marca en el menú. */
  actua(ruta: string): boolean {
    return this.perfil().rutas.some((r) => r.ruta === ruta);
  }

  /** Con `<base href="/">` un ancla normal recargaría la portada. */
  saltar(evento: Event, contenido: HTMLElement): void {
    evento.preventDefault();
    contenido.focus();
  }

  /** Cierra la sesión (Google o demo) y vuelve a la portada. En local no hay sesión que cerrar. */
  salir(): void {
    rol.set('coordinador');
    const destino = LOCAL ? PORTADA : rutaDeSalida(yo());
    const quieto = matchMedia('(prefers-reduced-motion: reduce)').matches;
    document.documentElement.classList.add('saliendo');
    setTimeout(() => location.assign(destino), quieto ? 0 : 420);
  }
}
