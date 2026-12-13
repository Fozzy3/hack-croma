// node --test src/app/core/paginas.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { cortar, paginasVisibles } from './paginas.ts';

test('muestra todas las páginas si son pocas', () => {
  assert.deepEqual(paginasVisibles(1, 1), [1]);
  assert.deepEqual(paginasVisibles(4, 7), [1, 2, 3, 4, 5, 6, 7]);
});

test('con muchas deja los extremos, las vecinas y un corte', () => {
  assert.deepEqual(paginasVisibles(1, 122), [1, 2, 3, 4, 5, null, 122]);
  assert.deepEqual(paginasVisibles(60, 122), [1, null, 59, 60, 61, null, 122]);
  assert.deepEqual(paginasVisibles(122, 122), [1, null, 118, 119, 120, 121, 122]);
});

test('siempre ocupa siete lugares, para que los botones no salten', () => {
  for (let p = 1; p <= 40; p++) assert.equal(paginasVisibles(p, 40).length, 7);
});

test('corta la página pedida y nunca se sale de la lista', () => {
  const lista = Array.from({ length: 23 }, (_, i) => i + 1);
  assert.deepEqual(cortar(lista, 3, 10), { pagina: 3, paginas: 3, desde: 21, hasta: 23, filas: [21, 22, 23] });
  assert.equal(cortar(lista, 9, 10).pagina, 3);
  assert.deepEqual(cortar([], 1, 10), { pagina: 1, paginas: 1, desde: 0, hasta: 0, filas: [] });
});
