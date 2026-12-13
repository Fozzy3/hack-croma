// node --test src/app/core/conteo.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { aproximar, esUno, verConteo } from './conteo.ts';

test('los conteos con k-anonimato se muestran sin romper', () => {
  assert.equal(verConteo(1234), '1.234');
  assert.equal(verConteo('<5'), '<5');
  assert.equal(verConteo(null), '—');
  assert.equal(aproximar('<5'), 1);
  assert.equal(aproximar('≥5'), 5);
  assert.equal(aproximar(7), 7);
  assert.equal(esUno(1), true);
  assert.equal(esUno('<5'), false);
});
