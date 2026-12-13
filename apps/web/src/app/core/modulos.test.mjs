import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

import { ETAPAS, MENU, moduloDe, pantallaDe } from './modulos.ts';

// /ciudadania es de quien recibe la ayuda: no es una pantalla de la entidad y no lleva menú.
const texto = readFileSync(new URL('../app.routes.ts', import.meta.url), 'utf8');
const rutas = [...texto.matchAll(/path: '([\w-]+)',\n\s+title/g)].map((m) => `/${m[1]}`).filter((r) => r !== '/inicio' && r !== '/ciudadania').sort();

test('cada pantalla está una sola vez en el menú y una sola vez en la portada', () => {
  assert.deepEqual(MENU.flatMap((m) => m.pantallas.map((p) => p.ruta)).sort(), rutas);
  assert.deepEqual(ETAPAS.flatMap((e) => e.pantallas.map((p) => p.ruta)).sort(), rutas);
});

test('el menú tiene siete entradas y la primera son los contratos', () => {
  assert.equal(MENU.length, 7);
  assert.equal(MENU[0].pantallas[0].ruta, '/contratos');
});

test('el contrato abierto pertenece a Contratos; la portada y una ruta pública, a ninguno', () => {
  assert.equal(moduloDe('/contrato/4')?.nombre, 'Contratos');
  assert.equal(moduloDe('/colusion?tab=red')?.nombre, 'Proveedores');
  assert.equal(moduloDe('/inicio'), undefined);
  assert.equal(moduloDe('/confirmar/abc'), undefined);
});

test('la ayuda sabe en qué pantalla está, también en la portada y dentro de un contrato', () => {
  assert.equal(pantallaDe('/inicio').nombre, 'Inicio');
  assert.equal(pantallaDe('/contrato/4').nombre, 'Contrato');
  assert.equal(pantallaDe('/cadena?contrato=2').nombre, 'Auditoría');
  for (const r of rutas) assert.ok(pantallaDe(r).ayuda, r);
});
