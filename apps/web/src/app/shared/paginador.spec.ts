import { accesibilidad, asentar, boton, montar, texto, tocar } from '../../pruebas/pruebas';
import { cortar } from '../core/paginas';
import { Paginador } from './paginador';

const lista = Array.from({ length: 23 }, (_, i) => i);
const entradas = (pagina: number, porPagina = 10, filas = lista) =>
  ({ nombre: 'contratos', hoja: cortar(filas, pagina, porPagina), total: filas.length, pagina, porPagina });

it('R12: con diez filas o menos no hay paginador', async () => {
  const m = await montar(Paginador, { entradas: entradas(1, 10, lista.slice(0, 10)) });
  expect(m.el.querySelector('nav')).toBeNull();
});

it('R12: dice qué filas se ven y marca la página abierta para el lector de pantalla', async () => {
  const m = await montar(Paginador, { entradas: entradas(2) });
  expect(texto(m.el.querySelector('p'))).toBe('11–20 de 23');
  expect(boton(m.el, 'Página 2').getAttribute('aria-current')).toBe('page');
  expect(boton(m.el, 'Página 1').getAttribute('aria-current')).toBeNull();
  expect(await accesibilidad(m.el)).toEqual([]);
});

it('R12: en los extremos el botón no avanza, pero conserva el foco', async () => {
  const m = await montar(Paginador, { entradas: entradas(3) });
  const siguiente = boton(m.el, 'Página siguiente');
  expect(siguiente.getAttribute('aria-disabled')).toBe('true');
  expect(siguiente.disabled).toBe(false);
  await tocar(m, 'Página siguiente');
  expect(m.f.componentInstance.pagina()).toBe(3);
  await tocar(m, 'Página anterior');
  expect(m.f.componentInstance.pagina()).toBe(2);
});

it('R12: al cambiar el tamaño sigue a la vista la primera fila que se estaba leyendo', async () => {
  const m = await montar(Paginador, { entradas: entradas(3) });
  const filas = m.el.querySelector('select')!;
  filas.value = '25';
  filas.dispatchEvent(new Event('change'));
  await asentar(m.f);
  expect([m.f.componentInstance.porPagina(), m.f.componentInstance.pagina()]).toEqual([25, 1]);
});
