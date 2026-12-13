// node --test src/app/features/radar/foto.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { bytesDe, medidas } from './foto.ts';

test('la foto se achica al lado máximo sin deformarse', () => {
  assert.deepEqual(medidas(4000, 3000), [1600, 1200]);
  assert.deepEqual(medidas(800, 600), [800, 600]);
  assert.deepEqual(medidas(3000, 9000, 900), [300, 900]);
});

test('los bytes de un data URL descuentan el relleno del base64', () => {
  assert.equal(bytesDe('data:image/jpeg;base64,' + Buffer.from('abcd').toString('base64')), 4);
  assert.equal(bytesDe('data:image/jpeg;base64,' + Buffer.from('abcde').toString('base64')), 5);
});
