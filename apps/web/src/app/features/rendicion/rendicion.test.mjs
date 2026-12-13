// node --test src/app/features/rendicion/rendicion.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { filas } from './rendicion.ts';

test('aplana los hechos en filas legibles', () => {
  const f = filas({
    municipio: 'Pereira', divipola: '66001', reportes_ciudadanos: 3,
    plataforma: { contratos: 1, valor: 20000000, valor_texto: '20 millones de pesos' },
    secop: { disponible: false },
    alertas_abiertas: { total: 2, control_previo: [{ tipo: 'entrega_incompleta', abiertas: 2 }] },
    cobertura_ayuda: null,
  });
  assert.deepEqual(f.map((x) => [x.etiqueta, x.valor]), [
    ['Divipola', '66001'],
    ['Reportes ciudadanos', '3'],
    ['Plataforma · contratos', '1'],
    ['Plataforma · valor', '20.000.000'],
    ['Plataforma · valor texto', '20 millones de pesos'],
    ['Secop · disponible', 'no'],
    ['Alertas abiertas · total', '2'],
    ['Alertas abiertas · control previo', 'entrega_incompleta: 2'],
    ['Cobertura ayuda', 'sin dato'],
  ]);
});
