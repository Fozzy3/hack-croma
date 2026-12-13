import { TestBed } from '@angular/core/testing';

import { asignacion, factura, gasto } from '../../../pruebas/datos';
import { Rutas, accesibilidad, boton, buscarBoton, falla, montar, texto, tocar } from '../../../pruebas/pruebas';
import { LedgerPage } from './ledger-page';

const bloque = (id: number, content = 'CONTRATO ACEPTADO #1 | rol ordenador') => ({ id, content, createdAt: '2026-12-01T10:00:00Z', prevHash: 'p', hash: `h${id}` });
const sello = (estado: string, x = {}) => ({ id: 3, bloqueId: 2, hashCadena: 'c'.repeat(64), hashSellado: 's', tsaUrl: 'https://tsa', selladoEn: '2026-12-01T10:00:00Z', verificacion: { estado, cadenaConfiable: false, detalle: 'no cuadra' }, ...x });
const abrir = (rutas: Rutas = {}, cargo = 'coordinador', entradas = {}) => montar(LedgerPage, { cargo, entradas, rutas: gasto({
  'GET /ledger': [bloque(1), bloque(2), bloque(3)], 'GET /ledger/verify': { valid: true, blocks: 3, brokenAt: null }, 'GET /cadena/sellos': [], ...rutas }) });

it('R8: al abrir verifica la cadena y muestra lo último primero', async () => {
  const { el } = await abrir();
  expect(texto(el.querySelector('[data-tour=verificar]'))).toBe('Cadena verificada · 3 bloques');
  expect([...el.querySelectorAll('tbody .bloque')].map(texto)).toEqual(['#3', '#2', '#1']);
  expect(await accesibilidad(el)).toEqual([]);
});

it('R8: si alguien edita un bloque, dice desde cuál y marca ese y los siguientes', async () => {
  const m = await abrir({ 'GET /ledger/verify': { valid: false, blocks: 3, brokenAt: 2 } });
  expect(texto(m.el.querySelector('[data-tour=verificar]'))).toBe('Cadena adulterada en el bloque #2');
  expect([...m.el.querySelectorAll('tbody .bloque .bad')].map(texto)).toEqual(['#3', '#2']);
  await tocar(m, 'Ver el bloque 1');
  expect(texto(m.el.querySelector('dialog'))).toContain('Estadoverificado');
  await tocar(m, 'Ver el bloque 2');
  expect(texto(m.el.querySelector('dialog'))).toContain('cadena rota desde el bloque #2');
});

it('R8: si no se pudo verificar no la da por buena, y al reintentar el aviso se va', async () => {
  const m = await abrir({ 'GET /ledger/verify': falla(0, null) });
  const insignia = () => m.el.querySelector<HTMLElement>('[data-tour=verificar]')!;
  expect(insignia().classList.contains('ok')).toBe(false);
  expect(texto(m.el.querySelector('[role=alert]'))).toBe('No se pudo verificar: no se pudo contactar la API');
  m.api.rutas['GET /ledger/verify'] = { valid: true, blocks: 3, brokenAt: null };
  await tocar(m, 'Verificar cadena');
  expect(insignia().classList.contains('ok')).toBe(true);
  expect(m.el.querySelector('[role=alert]')).toBeNull();
});

it('R8: si la cadena no se pudo leer, el mismo botón la vuelve a traer', async () => {
  const m = await abrir({ 'GET /ledger': falla(500) });
  expect(texto(m.el.querySelector('[role=alert]'))).toContain('No se pudo leer la cadena');
  m.api.rutas['GET /ledger'] = [bloque(1)];
  await tocar(m, 'Verificar cadena');
  expect(m.el.querySelectorAll('tbody tr')).toHaveLength(1);
});

it('R8: desde un contrato solo salen sus movimientos y los de sus facturas', async () => {
  const { el } = await abrir({
    'GET /asignaciones': [asignacion()], 'GET /facturas': [factura({ id: 5, asignacionId: 1 }), factura({ id: 6, asignacionId: 2 })],
    'GET /ledger': [bloque(1, 'asignacion 1 aceptada'), bloque(2, 'asignacion 2 aceptada'), bloque(3, 'asignacion 11 aceptada')],
  }, 'coordinador', { contrato: '1' });
  expect(texto(el.querySelector('.lead a'))).toBe('Tanques de agua');
  expect([...el.querySelectorAll('tbody .bloque')].map(texto), 'el 11 no es el 1').not.toContain('#3');
});

it.each([
  ['verificado', { cadenaConfiable: true }, 'Verificado: firma y cadena de certificados'], ['verificado', {}, 'Verificado: sella nuestro hash y la firma de la TSA cuadra'],
  ['sin_verificar_firma', {}, 'Sella nuestro hash; la firma no se pudo comprobar aquí'], ['invalido', {}, 'No verifica: no cuadra'],
])('R8: el testigo externo %s dice exactamente qué se comprobó', async (estado, x, dice) => {
  const s = sello(estado);
  const { el } = await abrir({ 'GET /cadena/sellos': [{ ...s, verificacion: { ...s.verificacion, ...x } }] });
  expect(texto(el.querySelector('#v-testigo [role=status]'))).toBe(dice);
  expect(boton(el, 'Descargar sello-3.tsr').getAttribute('href')).toBe('http://localhost:8080/cadena/sellos/3/tsr');
});

it('R8: si la TSA no responde no inventa un sello; sella solo quien puede', async () => {
  const m = await abrir({ 'POST /cadena/sellos': falla(503, { error: 'la TSA no respondió' }) }, 'supervisor');
  await tocar(m, 'Sellar ahora');
  expect(texto(m.el.querySelector('#v-testigo'))).toContain('Todavía no hay sellos externos.la TSA no respondió');
  expect(boton(m.el, 'Sellar ahora').disabled).toBe(false);
  expect(buscarBoton((await reabrir()).el, 'Sellar ahora')).toBeUndefined();
});

const reabrir = async () => {
  TestBed.resetTestingModule();
  return abrir({}, 'tesorero');
};
