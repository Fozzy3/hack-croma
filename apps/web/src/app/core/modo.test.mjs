// node --test src/app/core/modo.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { rotuloModo, vacio } from './modo.ts';

test('el distintivo dice de dónde salen los datos', () => {
  assert.equal(rotuloModo(null), '');
  assert.equal(rotuloModo({ modo: 'demo', fuente: 'Datos ficticios', corte: null }), 'Demo con datos ficticios');
  assert.equal(rotuloModo({ modo: 'real', fuente: 'SECOP', corte: '2026-12-10' }), 'Datos reales · SECOP/RUES (corte 10/12/2026)');
  assert.equal(rotuloModo({ modo: 'real', fuente: 'SECOP', corte: null }), 'Datos reales · SECOP/RUES');
});

test('las listas vacías hablan de datos reales solo en modo real', () => {
  const real = { modo: 'real', fuente: '', corte: null };
  assert.equal(vacio(real, 'Aún no hay entregas reales.', 'Todavía no hay entregas.'), 'Aún no hay entregas reales.');
  assert.equal(vacio(null, 'Aún no hay entregas reales.', 'Todavía no hay entregas.'), 'Todavía no hay entregas.');
});
