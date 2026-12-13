import '../../pruebas/pruebas';
import { abrirAyuda, abrirTour, alEntrar, ayuda, cerrarAyuda, tour, tourPaso, tourPedido } from './guia';
import { datosReales, modo, rutaDeSalida, yo } from './sesion';

const demo = () => yo.set({ correo: null, demo: true });

it('R8: la demo borra su cookie y Google cierra en el proxy', () => {
  expect(rutaDeSalida({ correo: null, demo: true })).toBe('/demo/salir');
  expect(rutaDeSalida({ correo: 'a@b.co', demo: false })).toBe('/oauth2/sign_out?rd=%2F');
  expect(rutaDeSalida(null)).toBe('/oauth2/sign_out?rd=%2F');
});

it('R10: mientras /modo no responda, no se afirma que los datos sean reales', () => {
  expect(datosReales()).toBe(false);
  modo.set({ modo: 'real', fuente: 'SECOP', corte: null });
  expect(datosReales()).toBe(true);
});

it('R12: la introducción sale una sola vez y después se ofrece el tour en la demo', () => {
  demo();
  alEntrar('/inicio');
  expect([ayuda(), tour()]).toEqual([true, 'cerrado']);
  cerrarAyuda();
  expect([ayuda(), tour()]).toEqual([false, 'oferta']);
  tour.set('cerrado');
  alEntrar('/inicio');
  expect([ayuda(), tour()]).toEqual([false, 'cerrado']);
});

it('R12: un enlace directo a una pantalla no lo interrumpe la introducción', () => {
  demo();
  alEntrar('/cupo');
  expect([ayuda(), tour()]).toEqual([false, 'cerrado']);
});

it('R10: el tour, que crea registros inventados, nunca se ofrece con datos reales ni por fuera de la demo', () => {
  yo.set({ correo: 'a@b.co', demo: false });
  cerrarAyuda();
  expect(tour()).toBe('cerrado');
  demo();
  modo.set({ modo: 'real', fuente: 'SECOP', corte: null });
  cerrarAyuda();
  expect(tour()).toBe('cerrado');
});

it('R12: la introducción y el tour no salen a la vez, y pedir el mismo paso lo vuelve a aplicar', () => {
  abrirTour('cupo');
  const pedido = tourPedido();
  expect([tour(), tourPaso()]).toEqual(['abierto', 'cupo']);
  abrirTour('cupo');
  expect(tourPedido()).toBe(pedido + 1);
  abrirAyuda();
  expect([ayuda(), tour()]).toEqual([true, 'cerrado']);
  abrirTour();
  expect(ayuda()).toBe(false);
});
