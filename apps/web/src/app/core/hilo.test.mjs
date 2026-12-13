import assert from 'node:assert/strict';
import { test } from 'node:test';

import { alertasDe, facturaQueManda, hilo, sigue, enEtapas } from './hilo.ts';

const a = (x = {}) => ({ id: 1, estado: 'aceptada', ...x });
const f = (x = {}) => ({ id: 1, asignacionId: 1, estado: 'registrada', cantidad: 80, recibida: 0, pendientes: [], ...x });
const alerta = (x = {}) => ({ id: 1, estado: 'abierta', asignacionId: null, facturaId: null, ...x });
const falta = (motivo) => [{ motivo, responsable: 'supervisor', dias: 0 }];
const estados = (...args) => hilo(...args).map((p) => p.estado).join(' ');

test('un contrato aceptado espera su factura, y la registra el ordenador', () => {
  assert.equal(estados(a(), undefined, []), 'hecho aqui falta falta falta falta');
  assert.equal(sigue(hilo(a(), undefined, [])).rol, 'ordenador');
});

test('un contrato bloqueado se queda en el primer paso; en revisión lo decide el supervisor', () => {
  const bloqueado = hilo(a({ estado: 'bloqueada' }), undefined, []);
  assert.equal(bloqueado.map((p) => p.estado).join(' '), 'frenado falta falta falta falta falta');
  assert.equal(sigue(bloqueado).rol, undefined);
  assert.equal(sigue(hilo(a({ estado: 'revision' }), undefined, [])).rol, 'supervisor');
});

test('con factura sigue el recibido, y dice cuánto falta', () => {
  const paso = sigue(hilo(a(), f({ recibida: 10 }), []));
  assert.equal(paso.id, 'recibido');
  assert.equal(paso.texto, 'Faltan 70 de 80');
});

test('con el recibido completo sigue la llamada; si ya sonó, falta contestarla', () => {
  assert.equal(sigue(hilo(a(), f({ recibida: 80, pendientes: falta('Falta llamar a los beneficiarios') }), [])).id, 'llamada');
  assert.equal(sigue(hilo(a(), f({ recibida: 80, pendientes: falta('Falta que conteste 1 beneficiario') }), [])).id, 'llamada');
});

test('sin pendientes sigue el pago, y lo hace el tesorero', () => {
  const pasos = hilo(a(), f({ recibida: 80 }), []);
  assert.equal(pasos.map((p) => p.estado).join(' '), 'hecho hecho hecho hecho aqui falta');
  assert.equal(sigue(pasos).rol, 'tesorero');
});

test('una alerta frena donde apareció: antes del recibido, la factura; después, la llamada', () => {
  const abierta = [alerta({ facturaId: 1 })];
  assert.equal(estados(a(), f(), abierta), 'hecho frenado falta falta falta falta');
  assert.equal(estados(a(), f({ recibida: 80 }), abierta), 'hecho hecho hecho frenado falta falta');
  assert.equal(sigue(hilo(a(), f({ recibida: 80 }), [alerta({ facturaId: 1, estado: 'liberada' })])).id, 'pago');
});

test('una factura bloqueada o rechazada pide otra', () => {
  for (const estado of ['bloqueada', 'rechazada']) {
    const paso = sigue(hilo(a(), f({ estado }), []));
    assert.deepEqual([paso.id, paso.estado, paso.rol], ['factura', 'frenado', 'ordenador']);
  }
});

test('pagada: todo hecho y nada sigue', () => {
  const pasos = hilo(a(), f({ estado: 'pagada', recibida: 80 }), []);
  assert.ok(pasos.every((p) => p.estado === 'hecho'));
  assert.equal(sigue(pasos), undefined);
});

test('de varias facturas manda la abierta, y no se mezclan contratos', () => {
  const lista = [f({ id: 3, estado: 'bloqueada' }), f({ id: 2, estado: 'pagada' }), f({ id: 1 }), f({ id: 9, asignacionId: 2 })];
  assert.equal(facturaQueManda(1, lista).id, 1);
  assert.equal(facturaQueManda(1, [f({ id: 3, estado: 'bloqueada' }), f({ id: 2, estado: 'pagada' })]).id, 2);
  assert.equal(facturaQueManda(7, lista), undefined);
});

test('las alertas de un contrato son las suyas y las de su factura, solo abiertas', () => {
  const todas = [alerta({ id: 1, asignacionId: 1 }), alerta({ id: 2, facturaId: 5 }), alerta({ id: 3, facturaId: 6 }), alerta({ id: 4, asignacionId: 1, estado: 'liberada' })];
  assert.deepEqual(alertasDe(1, 5, todas).map((x) => x.id), [1, 2]);
});

test('la portada resume los seis pasos en cuatro etapas', () => {
  const paso = (id, estado, texto = '') => ({ id, nombre: id, estado, texto });
  const en = (i, estado) => ['contrato', 'factura', 'recibido', 'llamada', 'pago', 'sello']
    .map((id, n) => paso(id, n < i ? 'hecho' : n > i ? 'falta' : estado, n === i ? 'lo que sigue' : ''));
  const estados = (pasos) => enEtapas(pasos).map((e) => e.estado);

  assert.deepEqual(estados(en(0, 'frenado')), ['frenado', 'falta', 'falta', 'falta']);
  assert.deepEqual(estados(en(1, 'aqui')), ['hecho', 'aqui', 'falta', 'falta']);
  assert.deepEqual(estados(en(3, 'frenado')), ['hecho', 'frenado', 'falta', 'falta']);
  assert.deepEqual(estados(en(4, 'aqui')), ['hecho', 'hecho', 'aqui', 'falta']);
  assert.deepEqual(estados(en(6)), ['hecho', 'hecho', 'hecho', 'hecho']);
  assert.equal(enEtapas(en(3, 'frenado'))[1].texto, 'lo que sigue');
});
