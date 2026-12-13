import assert from 'node:assert/strict';
import { test } from 'node:test';

import { esDelContrato, leerBloque as leer } from './bloque.ts';
import { pesos, porcentaje } from './pesos.ts';

const leerBloque = (contenido) => leer(contenido, { pesos, porcentaje });

const sinEspaciosRaros = (s) => s.replace(/ /g, ' ');

test('separa el movimiento, sus datos y quién lo hizo, y deja la huella para el detalle', () => {
  const b = leerBloque('alerta #10 liberada | asignacion #4 | motivo: Precio comparado | rol supervisor | estado 3e70e017d8f98260');
  assert.deepEqual(b, { titulo: 'Alerta #10 liberada', detalle: 'asignación #4 · motivo: Precio comparado', rol: 'supervisor' });
});

test('los valores van en pesos y los puntos en porcentaje', () => {
  assert.equal(sinEspaciosRaros(leerBloque('compromiso #2 verificado | total 300000000 -> 400000000 | rol coordinador | estado a1').detalle), 'total $ 300.000.000 → $ 400.000.000');
  assert.equal(sinEspaciosRaros(leerBloque('rubro #1 creado | puntos 0 -> 3000 | rol coordinador | estado a1').detalle), 'porcentaje 0 % → 30 %');
  assert.equal(sinEspaciosRaros(leerBloque('política de proveedores | corte 2026-12-31 | máximo tardío 100000000 | rol coordinador | estado a').detalle), 'corte 2026-12-31 · máximo tardío $ 100.000.000');
});

test('los bloques de antes conservan el rol que quedó sellado', () => {
  assert.equal(leerBloque('alerta #7 abierta | sin_referencia | rol revisor | estado a1').rol, 'revisor');
  assert.equal(leerBloque('alerta #7 abierta | sin_referencia | rol revisor | estado a1').detalle, 'sin referencia');
});

test('un bloque con otra forma se muestra tal cual', () => {
  assert.deepEqual(leerBloque('génesis'), { titulo: 'Génesis', detalle: '', rol: '' });
});

test('los movimientos de un contrato son los suyos y los de sus facturas, sin confundir el 1 con el 11', () => {
  assert.ok(esDelContrato('asignación #1 aceptada | valor 2', 1, []));
  assert.ok(esDelContrato('alerta #7 liberada | asignacion #1 | motivo: x', 1, []));
  assert.ok(esDelContrato('llamada #5 | factura #3 | respuesta si', 1, [3]));
  assert.ok(!esDelContrato('asignación #11 aceptada', 1, []));
  assert.ok(!esDelContrato('recibido #1 | factura #2', 1, [3]));
});
