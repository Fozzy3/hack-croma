import { alerta, factura, gasto } from '../../../pruebas/datos';
import { Rutas, boton, falla, montar, texto, tocar } from '../../../pruebas/pruebas';
import { AlertasPage } from './alertas-page';
import { ProtegidoBanner } from './protegido-banner';

const abrir = (rutas: Rutas = {}, cargo = 'supervisor') => montar(AlertasPage, { rutas: gasto(rutas), cargo });

it('R6: separa las abiertas de las resueltas, con la decisión y su justificación', async () => {
  const m = await abrir({ 'GET /alertas': [alerta(), alerta({ id: 8, estado: 'liberada', motivo: 'justificado', justificacion: 'Tres cotizaciones' }),
    alerta({ id: 9, estado: 'confirmada', motivo: 'sin_soporte', justificacion: 'Nada' })] });
  expect([...m.el.querySelectorAll('[role=tab]')].slice(0, 2).map(texto)).toEqual(['Por resolver1', 'Resueltas2']);
  expect(m.el.querySelectorAll('app-alerta-abierta')).toHaveLength(1);
  const filas = [...m.el.querySelectorAll('#v-resueltas tbody tr')].map((f) => texto(f.children[1]));
  expect(filas).toEqual(['LiberadaJustificado por el contextoTres cotizaciones', 'RechazadaSin soporte que lo expliqueNada']);
});

it('R6: lleva al contrato, también cuando la alerta es de una factura', async () => {
  const { el } = await abrir({ 'GET /alertas': [alerta({ asignacionId: null, facturaId: 5 })], 'GET /facturas': [factura({ asignacionId: 3 })] });
  expect(boton(el, 'Ver el contrato').getAttribute('href')).toBe('/contrato/3');
});

it('R6: la precisión de cada regla sale de lo que decidieron las personas', async () => {
  const { el } = await abrir({ 'GET /alertas/precision': [
    { tipo: 'sobreprecio', confirmadas: 3, descartadas: 1, abiertas: 2, precision: 0.75, motivos: { falso_positivo: 1 } },
    { tipo: 'regla_nueva', confirmadas: 0, descartadas: 0, abiertas: 1, precision: null, motivos: {} },
  ] });
  const filas = [...el.querySelectorAll('#v-precision tbody tr')].map((f) => [...f.children].map(texto));
  expect(filas[0]).toEqual(['Posible sobreprecio', '3', '1', '2', '75 %', 'Falso positivo de la regla: 1']);
  expect(filas[1].slice(0, 5)).toEqual(['regla_nueva', '0', '0', '1', '—']);
});

it('R6: sin alertas lo dice; con error, también, y se puede reintentar', async () => {
  const m = await abrir({ 'GET /alertas': falla(500, { error: 'base caída' }) });
  expect(texto(m.el.querySelector('[role=alert]'))).toContain('No se pudieron leer las alertas: base caída.');
  expect(texto(m.el)).not.toContain('No hay alertas por resolver');
  m.api.rutas['GET /alertas'] = [];
  await tocar(m, 'Reintentar');
  expect(texto(m.el)).toContain('No hay alertas por resolver.');
  expect(m.el.querySelector('p[role=alert]')).toBeNull();
});

const protegido = { pesosProtegidos: 85_500_000, intentos: 1, bloqueos: 1, retenciones: 0, porRegla: [{ nombre: 'C1', intentos: 1, pesos: 85_500_000 }], porMunicipio: [], desde: null };

it('R7: el contador dice cuánta plata frenaron las reglas antes del giro', async () => {
  const { el } = await montar(ProtegidoBanner, { rutas: { 'GET /alertas/protegido': protegido } });
  expect(texto(el.querySelector('.protegido'))).toBe('$85,5 millones protegidos antes del giroen 1 intento frenado (1 bloqueado y 0 en revisión).');
});

it('R7: cada regla sale con su nombre, no con el código interno', async () => {
  const { el } = await montar(ProtegidoBanner, { rutas: { 'GET /alertas/protegido': { ...protegido, porRegla: [...protegido.porRegla, { nombre: 'sin_referencia', intentos: 2, pesos: 1_000_000 }] } } });
  expect(texto(el.querySelector('.reglas'))).toContain('Regla C1: 1');
  expect(texto(el.querySelector('.reglas'))).toContain('Sin precio de referencia: 2');
});

it('R7: sin intentos frenados o sin respuesta, el contador no inventa una cifra', async () => {
  const { f, el, api } = await montar(ProtegidoBanner, { rutas: { 'GET /alertas/protegido': { ...protegido, intentos: 0 } } });
  expect(texto(el)).toBe('');
  api.rutas = {};
  await f.componentInstance.cargar();
  expect(f.componentInstance.datos()).toBeNull();
});
