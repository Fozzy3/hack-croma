// node --test src/app/features/ataca/agente.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { duracion, frase, reglas } from './agente.ts';

test('la frase del marcador cuenta los retenidos como frenados', () => {
  assert.equal(frase({ procesados: 500, frenados: 400, retenidos: 97, pasaron: 3 }),
    '500 intentos, 497 frenados, 3 pasaron → reglas propuestas para revisión humana');
  assert.equal(frase({ procesados: 1, frenados: 0, retenidos: 0, pasaron: 1 }),
    '1 intento, 0 frenados, 1 pasó → regla propuesta para revisión humana');
  assert.equal(frase({ procesados: 50, frenados: 50, retenidos: 0, pasaron: 0 }), '50 intentos, 50 frenados, ninguno pasó');
});

test('las reglas van de la que más frenó a la que menos', () => {
  assert.deepEqual(reglas({ F1: 3, C2: 9, P1: 3 }, 2), [{ regla: 'C2', veces: 9 }, { regla: 'F1', veces: 3 }]);
});

test('la duración se lee en segundos con coma', () => {
  assert.equal(duracion(850), '850 ms');
  assert.equal(duracion(11095), '11,1 s');
});
