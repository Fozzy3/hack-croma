// node --test src/app/core/pesos.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { aPesos, aPuntosBasicos, millones, porcentaje } from './pesos.ts';

test('los pesos aceptan puntos de miles y nada ambiguo', () => {
  assert.equal(aPesos('50000000'), 50_000_000);
  assert.equal(aPesos(' $ 50.000.000 '), 50_000_000);
  // 50,5 o 1.5 no pueden convertirse en 505 ni en 15.
  for (const malo of ['', '50,5', '1.5', '-3', '1e9', '50 millones']) {
    assert.equal(aPesos(malo), null, malo);
  }
});

test('el porcentaje se convierte en puntos básicos exactos', () => {
  assert.equal(aPuntosBasicos('7'), 700);
  assert.equal(aPuntosBasicos('7,5'), 750);
  assert.equal(aPuntosBasicos('0.29'), 29);
  for (const malo of ['', '7,123', '-1', '1000']) {
    assert.equal(aPuntosBasicos(malo), null, malo);
  }
  assert.equal(porcentaje(750), '7,5 %');
});

test('abrevia en millones sin esconder lo pequeño', () => {
  const limpio = (v) => millones(v).replace(/\s/g, ' ');
  assert.equal(limpio(297_662_731_019), '$ 297.663 M');
  assert.equal(limpio(1_500_000), '$ 1,5 M');
  assert.equal(limpio(450_000), '$ 450.000');
  assert.equal(limpio(0), '$ 0');
});
