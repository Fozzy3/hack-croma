// node --test src/app/features/cupo/cuadre-fecha.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { ahoraEnBogota, fechaLegible } from './cuadre-fecha.ts';

test('ahora va en hora de Bogotá y con el formato del campo datetime-local', () => {
  assert.equal(ahoraEnBogota(new Date('2026-12-13T02:05:00Z')), '2026-12-12T21:05');
  assert.equal(ahoraEnBogota(new Date('2026-12-12T15:00:00Z')), '2026-12-12T10:00');
});

test('la fecha se lee en español', () => {
  assert.equal(fechaLegible('2026-12-12T10:30'), '12 de diciembre de 2026, 10:30');
  assert.equal(fechaLegible('cualquier cosa'), 'cualquier cosa');
});
