// node --test src/app/features/ataca/agente.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { duracion, reglas } from './agente.ts';

test('las reglas van de la que más frenó a la que menos', () => {
  assert.deepEqual(reglas({ F1: 3, C2: 9, P1: 3 }, 2), [{ regla: 'C2', veces: 9 }, { regla: 'F1', veces: 3 }]);
});

test('la duración se lee en segundos con coma', () => {
  assert.equal(duracion(850), '850 ms');
  assert.equal(duracion(11095), '11,1 s');
});
