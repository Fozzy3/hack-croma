// node --test src/app/core/respuesta.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { cantidadDicha, interpretar } from './respuesta.ts';

test('entiende cuántos llegaron', () => {
  const casos = [['me llegaron 3', 3], ['tres', 3], ['llegaron dos bolsas', 2], ['una sola', 1], ['nada', 0],
    ['no me llegó nada', 0], ['no llegaron', 0], ['treinta y cinco', 35], ['12 unidades', 12], ['aló', null],
    ['un momento', null], ['no sé', null]];
  for (const [frase, n] of casos) {
    assert.equal(cantidadDicha(frase), n, frase);
  }
});

const casos = {
  si: ['Sí', 'sí señora, me llegó', 'claro que sí', 'ya lo recibí', 'correcto', 'sí, no faltó nada', 'llegó completo'],
  no: ['No', 'no señora', 'no, a mí no me ha llegado nada', 'nunca llegó', 'por acá no ha venido nadie', 'no lo recibí',
    'no se ha entregado', 'no se lo entregaron a nadie', 'tampoco', 'todavía no'],
  incompleto: ['llegó incompleto', 'me llegaron menos', 'solo llegó la mitad', 'sí, pero faltaron cosas', 'recibí una parte'],
  no_sabe: ['no sé', 'no lo sé', 'no se', 'la verdad no sabría decirle', 'ni idea', 'no estoy segura', 'no me acuerdo'],
};

for (const [esperada, frases] of Object.entries(casos)) {
  test(`entiende «${esperada}»`, () => {
    for (const frase of frases) {
      assert.equal(interpretar(frase), esperada, frase);
    }
  });
}

test('lo que no entiende no lo inventa', () => {
  for (const frase of ['', 'aló', '¿quién habla?', 'un momento por favor', 'nochebuena', 'siempre']) {
    assert.equal(interpretar(frase), null, frase);
  }
});
