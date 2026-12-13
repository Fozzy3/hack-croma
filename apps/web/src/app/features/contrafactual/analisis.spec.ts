import { accesibilidad, falla, montar, texto, tocar } from '../../../pruebas/pruebas';
import { ObservacionPage } from '../observacion/observacion-page';
import { ContrafactualPage } from './contrafactual-page';

const totales = { contratos: 10, valor: 1_000_000_000, facturado: 0, pagado: 5_000_000, contratos_con_pagos: 2 };
const contrafactual = (x = {}) => ({
  corte: '2026-12-12', desde: '2026-08-10', universo: totales, retenidos: { ...totales, contratos: 4, fraccion_contratos: 0.4, fraccion_valor: null, con_dos_o_mas_causas: totales },
  por_causa: [{ causa: 'a', nombre: 'Precio alto', criterio: '', ...totales, solo_esta_causa: 1 }, { causa: 'b', nombre: 'Sin RUES', ...totales, contratos: 0 }], por_numero_de_causas: [],
  contratos: [{ id_contrato: 'CO1', entidad: null, departamento: 'Risaralda', municipio: null, fecha_firma: null, valor: 5, facturado: 0, pagado: 0, primer_pago: null, url: 'javascript:alert(1)', causas: ['a', 'z'] }],
  no_aplicadas: [{ regla: 'C1', motivo: 'SECOP no trae el cupo' }], metodologia: 'm', fuentes: [{ tabla: 'secop2', fuente: 'x', fecha_corte: '2026-12-11' }], calculado_en: '2026-12-12T10:00:00Z', ...x });

it('R10: dice cuánto se habría retenido, con qué corte y qué no se pudo aplicar', async () => {
  const { el, api } = await montar(ContrafactualPage, { rutas: { 'GET /analisis/contrafactual': contrafactual() } });
  expect(api.pedidos[0].params['corte']).toMatch(/^\d{4}-\d\d-\d\d$/);
  expect(texto(el.querySelector('.lead'))).toContain('Una retención no es una acusación.');
  expect(texto(el.querySelector('.cifras'))).toContain('4de 10 contratos (40 %)');
  expect(texto(el.querySelector('.cifras')), 'lo que no hay se dice, no se inventa').toContain('sin dato de');
  expect(texto(el.querySelector('#v-causas'))).toContain('Sin casos: Sin RUES.');
  expect(texto(el.querySelector('#v-metodo'))).toContain('C1. SECOP no trae el cupo');
  expect(texto(el.querySelector('#v-metodo'))).toContain('secop2 2026-12-11.');
  expect(await accesibilidad(el)).toEqual([]);
});

it('R10: un contrato sin datos sale como sin dato, y solo enlaza a https', async () => {
  const { el } = await montar(ContrafactualPage, { rutas: { 'GET /analisis/contrafactual': contrafactual() } });
  expect([...el.querySelectorAll('tbody td')].map(texto)).toEqual(['CO1 Firmado el sin fecha', 'Sin dato', 'Sin municipioRisaralda', expect.any(String), '—', 'Precio altoz']);
  expect(el.querySelector('tbody a')).toBeNull();
});

it('R10: si no se puede calcular no deja cifras viejas en pantalla', async () => {
  const m = await montar(ContrafactualPage, { rutas: { 'GET /analisis/contrafactual': contrafactual() } });
  m.api.rutas = { 'GET /analisis/contrafactual': falla(503, { error: 'sin warehouse' }) };
  m.f.componentInstance.elegir('2026-09-01');
  await tocar(m, 'Calcular');
  expect(m.api.pedidos.at(-1)!.params).toEqual({ corte: '2026-09-01' });
  expect(texto(m.el.querySelector('[role=alert]'))).toBe('No se pudo calcular: sin warehouse.');
  expect(m.el.querySelector('.cifras')).toBeNull();
});

const observacion = (x = {}) => ({
  etiqueta: '', departamento: null, desde: '2026-08-10', hasta: '2026-12-12', fraccionamiento_grupos: 50, anno_concentracion_entidad: 2026, control_preventivo: [], metodologia: 'm', tiempos_ms: {}, calculado_en: '2026-12-12T10:00:00Z',
  fraccionamiento: [{ nit_entidad: '1', entidad: 'Alcaldía', departamento: 'R', municipio: 'P', doc_proveedor: '9', proveedor: null, clase: null, mes: '2026-09-01', modalidad: null, contratos: 5, valor_total: 10, valor_max: 3, primera_firma: '2026-09-01', ultima_firma: '2026-09-10', ids_contrato: [], url: null }],
  concentracion_entidad: [{ nit_entidad: '1', entidad: null, departamento: 'R', municipio: 'P', anno: 2026, proveedores: 3, total: 10, hhi: 5200, share_top1: 0.7 }],
  concentracion_municipio: [], ...x });

it('R10: las señales de SECOP no son acusaciones y dicen «sin dato» donde falta', async () => {
  const { el } = await montar(ObservacionPage, { rutas: { 'GET /analisis/observacion': observacion({ incompleto: 'Faltan municipios.' }) } });
  expect(texto(el.querySelector('.lead'))).toBe('Una señal no es una acusación.');
  expect(texto(el.querySelector('[role=alert]'))).toBe('Faltan municipios.');
  expect(texto(el.querySelector('#v-frac tbody tr'))).toContain('Sin nombreNIT 9');
  expect(texto(el.querySelector('#v-frac'))).toContain('en 9 días');
  expect(texto(el.querySelector('#v-frac'))).toContain('Los 1 con más contratos, de 50.');
  expect(texto(el.querySelector('#v-ent tbody tr'))).toContain('extremadamente concentrado');
  expect(texto(el.querySelector('#v-ent tbody tr'))).toContain('Sin dato');
  expect(await accesibilidad(el)).toEqual([]);
});

it('R10: filtra por departamento y, si falla, lo dice sin dejar lo anterior', async () => {
  const m = await montar(ObservacionPage, { rutas: { 'GET /analisis/observacion': observacion() } });
  m.f.componentInstance.departamento.set(' Risaralda ');
  m.api.rutas = { 'GET /analisis/observacion': falla(500) };
  await tocar(m, 'Ver señales');
  expect(m.api.pedidos.at(-1)!.params).toEqual({ limit: '20', departamento: 'Risaralda' });
  expect(texto(m.el.querySelector('[role=alert]'))).toContain('No se pudo leer');
  expect(m.el.querySelector('table')).toBeNull();
});
