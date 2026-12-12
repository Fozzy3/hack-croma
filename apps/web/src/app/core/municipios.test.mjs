// node --test src/app/core/municipios.test.mjs
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

import { ubicador } from './municipios.ts';

const ubicar = ubicador(JSON.parse(readFileSync(new URL('../../../public/municipios.json', import.meta.url), 'utf8')));
const nombre = (...args) => ubicar(...args)?.slice(0, 2).join(', ');

test('ubica aunque cambien tildes, mayúsculas o el nombre corto', () => {
  assert.equal(nombre('PEREIRA', 'risaralda'), 'Pereira, Risaralda');
  assert.equal(nombre('Cúcuta', 'Norte de Santander'), 'San José de Cúcuta, Norte de Santander');
  assert.equal(nombre('Bogotá', 'Distrito Capital de Bogotá'), 'Bogotá, Bogotá D.C.');
});

test('un nombre repetido solo se ubica con su departamento', () => {
  assert.equal(nombre('Armenia', null), undefined);
  assert.equal(nombre('Armenia, Quindío', null), 'Armenia, Quindío');
  assert.equal(nombre('Armenia', 'Antioquia'), 'Armenia, Antioquia');
});

test('lo que no existe no se inventa', () => {
  assert.equal(nombre('No Definido', 'Risaralda'), undefined);
  assert.equal(nombre(null, 'Risaralda'), undefined);
});
