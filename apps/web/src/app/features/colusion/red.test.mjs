// node --test src/app/features/colusion/red.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { acomodar, etiqueta, soloCotizan } from './red.ts';

const nodo = (nit, nivel) => ({ nit, razonSocial: `Empresa ${nit}`, nivel, matricula: null, ciiu: null, actividad: null, fuente: 'x', banderas: [] });
const ANILLO = {
  raiz: '1',
  nodos: [nodo('1', 0), nodo('2', 1), nodo('8', 1), nodo('7', 2)],
  aristas: [
    { origen: '1', destino: '2', vinculos: [{ tipo: 'mismo_representante', evidencia: '' }] },
    { origen: '2', destino: '7', vinculos: [{ tipo: 'socio_comun', evidencia: '' }] },
    { origen: '7', destino: '8', vinculos: [{ tipo: 'misma_direccion', evidencia: '' }] },
    { origen: '1', destino: '8', vinculos: [{ tipo: 'mismo_telefono', evidencia: '' }] },
  ],
};

test('el acomodo queda dentro del marco, sin nodos encimados, y es el mismo cada vez', () => {
  const puntos = acomodar(ANILLO, 100, 80, 12);
  assert.equal(puntos.length, 4);
  for (const p of puntos) {
    assert.ok(p.x >= 12 && p.x <= 88, `x fuera: ${p.x}`);
    assert.ok(p.y >= 6 && p.y <= 74, `y fuera: ${p.y}`);
  }
  for (let i = 0; i < puntos.length; i++) {
    for (let j = i + 1; j < puntos.length; j++) {
      assert.ok(Math.hypot(puntos[i].x - puntos[j].x, puntos[i].y - puntos[j].y) > 10, 'nodos encimados');
    }
  }
  assert.deepEqual(acomodar(ANILLO, 100, 80, 12), puntos);
});

test('una red de una sola empresa la deja en el centro', () => {
  assert.deepEqual(acomodar({ raiz: '1', nodos: [nodo('1', 0)], aristas: [] }, 100, 80), [{ nit: '1', x: 50, y: 40 }]);
  assert.deepEqual(acomodar({ raiz: '1', nodos: [], aristas: [] }), []);
});

test('las etiquetas caben en un celular', () => {
  assert.equal(etiqueta({ nit: '999000001', razonSocial: 'Acueductos Ejemplo S.A.S.' }), 'Acueductos Ejemplo');
  assert.equal(etiqueta({ nit: '999000006', razonSocial: 'Suministros Veloces Ejemplo S.A.S.' }), 'Suministros Veloc…');
  assert.equal(etiqueta({ nit: '900000001', razonSocial: null }), 'NIT 900000001');
});

test('cotizar juntas no es un vínculo de registro', () => {
  assert.equal(soloCotizan({ origen: '1', destino: '2', vinculos: [{ tipo: 'cotizan_juntas', evidencia: '' }] }), true);
  assert.equal(soloCotizan(ANILLO.aristas[0]), false);
});
