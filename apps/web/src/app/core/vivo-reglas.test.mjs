// node --test src/app/core/vivo-reglas.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { espera, leToca, leer, urlVivo } from './vivo-reglas.ts';

test('la URL del socket sale de la de la API', () => {
  assert.equal(urlVivo('https://api.kupo.example'), 'wss://api.kupo.example/vivo');
  assert.equal(urlVivo('http://localhost:8080'), 'ws://localhost:8080/vivo');
  assert.equal(urlVivo('http://192.168.1.5:8080/'), 'ws://192.168.1.5:8080/vivo');
});

test('la espera crece, tiene tope y lleva azar', () => {
  assert.equal(espera(0, 0), 500);
  assert.equal(espera(0, 1), 1000);
  assert.equal(espera(3, 1), 8000);
  assert.equal(espera(20, 1), 30000);
  assert.equal(espera(20, 0), 15000);
});

test('cada pantalla oye solo sus áreas', () => {
  assert.equal(leToca(['cupo', 'alertas'], 'cupo'), true);
  assert.equal(leToca(['cupo'], 'facturas'), false);
  assert.equal(leToca('*', 'cadena'), true);
  assert.equal(leToca('*', undefined), false);
});

test('solo entiende sus mensajes', () => {
  assert.deepEqual(leer('{"tipo":"cambio","area":"cupo","bloque":3}'), { tipo: 'cambio', area: 'cupo', bloque: 3 });
  assert.deepEqual(leer('{"tipo":"ping"}'), { tipo: 'ping' });
  assert.equal(leer('{"tipo":"otro"}'), null);
  assert.equal(leer('no es json'), null);
  assert.equal(leer(new ArrayBuffer(2)), null);
});
