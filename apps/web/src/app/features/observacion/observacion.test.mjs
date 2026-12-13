// node --test src/app/features/observacion/observacion.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { nivelHhi, parte, ventana } from './observacion.ts';

test('la ventana cuenta los días entre la primera y la última firma', () => {
  assert.equal(ventana('2026-09-01', '2026-09-10'), 9);
  assert.equal(ventana('2026-09-01', '2026-09-01'), 0);
  assert.equal(ventana('x', '2026-09-01'), 0);
});

test('el HHI se lee con los cortes usuales', () => {
  assert.equal(nivelHhi(9400), 'extremadamente concentrado');
  assert.equal(nivelHhi(3000), 'muy concentrado');
  assert.equal(nivelHhi(2000), 'concentrado');
  assert.equal(nivelHhi(800), 'competido');
});

test('la parte del primer proveedor va en porcentaje', () => {
  assert.equal(parte(0.968), '96,8 %');
  assert.equal(parte(null), 'sin dato');
});
