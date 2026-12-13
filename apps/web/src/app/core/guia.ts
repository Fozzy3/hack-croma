import { signal } from '@angular/core';

import { datosReales, yo } from './sesion';

/**
 * Las dos guías del app: la introducción (la interfaz, una vez por navegador) y el tour del
 * flujo (solo en la demo). Nunca salen a la vez, y la oferta del tour espera a que termine la otra.
 */
export const ayuda = signal(false);
export const tour = signal<'cerrado' | 'oferta' | 'abierto'>('cerrado');
/** Id del paso del tour en pantalla. */
export const tourPaso = signal('bienvenida');
/** Sube con cada pedido de abrir: así se vuelve a aplicar aunque el paso sea el mismo. */
export const tourPedido = signal(0);

const VISTO = 'hack-primeros-pasos';
const OFRECIDO = 'hack-tour-ofrecido';

/**
 * Al primer ingreso, la introducción; si ya la vio y está en la demo, la oferta del tour. La introducción lleva a la
 * portada: quien llega por un enlace a otra pantalla se queda en ella.
 */
export function alEntrar(ruta = location.pathname): void {
  if (!['/', '/inicio'].includes(ruta)) {
    return;
  }
  if (!localStorage.getItem(VISTO)) {
    ayuda.set(true);
  } else if (!sessionStorage.getItem(OFRECIDO)) {
    ofrecerTour();
  }
}

export function abrirAyuda(): void {
  tour.set('cerrado');
  ayuda.set(true);
}

/** Terminada o saltada: no vuelve a salir sola. En la demo ofrece el tour. */
export function cerrarAyuda(): void {
  localStorage.setItem(VISTO, '1');
  ayuda.set(false);
  ofrecerTour();
}

export function abrirTour(paso = 'bienvenida'): void {
  ayuda.set(false);
  tourPaso.set(paso);
  tourPedido.update((n) => n + 1);
  tour.set('abierto');
}

function ofrecerTour(): void {
  if (yo()?.demo && !datosReales() && tour() === 'cerrado' && !ayuda()) {
    sessionStorage.setItem(OFRECIDO, '1');
    tour.set('oferta');
  }
}
