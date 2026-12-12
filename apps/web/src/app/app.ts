import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { Api, ROLES, rol } from './core/api';
import { LOCAL, Yo, rutaDeSalida, yo } from './core/sesion';

/** Portada pública: en local la sirve el sistema de diseño en :4321. */
const PORTADA = LOCAL ? 'http://localhost:4321/landing' : '/';

/** Cascarón: navegación entre módulos y el outlet donde se cargan. */
@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class App {
  readonly roles = ROLES;
  readonly rol = rol;
  readonly yo = yo;

  constructor() {
    inject(Api).get<Yo>('/yo').then((y) => yo.set(y), () => {});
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
