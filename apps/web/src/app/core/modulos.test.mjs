import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

import { ETAPAS } from './modulos.ts';

const texto = readFileSync(new URL('../app.routes.ts', import.meta.url), 'utf8');
const rutas = [...texto.matchAll(/path: '([\w-]+)'/g)].map((m) => m[1]).filter((r) => r !== 'inicio').sort();
const modulos = ETAPAS.flatMap((e) => e.modulos);

test('la portada y el menú tienen todas las pantallas, una sola vez', () => {
  assert.deepEqual(modulos.map((m) => m.ruta.slice(1)).sort(), rutas);
});

test('las etapas siguen el orden del gasto y solo «Poner a prueba» va fuera del proceso', () => {
  assert.deepEqual(ETAPAS.map((e) => e.nombre), ['Comprar', 'Entregar', 'Pagar', 'Rendir cuentas', 'Poner a prueba']);
  assert.deepEqual(ETAPAS.filter((e) => e.aparte).map((e) => e.nombre), ['Poner a prueba']);
});

test('cada módulo dice lo que hace en una frase corta', () => {
  for (const m of modulos) assert.ok(m.frase.endsWith('.') && m.frase.length <= 75, `${m.nombre}: ${m.frase.length}`);
});
