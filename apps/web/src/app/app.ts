import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { ROLES, rol } from './core/api';

/** Portada pública: en local la sirve el sistema de diseño en :4321. */
const PORTADA = ['localhost', '127.0.0.1'].includes(location.hostname)
  ? 'http://localhost:4321/landing'
  : '/';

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

  /** Con `<base href="/">` un ancla normal recargaría la portada. */
  saltar(evento: Event, contenido: HTMLElement): void {
    evento.preventDefault();
    contenido.focus();
  }

  /** Cierra la sesión de la demo: vuelve al rol inicial y a la portada. */
  salir(): void {
    rol.set(ROLES[0]);
    const quieto = matchMedia('(prefers-reduced-motion: reduce)').matches;
    document.documentElement.classList.add('saliendo');
    setTimeout(() => location.assign(PORTADA), quieto ? 0 : 420);
  }
}
