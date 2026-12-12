import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { signal } from '@angular/core';
import { catchError, throwError } from 'rxjs';

/** En local no hay proxy ni login: la API responde sin correo y nada redirige. */
export const LOCAL = ['localhost', '127.0.0.1'].includes(location.hostname);

export interface Yo {
  correo: string | null;
  demo: boolean;
}

/** Quién está conectado, según `/yo`. `null` mientras no ha respondido. */
export const yo = signal<Yo | null>(null);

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
