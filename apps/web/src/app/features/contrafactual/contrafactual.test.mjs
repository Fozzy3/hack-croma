// node --test src/app/features/contrafactual/contrafactual.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { ancho, enlaceSecop, fraccion } from './contrafactual.ts';

test('la barra es proporcional y un valor positivo nunca queda en cero', () => {
  assert.equal(ancho(50, 100), 50);
  assert.equal(ancho(1, 1_000_000), 1);
  assert.equal(ancho(0, 100), 0);
  assert.equal(ancho(10, 0), 0);
});

test('solo se enlaza lo que es https', () => {
  assert.equal(enlaceSecop('https://community.secop.gov.co/Public/Tendering/x'), 'https://community.secop.gov.co/Public/Tendering/x');
  assert.equal(enlaceSecop('javascript:alert(1)'), null);
  assert.equal(enlaceSecop(null), null);
});

test('la fracción va en porcentaje y sin dato si falta', () => {
  assert.equal(fraccion(0.125), '12,5 %');
  assert.equal(fraccion(null), 'sin dato');
});
