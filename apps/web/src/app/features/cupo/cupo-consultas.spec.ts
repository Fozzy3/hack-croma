import { cuadre, proveedor, rubro } from '../../../pruebas/datos';
import { asentar, boton, demorada, falla, llenar, montar, texto, tocar } from '../../../pruebas/pruebas';
import { Gasto } from '../../core/gasto';
import { CuadreEnFecha } from './cuadre-en-fecha';
import { LimiteReputacion } from './limite-reputacion';
import { PrecioGeografico } from './precio-geografico';

const foto = (x = {}) => ({
  fecha: '', exacto: true, nota: null, cuadre: cuadre({ rubros: [rubro({ excedente: 60_000_000 })] }),
  actores: [{ id: 1, nombre: 'Alcaldía', tipo: 'publico', comprometido: 10, asignado: 4, saldo: 6 }], ultimoBloque: { id: 9, hash: 'abcdef0123456789', en: '' }, ...x,
});

it('R7: muestra el cuadre de cualquier fecha sin cambiar el de hoy', async () => {
  const m = await montar(CuadreEnFecha, { rutas: { 'GET /cupo/cuadre': foto({ exacto: false, nota: 'Antes de la historia.' }) } });
  m.f.componentInstance.fecha.set('2026-12-12T10:30');
  await tocar(m, 'Ver');
  expect(m.api.pedidos).toEqual([expect.objectContaining({ metodo: 'GET', params: { fecha: '2026-12-12T10:30' } })]);
  expect(texto(m.el.querySelector('[role=status]'))).toBe('Así estaba el 12 de diciembre de 2026, 10:30. Bloque #9 (abcdef012345…).Antes de la historia.');
  expect(texto(m.el.querySelector('tbody .bad'))).toBe('Excedido en $ 60.000.000');
  await tocar(m, 'Cerrar');
  expect(m.el.querySelector('table')).toBeNull();
});

it('R7: si no se puede reconstruir, quita la foto anterior y lo dice', async () => {
  const m = await montar(CuadreEnFecha, { rutas: { 'GET /cupo/cuadre': foto() } });
  await tocar(m, 'Ver');
  m.api.rutas['GET /cupo/cuadre'] = falla(400, { error: 'fecha futura' });
  await tocar(m, 'Ver');
  expect(m.el.querySelector('table')).toBeNull();
  expect(texto(m.el.querySelector('[role=alert]'))).toBe('No se pudo reconstruir: fecha futura.');
});

const ajustado = (municipio: string, sobreprecio: boolean) => ({
  item: 'x', unidad: 'unidad', fuente: 'Escrita a mano', base: 1_000_000, ajustada: 1_000_000, umbral: 1_300_000, desviacionPct: sobreprecio ? 60 : -4, sobreprecio,
  factor: { municipio, departamento: 'D', factor: 1.4, tramo: 'lejos', razon: 'Queda lejos' },
});

it('R4: el mismo precio es sobreprecio en un municipio y en otro no', async () => {
  const m = await montar(PrecioGeografico, { rutas: { 'GET /precios/ajustado': (p: { params: Record<string, string> }) => ajustado(p.params['municipio'], p.params['municipio'].startsWith('Cali')) } });
  await tocar(m, 'Comparar');
  expect(m.api.pedidos[0].params).toEqual({ item: 'Tanque de agua 1000 litros', unidad: 'unidad', municipio: 'Cali, Valle del Cauca', precio: '1600000', base: '1000000' });
  expect([...m.el.querySelectorAll('.veredicto')].map(texto)).toEqual(['Sobreprecio: va a revisión', 'Dentro de la banda: pasa']);
  expect([...m.el.querySelectorAll('.factor')].map(texto)).toEqual(['×1,40 lejos', '×1,40 lejos']);
});

it('R4: un precio ambiguo no se compara; sin base, no se manda', async () => {
  const m = await montar(PrecioGeografico, { rutas: { 'GET /precios/ajustado': ajustado('Cali', false) } });
  await llenar(m, { precio: '1,5' });
  await tocar(m, 'Comparar');
  expect(texto(m.el.querySelector('[role=alert]'))).toContain('pesos enteros');
  expect(m.api.pedidos).toEqual([]);
  await llenar(m, { precio: '1.000', base: '' });
  await tocar(m, 'Comparar');
  expect(m.api.pedidos[0].params).not.toHaveProperty('base');
});

const limite = async (r: unknown, valor: number | null = 90) => {
  const m = await montar(LimiteReputacion, { rutas: { 'GET /proveedores/999000001/reputacion': r }, entradas: { proveedorId: '1', valor } });
  m.f.debugElement.injector.get(Gasto).proveedores.set([proveedor()]);
  await asentar(m.f);
  return m;
};

it('R4: al elegir proveedor dice si la comunidad le bajó el cupo y por cuánto se pasa (P3)', async () => {
  const { el } = await limite({ puntaje: 62, base: 100, maximo: 50 });
  expect(texto(el)).toContain('Reputación 62/100. Cupo máximo: $ 100 $ 50. Este contrato lo pasa en $ 40.');
  expect(boton(el, 'Ver la curva').getAttribute('href')).toBe('/proveedores');
});

it('R4: sin recorte, o si no se pudo leer, no muestra nada', async () => {
  expect(texto((await limite({ puntaje: 95, base: 100, maximo: null })).el)).toBe('');
});

it('R4: si cambian de proveedor antes de que conteste, no se queda el límite del anterior', async () => {
  const lenta = demorada<unknown>();
  const m = await montar(LimiteReputacion, { rutas: { 'GET /proveedores/999000001/reputacion': lenta.promesa, 'GET /proveedores/2/reputacion': { maximo: null } }, entradas: { proveedorId: '1', valor: 90 } });
  m.f.debugElement.injector.get(Gasto).proveedores.set([proveedor(), proveedor({ id: 2, nit: '2' })]);
  await asentar(m.f);
  m.f.componentRef.setInput('proveedorId', '2');
  await asentar(m.f);
  lenta.llegar({ puntaje: 62, base: 100, maximo: 50 });
  await asentar(m.f);
  expect(texto(m.el)).toBe('');
});
