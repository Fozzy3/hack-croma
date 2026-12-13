// node --test src/app/core/seudonimo.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { normalizar, seudonimo } from './seudonimo.ts';

test('normaliza la cédula a solo dígitos', () => {
  assert.equal(normalizar('CC 1.020.304.050'), '1020304050');
  assert.equal(normalizar(' 001020304050 '), '1020304050');
  assert.equal(normalizar('12'), null);
  assert.equal(normalizar('sin número'), null);
});

test('da el mismo seudónimo que el back (BeneficiariosTest.VECTOR)', async () => {
  const esperado = '13c8429bdc66cf03732da5984152ebb6e34c031bc6e0d42dd13ed9c1ae138e03';
  assert.equal(await seudonimo('sal-de-prueba', '1020304050'), esperado);
  assert.equal(await seudonimo('sal-de-prueba', 'CC 1.020.304.050'), esperado);
  assert.notEqual(await seudonimo('otra-sal', '1020304050'), esperado);
});
