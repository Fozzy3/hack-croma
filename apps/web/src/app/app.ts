import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { Api, ROLES, rol } from './core/api';
import { abrirAyuda, abrirTour, alEntrar } from './core/guia';
import { PERFILES } from './core/perfiles';
import { Modo, rotuloModo } from './core/modo';
import { LOCAL, Yo, datosReales, modo, rutaDeSalida, yo } from './core/sesion';
import { Vivo } from './core/vivo';
import { AsistentePanel } from './features/asistente/asistente-panel';
import { Fumo } from './shared/fumo';
import { PrimerosPasos } from './shared/primeros-pasos';
import { Timbre } from './shared/timbre';
import { Tour } from './shared/tour';

/** Portada pública: en local la sirve el sistema de diseño en :4321. */
const PORTADA = LOCAL ? 'http://localhost:4321/landing' : '/';

/** Cascarón: navegación entre módulos y el outlet donde se cargan. */
@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, Fumo, AsistentePanel, Timbre, PrimerosPasos, Tour],
  templateUrl: './app.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class App {
  readonly roles = ROLES;
  readonly rol = rol;
  readonly yo = yo;
  readonly modo = modo;
  readonly datosReales = datosReales;
  readonly rotuloModo = computed(() => rotuloModo(modo()));
  readonly vivo = inject(Vivo);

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
    const api = inject(Api);
    // Una vez: el distintivo de la cabecera y qué se esconde con datos reales. Si falla, todo queda como antes.
    api.get<Modo>('/modo').then((m) => modo.set(m), () => undefined);
    api.get<Yo>('/yo').then(
      (y) => {
        yo.set(y);
        alEntrar();
        this.vivo.iniciar();
      },
      (e: { status?: number; error?: { codigo?: string } }) => {
        if (!(e?.status === 401 && e.error?.codigo === 'sin_sesion')) {
          yo.set({ correo: null, demo: false });
          alEntrar();
          this.vivo.iniciar();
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
    rol.set(ROLES[0]);
    const destino = LOCAL ? PORTADA : rutaDeSalida(yo());
    const quieto = matchMedia('(prefers-reduced-motion: reduce)').matches;
    document.documentElement.classList.add('saliendo');
    setTimeout(() => location.assign(destino), quieto ? 0 : 420);
  }
}
