import { provideHttpClient, withFetch } from '@angular/common/http';
import { ApplicationConfig, provideZonelessChangeDetection } from '@angular/core';
import { provideRouter, withComponentInputBinding, withViewTransitions } from '@angular/router';

import { routes } from './app.routes';

export const appConfig: ApplicationConfig = {
  providers: [
    // Sin zone.js: el estado son signals y Angular redibuja cuando cambian.
    provideZonelessChangeDetection(),
    // Transición sobria entre pantallas; el CSS la apaga con movimiento reducido.
    provideRouter(routes, withComponentInputBinding(), withViewTransitions({ skipInitialTransition: true })),
    provideHttpClient(withFetch()),
  ],
};
