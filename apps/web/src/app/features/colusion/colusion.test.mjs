// node --test src/app/features/colusion/colusion.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { EJEMPLO, armar, huellaDocumento, normalizarDocumento, porPar, vacia } from './colusion.ts';

test('el ejemplo arma dos cotizaciones con precios enteros', () => {
  const r = armar(EJEMPLO.items, EJEMPLO.empresas);
  assert.ok('cotizaciones' in r);
  assert.equal(r.cotizaciones.length, 2);
  assert.deepEqual(r.cotizaciones[1].precios, { 'Tanque 2.000 L': 1155000, Filtro: 126000, Manguera: 47250 });
  assert.equal(r.cotizaciones[0].representante, undefined);
});

test('las empresas en blanco no cuentan y hacen falta dos', () => {
  const r = armar(EJEMPLO.items, [EJEMPLO.empresas[0], vacia(3)]);
  assert.match(r.error, /entre 2 y 20/);
});

test('dice cuál cotización falló', () => {
  const mala = { ...EJEMPLO.empresas[1], nit: '12345' };
  assert.match(armar(EJEMPLO.items, [EJEMPLO.empresas[0], mala]).error, /Filtros Ejemplo/);
  const repetida = { ...EJEMPLO.empresas[1], nit: '999.000.001' };
  assert.match(armar(EJEMPLO.items, [EJEMPLO.empresas[0], repetida]).error, /repetido/);
  const decimal = { ...EJEMPLO.empresas[1], precios: ['1,5', '', ''] };
  assert.match(armar(EJEMPLO.items, [EJEMPLO.empresas[0], decimal]).error, /enteros/);
  assert.match(armar(['Filtro', 'filtro', ''], EJEMPLO.empresas).error, /repetido/);
});

test('el documento se normaliza como en el back y sale como huella', async () => {
  assert.equal(normalizarDocumento(' 1.020.304-050 '), '1020304050');
  const huella = await huellaDocumento('1.020.304.050');
  assert.match(huella, /^[0-9a-f]{64}$/);
  assert.equal(await huellaDocumento('1020304050'), huella);
  assert.equal(await huellaDocumento(huella.toUpperCase()), huella);
});

test('agrupa las señales por par, primero el que junta más', () => {
  const s = (tipo, a, b) => ({ tipo, proveedores: [a, b], evidencia: '' });
  const grupos = porPar([s('misma_direccion', 'A', 'C'), s('texto_copiado', 'A', 'B'), s('precios_calcados', 'A', 'B')]);
  assert.deepEqual(grupos.map((g) => g.par), [['A', 'B'], ['A', 'C']]);
});
