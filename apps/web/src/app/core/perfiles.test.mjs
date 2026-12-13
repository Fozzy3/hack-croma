import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

import { PERFILES } from './perfiles.ts';

const leer = (ruta) => readFileSync(new URL(ruta, import.meta.url), 'utf8');

test('los cargos de la web son los mismos que acepta la API, y en el mismo orden', () => {
  const api = leer('../../../../api/src/main/java/com/hackcroma/shared/Movimientos.java').match(/ROLES = List\.of\(([^)]*)\)/)[1];
  assert.deepEqual(Object.keys(PERFILES), [...api.matchAll(/"(\w+)"/g)].map((m) => m[1]));
});

test('cada cargo dice su nombre, qué hace y de qué norma sale', () => {
  for (const p of Object.values(PERFILES)) assert.ok(p.nombre && p.hace && p.titulo && p.resumen.endsWith('.') && p.norma && p.rutas.length);
});
