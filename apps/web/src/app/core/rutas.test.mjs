// node --test src/app/core/rutas.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { INICIO, avanzar, casoAbierto, guion, rutaDicha } from './rutas.ts';

const hablar = (...frases) => frases.reduce(avanzar, INICIO);

test('de «sí» al consentimiento, con la ruta que eligió la persona', () => {
  const e = hablar('sí, cuénteme', 'no', 'no', 'la veeduría');
  assert.deepEqual([e.paso, e.ruta, e.urgente], ['consentir', 'veeduria', false]);
  assert.match(guion(e), /Eligió veeduría ciudadana.*¿Me autoriza\?/);
  assert.equal(avanzar(e, 'sí').paso, 'abrir');
});

test('la tutela solo se recomienda si hay urgencia, y primero el 123', () => {
  assert.match(guion(hablar('sí', 'no', 'no')), /recomiendo empezar por la petición/);
  const urgente = hablar('sí', 'sí, no tenemos comida');
  assert.equal(urgente.paso, 'elegir');
  assert.match(guion(urgente), /uno dos tres.*recomiendo la tutela/);
  assert.equal(avanzar(urgente, 'la que me recomienda').ruta, 'tutela');
});

test('si les pasó a varias familias recomienda la veeduría; con urgencia ni lo pregunta', () => {
  for (const frase of ['sí', 'a los vecinos tampoco les llegó', 'a varias', 'sí, a nadie le llegó']) {
    const e = hablar('sí', 'no', frase);
    assert.deepEqual([e.paso, e.colectivo], ['elegir', true], frase);
    assert.match(guion(e), /recomiendo la veeduría/);
    assert.equal(avanzar(e, 'la que me recomienda').ruta, 'veeduria');
  }
  for (const frase of ['no', 'no sé', 'solo a mí', 'a nadie más']) assert.equal(hablar('sí', 'no', frase).colectivo, false, frase);
  assert.equal(hablar('sí', 'sí').paso, 'elegir');
});

test('la urgencia se entiende aunque la frase traiga un «no»', () => {
  for (const frase of ['sí, no hay agua', 'no tenemos qué comer', 'estamos sin techo', 'claro que sí']) assert.equal(hablar('sí', frase).urgente, true, frase);
  assert.equal(hablar('sí', 'no, por ahora no').urgente, false);
});

test('silencio o ruido: repite una vez, luego deja los botones y nunca elige solo', () => {
  const callado = avanzar(hablar('sí', 'no', 'no'), '');
  assert.match(guion(callado), /^No le escuché/);
  assert.equal(avanzar(callado, '').paso, 'pausa');
  const confuso = avanzar(hablar('sí', 'no', 'no'), 'petición o tutela');
  assert.match(guion(confuso), /^No le entendí/);
  assert.equal(confuso.ruta, null);
});

test('si la voz se rinde, la pantalla sigue en esa misma pregunta: la urgencia no se salta', () => {
  assert.equal(hablar('', '').pausaEn, 'oferta');
  assert.equal(hablar('sí', '', '').pausaEn, 'urgente');
  assert.equal(hablar('sí', 'no', '', '').pausaEn, 'colectivo');
  assert.equal(hablar('sí', 'no', 'no', '', '').pausaEn, 'elegir');
});

test('puede cambiar de opinión antes de autorizar', () => {
  const e = hablar('sí', 'no', 'no', 'petición');
  assert.equal(avanzar(e, 'mejor la tutela').ruta, 'tutela');
  assert.equal(avanzar(e, 'quiero otra').paso, 'elegir');
  assert.equal(avanzar(e, 'no').paso, 'fin');
});

test('en cualquier momento puede pedir una persona', () => {
  for (const frases of [[], ['sí'], ['sí', 'no'], ['sí', 'no', 'no'], ['sí', 'no', 'no', 'tutela']]) {
    assert.equal(avanzar(hablar(...frases), 'quiero hablar con una persona').paso, 'persona');
  }
  assert.match(guion(hablar('con alguien por favor')), /Defensoría/);
});

test('el número se dice cifra por cifra y nunca se dice que se radicó', () => {
  const dicho = casoAbierto('KC-4821-0937');
  assert.match(dicho, /4, 8, 2, 1, 0, 9, 3, 7/);
  assert.match(dicho, /Nadie lo ha presentado/);
});

test('entiende las rutas sin tildes ni mayúsculas', () => {
  assert.deepEqual(['Derecho de petición', 'la vEEDURÍA', 'acción de tutela', 'no quiero tutela', 'eh'].map(rutaDicha),
    ['peticion', 'veeduria', 'tutela', null, null]);
});
