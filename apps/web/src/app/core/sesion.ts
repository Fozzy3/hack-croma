import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { computed, signal } from '@angular/core';
import { catchError, throwError } from 'rxjs';

import { Modo } from './modo';

/** En local no hay proxy ni login: la API responde sin correo y nada redirige. */
export const LOCAL = ['localhost', '127.0.0.1'].includes(location.hostname);

export interface Yo {
  correo: string | null;
  demo: boolean;
  /** El cargo de ese correo con datos reales. Sin él, con datos reales solo se lee. */
  cargo?: string | null;
}

/** Quién está conectado, según `/yo`. `null` mientras no ha respondido. */
export const yo = signal<Yo | null>(null);

/** Qué datos sirve la API, según `/modo`. `null` mientras no ha respondido o si la API es anterior. */
export const modo = signal<Modo | null>(null);

/** Con datos reales se esconde todo lo que crea registros inventados (tour, demo sintética, ejemplos ficticios). */
export const datosReales = computed(() => modo()?.modo === 'real');

export function aIngresar(): void {
  location.assign('/ingresar?rd=' + encodeURIComponent(location.pathname + location.search));
}

/** La demo borra su cookie; la sesión de Google la cierra el proxy. */
export function rutaDeSalida(sesion: Yo | null): string {
  return sesion?.demo ? '/demo/salir' : '/oauth2/sign_out?rd=%2F';
}

/** El proxy responde 401 con `codigo: sin_sesion` cuando la cookie falta o venció. */
export const sesionInterceptor: HttpInterceptorFn = (pedido, siguiente) =>
  siguiente(pedido).pipe(
    catchError((err: unknown) => {
      if (!LOCAL && err instanceof HttpErrorResponse && err.status === 401 && err.error?.codigo === 'sin_sesion') {
        aIngresar();
      }
      return throwError(() => err);
    }),
  );
