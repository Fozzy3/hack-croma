// node --test src/app/features/asistente/markdown.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { bloques, plano } from './markdown.ts';

test('párrafos, listas y negritas', () => {
  const b = bloques('Hola **mundo**\n\n- uno\n- dos\n\n1. a\n2. b');
  assert.equal(b[0].tipo, 'p');
  assert.deepEqual(b[0].lineas[0], [{ texto: 'Hola ', negrita: false }, { texto: 'mundo', negrita: true }]);
  assert.equal(b[1].tipo, 'ul');
  assert.equal(b[1].items.length, 2);
  assert.equal(b[2].tipo, 'ol');
});

// El render usa nodos de Angular (interpolación), así que el HTML que escriba la IA o quien pregunte queda como
// texto. Esta prueba fija que el modelo de datos no interpreta nada más que las negritas.
test('el HTML y los enlaces se quedan como texto', () => {
  const entrada = '<img src=x onerror=alert(1)> [clic](javascript:alert(1)) <script>alert(1)</script>';
  const [p] = bloques(entrada);
  assert.equal(p.tipo, 'p');
  assert.equal(p.lineas[0].map((t) => t.texto).join(''), entrada);
  assert.ok(p.lineas[0].every((t) => !t.negrita));
});

test('plano quita las marcas para leer en voz alta', () => {
  assert.equal(plano('**Hola**\n- uno\n- dos'), 'Hola uno dos');
});
