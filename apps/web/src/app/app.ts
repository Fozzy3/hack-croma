import { ChangeDetectionStrategy, Component, ElementRef, afterRenderEffect, computed, inject } from '@angular/core';
import { RouterLink, RouterOutlet } from '@angular/router';

import { Api, rol } from './core/api';
import { abrirTour, alEntrar } from './core/guia';
import { MENU, Modulo, moduloDe } from './core/modulos';
import { PERFILES } from './core/perfiles';
import { iniciarFavicon } from './core/favicon';
import { Modo, rotuloModo } from './core/modo';
import { LOCAL, Yo, datosReales, modo, rutaDeSalida, yo } from './core/sesion';
import { Vivo } from './core/vivo';
import { AsistentePanel } from './features/asistente/asistente-panel';
import { Ayuda } from './shared/ayuda';
import { Fumo } from './shared/fumo';
import { Hermanas, rutaAbierta } from './shared/hilo';
import { PrimerosPasos } from './shared/primeros-pasos';
import { Tour } from './shared/tour';

/** Portada pública: en local la sirve el sistema de diseño en :4321. */
const PORTADA = LOCAL ? 'http://localhost:4321/landing' : '/';

/** Cascarón: navegación entre módulos y el outlet donde se cargan. */
@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, Fumo, Hermanas, AsistentePanel, Ayuda, PrimerosPasos, Tour],
  templateUrl: './app.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class App {
  readonly cargos = Object.entries(PERFILES);
  readonly rol = rol;
  readonly menu = MENU;
  private readonly ruta = rutaAbierta();
  readonly abierto = computed(() => moduloDe(this.ruta()));
  readonly yo = yo;
  readonly modo = modo;
  readonly datosReales = datosReales;
  readonly rotuloModo = computed(() => rotuloModo(modo()));
  readonly vivo = inject(Vivo);

  readonly perfil = computed(() => PERFILES[rol()]);

  /** El QR de una entrega y la página de la ciudadanía se abren desde el celular: sin menú ni cargo.
   *  Antes de la primera navegación el router dice «/»: manda la barra de direcciones. */
  readonly publica = computed(() => /^\/(confirmar\/|ciudadania\b)/.test(this.ruta() === '/' ? location.pathname : this.ruta()));
  readonly abrirTour = abrirTour;

  /**
   * Sin sesión el interceptor ya está mandando a /ingresar: no se dibuja nada mientras tanto.
   * Cualquier otro error (la API caída, en local) deja entrar igual.
   */
  constructor() {
    iniciarFavicon();
    if (this.publica()) {
      return;
    }
    const el = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
    // En el celular el menú se desliza: la entrada abierta queda a la vista.
    afterRenderEffect(() => {
      this.abierto(); this.yo();
      const activa = el.querySelector<HTMLElement>('.nav a.active');
      const nav = activa?.parentElement;
      if (activa && nav) nav.scrollLeft = activa.offsetLeft - nav.offsetLeft;
    });
    const api = inject(Api);
    // Una vez: el distintivo de la cabecera y qué se esconde con datos reales. Si falla, todo queda como antes.
    api.get<Modo>('/modo').then((m) => modo.set(m), () => undefined);
    api.get<Yo>('/yo').then(
      (y) => {
        yo.set(y);
        if (y.cargo && PERFILES[y.cargo]) {
          rol.set(y.cargo);
        }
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
  actua(m: Modulo): boolean {
    return m.pantallas.some((p) => this.perfil().rutas.includes(p.ruta));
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
    setTimeout(() => location.assign(destino), quieto ? 0 : 200);
  }
}
