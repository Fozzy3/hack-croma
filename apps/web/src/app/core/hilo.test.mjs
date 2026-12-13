import assert from 'node:assert/strict';
import { test } from 'node:test';

import { hilo, porDefecto } from './hilo.ts';

const a = (x = {}) => ({ id: 1, item: 'Tanque', municipio: 'Pereira', estado: 'aceptada', regla: null, ...x });
const f = (x = {}) => ({ id: 1, asignacionId: 1, estado: 'registrada', cantidad: 80, recibida: 0, pendientes: [], ...x });
const alerta = (x = {}) => ({ id: 1, estado: 'abierta', asignacionId: null, facturaId: null, ...x });
const estados = (...args) => hilo(...args).map((p) => p.estado);

test('un contrato aceptado espera su factura', () => {
  assert.deepEqual(estados(a(), [], []), ['hecho', 'aqui', 'falta', 'falta']);
});

test('un contrato bloqueado o en revisión no pasa de comprar', () => {
  assert.deepEqual(estados(a({ estado: 'bloqueada', regla: 'C1' }), [], []), ['frenado', 'falta', 'falta', 'falta']);
  assert.deepEqual(estados(a({ estado: 'revision' }), [], []), ['frenado', 'falta', 'falta', 'falta']);
  assert.equal(hilo(a({ estado: 'revision' }), [], [])[0].ruta, '/alertas');
});

test('con factura y sin recibido sigue en entregar', () => {
  assert.deepEqual(estados(a(), [f({ recibida: 10 })], []), ['hecho', 'aqui', 'falta', 'falta']);
});

test('recibido completo: pagar dice qué falta, con las palabras del back', () => {
  const pasos = hilo(a(), [f({ recibida: 80, pendientes: [{ motivo: 'Falta llamar', responsable: 'coordinador', dias: 0 }] })], []);
  assert.deepEqual(pasos.map((p) => p.estado), ['hecho', 'hecho', 'aqui', 'falta']);
  assert.equal(pasos[2].texto, 'Falta llamar');
});

test('una alerta abierta de la factura frena el pago', () => {
  const pasos = hilo(a(), [f({ recibida: 80 })], [alerta({ facturaId: 1 })]);
  assert.equal(pasos[2].estado, 'frenado');
  assert.equal(pasos[2].ruta, '/alertas');
  assert.equal(hilo(a(), [f({ recibida: 80 })], [alerta({ facturaId: 1, estado: 'liberada' })])[2].estado, 'aqui');
});

test('una factura bloqueada frena el pago aunque no se haya recibido', () => {
  assert.deepEqual(estados(a(), [f({ estado: 'bloqueada' })], []), ['hecho', 'falta', 'frenado', 'falta']);
});

test('pagada: todo hecho; con otra factura abierta manda la abierta', () => {
  assert.deepEqual(estados(a(), [f({ estado: 'pagada', recibida: 80 })], []), ['hecho', 'hecho', 'hecho', 'hecho']);
  assert.equal(estados(a(), [f({ id: 2, estado: 'pagada' }), f({ id: 1 })], [])[1], 'aqui');
});

test('no mezcla facturas ni alertas de otro contrato', () => {
  assert.deepEqual(estados(a(), [f({ asignacionId: 9, estado: 'pagada' })], [alerta({ asignacionId: 9 })]), ['hecho', 'aqui', 'falta', 'falta']);
});

test('por defecto sigue el contrato que va en medio del proceso', () => {
  const lista = [a({ id: 1, estado: 'bloqueada' }), a({ id: 2 }), a({ id: 3 }), a({ id: 4 })];
  const facturas = [f({ id: 1, asignacionId: 3 }), f({ id: 2, asignacionId: 4, estado: 'pagada' })];
  assert.equal(porDefecto(lista, facturas)?.id, 3);
  assert.equal(porDefecto(lista, [])?.id, 2);
  assert.equal(porDefecto([], []), null);
});
