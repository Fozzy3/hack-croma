import { TestBed } from '@angular/core/testing';

import { falla, preparar } from '../../pruebas/pruebas';
import { Api, apiError, rol } from './api';

it('R5: toda escritura viaja con el cargo elegido y la cookie de la sesión', async () => {
  const api = preparar({ 'POST /facturas/5/pagar': {} });
  rol.set('tesorero');
  await TestBed.inject(Api).post('/facturas/5/pagar', {});
  expect(api.pedidos).toEqual([expect.objectContaining({ rol: 'tesorero', conSesion: true, token: null, cuerpo: {} })]);
});

it('R10: la consulta manda sus parámetros y no declara cargo', async () => {
  const api = preparar({ 'GET /precios/ajustado': [] });
  await TestBed.inject(Api).get('/precios/ajustado', { item: 'Tanque & tapa', precio: 1600000 });
  expect(api.pedidos[0]).toMatchObject({ params: { item: 'Tanque & tapa', precio: '1600000' }, rol: null, conSesion: true });
});

it('R6: el expediente se pide como texto y con el cargo', async () => {
  const api = preparar({ 'GET /alertas/7/expediente.md': '# Expediente' });
  rol.set('supervisor');
  expect(await TestBed.inject(Api).textoConRol('/alertas/7/expediente.md')).toBe('# Expediente');
  expect(api.pedidos[0].rol).toBe('supervisor');
});

it('R10: si hay token guardado, va en lecturas, escrituras y borrados', async () => {
  const api = preparar({ 'GET /x': 1, 'POST /x': 1, 'DELETE /x': 1 });
  localStorage.setItem('apiToken', 'secreto');
  const a = TestBed.inject(Api);
  await a.get('/x');
  await a.post('/x', {});
  await a.delete('/x');
  expect(api.pedidos.map((p) => p.token)).toEqual(['secreto', 'secreto', 'secreto']);
});

it('R12: el error dice lo que respondió la API, o que no hubo respuesta', async () => {
  preparar({ 'GET /x': falla(409, { error: 'el rubro no alcanza' }), 'GET /y': falla(0, null) });
  const a = TestBed.inject(Api);
  expect(apiError(await a.get('/x').catch((e) => e))).toBe('el rubro no alcanza');
  expect(apiError(await a.get('/y').catch((e) => e))).toBe('no se pudo contactar la API');
  expect(apiError(new Error('algo'))).toBe('algo');
  expect(apiError(undefined)).toBe('error desconocido');
});
