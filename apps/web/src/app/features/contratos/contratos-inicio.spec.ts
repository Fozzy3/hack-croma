import { alerta, asignacion, factura, gasto } from '../../../pruebas/datos';
import { Montaje, Rutas, accesibilidad, asentar, boton, falla, montar, texto, tocar } from '../../../pruebas/pruebas';
import { InicioPage } from '../inicio/inicio-page';
import { ContratosPage } from './contratos-page';

const varios: Rutas = {
  'GET /asignaciones': [asignacion(), asignacion({ id: 2, item: 'Carpas', estado: 'bloqueada', regla: 'C1' }), asignacion({ id: 3, item: 'Mercados' })],
  'GET /facturas': [factura({ id: 9, asignacionId: 3, estado: 'pagada', recibida: 80 })],
};
const nombres = (el: HTMLElement) => [...el.querySelectorAll('a.contrato')].map((a) => texto(a.querySelector('strong')));

async function buscar(m: Montaje<InicioPage>, frase: string): Promise<HTMLInputElement> {
  const campo = m.el.querySelector<HTMLInputElement>('[role=combobox]')!;
  campo.focus();
  campo.click();
  campo.value = frase;
  campo.dispatchEvent(new Event('input', { bubbles: true }));
  await asentar(m.f);
  return campo;
}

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
  await buscar(m, 'mercados');
  (m.el.querySelector('[role=option]') as HTMLElement).click();
  await asentar(m.f);
  expect(boton(m.el, 'Abrir').getAttribute('href')).toBe('/contrato/3');
  expect(m.el.querySelectorAll('.etapa.hecha')).toHaveLength(4);
});

it('R7: el contrato se busca por objeto, municipio o proveedor, sin tildes, y se elige con el teclado', async () => {
  const m = await montar(InicioPage, { rutas: gasto({ 'GET /asignaciones': [
    asignacion(), asignacion({ id: 2, item: 'Tejas', municipio: 'Quibdó, Chocó' }), asignacion({ id: 3, item: 'Tejas', municipio: 'Cali, Valle del Cauca' }),
  ] }) });
  const opciones = () => [...m.el.querySelectorAll('[role=option]')];
  const campo = await buscar(m, 'tejas');
  expect(opciones()).toHaveLength(2);
  expect(await accesibilidad(m.el.querySelector('.seguir')!)).toEqual([]);
  const tecla = async (key: string) => { campo.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true })); await asentar(m.f); };
  await tecla('ArrowDown');
  expect(campo.getAttribute('aria-activedescendant')).toBe(opciones()[1].id);
  await tecla('Escape');
  expect(opciones()).toHaveLength(0);
  expect(campo.value).toContain('Tanques de agua');
  await buscar(m, 'tejas choco');
  await tecla('Enter');
  expect(boton(m.el, 'Abrir').getAttribute('href')).toBe('/contrato/2');
  await buscar(m, 'zzz');
  expect(texto(m.el.querySelector('.seguir'))).toContain('Ningún contrato coincide');
  await tecla('Enter');
  expect(boton(m.el, 'Abrir').getAttribute('href')).toBe('/contrato/2');
});

it('R12: sin API la portada conserva las etapas y marca lo que le toca al cargo', async () => {
  const { el } = await montar(InicioPage, { cargo: 'supervisor' });
  expect(el.querySelectorAll('a.modulo').length).toBeGreaterThan(9);
  expect(el.querySelector('.seguir')).toBeNull();
  const mias = [...el.querySelectorAll('a.modulo')].filter((a) => a.querySelector('.modulo__rol')).map((a) => a.getAttribute('href'));
  expect(mias).toEqual(['/contratos', '/alertas']);
});
