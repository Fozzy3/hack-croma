import { alerta, asignacion, factura, gasto } from '../../../pruebas/datos';
import { Rutas, asentar, boton, falla, montar, texto, tocar } from '../../../pruebas/pruebas';
import { InicioPage } from '../inicio/inicio-page';
import { ContratosPage } from './contratos-page';

const varios: Rutas = {
  'GET /asignaciones': [asignacion(), asignacion({ id: 2, item: 'Carpas', estado: 'bloqueada', regla: 'C1' }), asignacion({ id: 3, item: 'Mercados' })],
  'GET /facturas': [factura({ id: 9, asignacionId: 3, estado: 'pagada', recibida: 80 })],
};
const nombres = (el: HTMLElement) => [...el.querySelectorAll('a.contrato')].map((a) => texto(a.querySelector('strong')));

it('R7: separa los contratos en curso, pagados y bloqueados', async () => {
  const m = await montar(ContratosPage, { rutas: gasto(varios) });
  expect([...m.el.querySelectorAll('[role=tab]')].map(texto)).toEqual(['En curso1', 'Pagados1', 'Bloqueados1']);
  expect(nombres(m.el)).toEqual(['Tanques de agua']);
  await tocar(m, /^Pagados/);
  expect(nombres(m.el)).toEqual(['Mercados']);
  await tocar(m, /^Bloqueados/);
  expect(nombres(m.el)).toEqual(['Carpas']);
});

it('R5: cada contrato dice qué le falta y a qué cargo le toca', async () => {
  const { el } = await montar(ContratosPage, { rutas: gasto({ 'GET /facturas': [factura()], 'GET /alertas': [alerta({ asignacionId: null, facturaId: 5 })] }) });
  expect(texto(el.querySelector('a.contrato .bad'))).toBe('Una alerta espera al supervisorSupervisor del contrato');
  expect(el.querySelector('a.contrato')!.getAttribute('href')).toBe('/contrato/1');
});

it('R7: al cambiar de pestaña vuelve a la primera página', async () => {
  const m = await montar(ContratosPage, { rutas: gasto({ 'GET /asignaciones': Array.from({ length: 12 }, (_, i) => asignacion({ id: i + 1 })) }) });
  await tocar(m, 'Página 2');
  expect(nombres(m.el)).toHaveLength(2);
  await tocar(m, /^Pagados/);
  await tocar(m, /^En curso/);
  expect(nombres(m.el)).toHaveLength(10);
});

it('R7: si no se pueden leer, no dice que no hay contratos', async () => {
  const { el } = await montar(ContratosPage, { rutas: gasto({ 'GET /asignaciones': falla(500) }) });
  expect(texto(el.querySelector('[role=alert]'))).toContain('No se pudieron leer los contratos');
  expect(texto(el)).not.toContain('No hay contratos');
});

it('R7: la portada sigue el primer contrato al que le falta algo, y se puede elegir otro', async () => {
  const m = await montar(InicioPage, { rutas: gasto({ ...varios, 'GET /asignaciones': [...(varios['GET /asignaciones'] as unknown[])].reverse() }), cargo: 'tesorero' });
  expect(boton(m.el, 'Abrir').getAttribute('href')).toBe('/contrato/1');
  expect([...m.el.querySelectorAll('.etapa__titulo h2')].map(texto)).toEqual(['Comprar', 'Entregar', 'Pagar', 'Rendir cuentas', 'Poner a prueba']);
  const elige = m.el.querySelector('select')!;
  elige.value = '3';
  elige.dispatchEvent(new Event('change'));
  await asentar(m.f);
  expect(boton(m.el, 'Abrir').getAttribute('href')).toBe('/contrato/3');
  expect(m.el.querySelectorAll('.etapa.hecha')).toHaveLength(4);
});

it('R12: sin API la portada conserva las etapas y marca lo que le toca al cargo', async () => {
  const { el } = await montar(InicioPage, { cargo: 'supervisor' });
  expect(el.querySelectorAll('a.modulo').length).toBeGreaterThan(9);
  expect(el.querySelector('.seguir')).toBeNull();
  const mias = [...el.querySelectorAll('a.modulo')].filter((a) => a.querySelector('.modulo__rol')).map((a) => a.getAttribute('href'));
  expect(mias).toEqual(['/contratos', '/alertas']);
});
