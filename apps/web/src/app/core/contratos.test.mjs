// node --test src/app/core/contratos.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { coincide, encuadre, ordenar, porDia, porMunicipio } from './contratos.ts';

const pereira = ['Pereira', 'Risaralda', 4.8, -75.7];
const cali = ['Cali', 'Valle del Cauca', 3.4, -76.5];
const punto = (mas) => ({
  clave: 'x', quien: '', proveedor: '', objeto: '', valor: 0, cuenta: true, lugar: '', detalle: '', estado: '', firma: null, alerta: false, url: null, donde: undefined, ...mas,
});

test('agrupa por municipio, separa las fuentes y ordena por valor', () => {
  const lugares = porMunicipio(
    [punto({ donde: pereira, valor: 30, alerta: true })],
    [punto({ donde: pereira, valor: 10 }), punto({ donde: cali, valor: 90 }), punto({ valor: 500 })],
  );
  assert.deepEqual(lugares.map((l) => [l.donde[0], l.propio, l.secop, l.contratos, l.propios, l.alerta]), [
    ['Cali', 0, 90, 1, 0, false],
    ['Pereira', 30, 10, 2, 1, true],
  ]);
});

test('un contrato bloqueado se ve en el mapa pero no suma valor', () => {
  const [lugar] = porMunicipio([punto({ donde: cali, valor: 55, cuenta: false })], []);
  assert.deepEqual([lugar.propio, lugar.contratos], [0, 1]);
});

test('el encuadre deja por fuera los municipios lejanos que pesan poco', () => {
  const lugares = porMunicipio([], [punto({ donde: cali, valor: 95 }), punto({ donde: pereira, valor: 5 })]);
  assert.deepEqual(encuadre(lugares).map((l) => l.donde[0]), ['Cali']);
  assert.deepEqual(encuadre([]), []);
});

test('cuenta contratos por día desde la primera fecha, con los días vacíos en cero', () => {
  assert.deepEqual(porDia(['2026-08-30', null, '2026-09-01', '2026-08-30']), [
    { dia: '2026-08-30', contratos: 2 }, { dia: '2026-08-31', contratos: 0 }, { dia: '2026-09-01', contratos: 1 },
  ]);
  assert.deepEqual(porDia([null]), []);
});

test('ordena texto en español y valores, y lo que no tiene fecha va al final', () => {
  const lista = [punto({ clave: 'a', lugar: 'Zarzal', valor: 1, firma: null }), punto({ clave: 'b', lugar: 'Ábrego', valor: 3, firma: '2026-09-01' }),
    punto({ clave: 'c', lugar: 'Belén', valor: 2, firma: '2026-10-01' })];
  const claves = (campo, sentido) => ordenar(lista, campo, sentido).map((p) => p.clave).join('');
  assert.equal(claves('lugar', 1), 'bca');
  assert.equal(claves('valor', -1), 'bca');
  assert.equal(claves('firma', -1), 'cba');
  assert.equal(claves('firma', 1), 'bca');
});

test('busca sin tildes ni mayúsculas, y todas las palabras', () => {
  const p = punto({ lugar: 'Quibdó, Chocó', objeto: 'Carpas para albergue' });
  assert.ok(coincide(p, 'quibdo carpas'));
  assert.ok(coincide(p, '  '));
  assert.ok(!coincide(p, 'quibdo agua'));
});
