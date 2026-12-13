import { alerta, asignacion, gasto } from '../../../pruebas/datos';
import { Rutas, accesibilidad, asentar, boton, buscarBoton, demorada, falla, montar, texto, tocar } from '../../../pruebas/pruebas';
import { GeoPage } from './geo-page';
import { TresW, TresWCapa } from './tres-w';

const secop = (x = {}) => ({ id_contrato: 'CO1', entidad: 'Gobernación', proveedor: 'Obras S.A.', objeto: 'Vía', valor: 90_000_000, municipio: 'PEREIRA', departamento: 'RISARALDA', fecha_firma: '2026-08-20T00:00:00', url: 'https://secop/1', ...x });
const tresw = (x: Partial<TresW['municipios'][number]> = {}): TresW => ({ desde: null, hasta: null, rubro: null, ventanaDias: 30, municipios: [{
  municipio: 'Pereira', departamento: 'Risaralda', lat: 4.8, lon: -75.7, actores: ['Alcaldía', 'ONG'], valor: 5, asignaciones: 1, entregas: '<5', desde: null, hasta: null,
  actividades: [{ quien: 'Alcaldía', tipoActor: 'publico', fuente: 'asignacion', que: 'Agua', item: 'Tanques', cantidad: 80, unidad: 'unidad', valor: 80_000_000, registros: 1, enRevision: 1, desde: '2026-09-01', hasta: '2026-09-01' },
    { quien: 'ONG', tipoActor: 'ong', fuente: 'entrega', que: 'mercado', item: '', cantidad: '<5', unidad: null, valor: null, registros: 1, enRevision: 0, desde: null, hasta: null }],
  duplicadas: [{ rubro: 'Agua', actorPrevio: 'Alcaldía', asignacionPrevia: 1, itemPrevio: 'Tanques', diaPrevio: '2026-09-01', actor: 'ONG', asignacion: 2, item: 'Tanque', dia: '2026-09-04', dias: 3, alertaId: 7 }], ...x }] });

const abrir = (rutas: Rutas = {}) => {
  // Sin animación: en jsdom el mapa mide cero y Leaflet no puede calcular el vuelo.
  vi.stubGlobal('matchMedia', () => ({ matches: true, addEventListener: () => undefined }));
  vi.stubGlobal('fetch', vi.fn().mockImplementation(() => Promise.resolve(Response.json([['Pereira', 'Risaralda', 4.81, -75.7], ['Cali', 'Valle del Cauca', 3.44, -76.52]]))));
  return montar(GeoPage, { rutas: gasto({ 'GET /analisis/sismo': { contratos: [] }, 'GET /geo/3w': tresw(), 'GET /beneficiarios/cobertura': [], 'GET /beneficiarios/alertas': [], 'GET /veeduria/municipios': [], ...rutas }) });
};
const lugares = (el: HTMLElement) => [...el.querySelectorAll('.lugares .lugar')].map(texto);

it('R9: ubica los contratos por municipio y los separa por fuente', async () => {
  const { el } = await abrir({
    'GET /asignaciones': [asignacion(), asignacion({ id: 2, municipio: 'Cali, Valle del Cauca', valor: 10_000_000 }), asignacion({ id: 3, estado: 'bloqueada', valor: 999_000_000 })],
    'GET /analisis/sismo': { contratos: [secop(), secop({ id_contrato: 'CO2', municipio: null, departamento: null })] },
  });
  expect(lugares(el)[0], 'lo bloqueado no cuenta como contratado').toMatch(/^Pereira Risaralda.*170/);
  expect(lugares(el)).toHaveLength(2);
  expect(texto(el.querySelector('.pie-panel')), 'lo que no se pudo ubicar se dice').toBe('1 contrato sin ubicar');
  expect(await accesibilidad(el.querySelector('.panel')!)).toEqual([]);
});

it('R9: una alerta abierta se ve en el mapa y se puede filtrar', async () => {
  const m = await abrir({ 'GET /asignaciones': [asignacion(), asignacion({ id: 2, municipio: 'Cali, Valle del Cauca' })], 'GET /alertas': [alerta()] });
  expect(lugares(m.el).filter((l) => l.includes('Con alerta abierta'))).toHaveLength(1);
  await tocar(m, 'Solo con alerta');
  expect(lugares(m.el)).toHaveLength(1);
});

it('R9: elegir un municipio filtra cifras y tablas, y se puede quitar', async () => {
  const m = await abrir({ 'GET /asignaciones': [asignacion(), asignacion({ id: 2, municipio: 'Cali, Valle del Cauca', item: 'Carpas' })] });
  m.el.querySelectorAll<HTMLButtonElement>('.lugar')[1].click();
  await asentar(m.f);
  expect(m.el.querySelectorAll('#v-contratos tbody tr')).toHaveLength(1);
  await tocar(m, 'Ver todos los municipios');
  expect(m.el.querySelectorAll('#v-contratos tbody tr')).toHaveLength(2);
});

it('R9: si SECOP no responde, la plataforma se sigue viendo y se dice', async () => {
  const { el } = await abrir({ 'GET /analisis/sismo': falla(503) });
  expect([...el.querySelectorAll('.cifras dd')].map(texto)).toEqual([expect.stringContaining('1 contrato'), 'Sin conexión']);
});

it('R9: trae todos los contratos de SECOP, por lotes', async () => {
  const { api } = await abrir({ 'GET /analisis/sismo': (p: { params: Record<string, string> }) => ({ contratos: Array.from({ length: p.params['offset'] === '0' ? 200 : 3 }, (_, i) => secop({ id_contrato: `${p.params['offset']}-${i}` })) }) });
  expect(api.pedidos.filter((p) => p.ruta === '/analisis/sismo').map((p) => p.params['offset'])).toEqual(['0', '200']);
});

it('R9: salir del mapa antes de que contesten los reportes no deja errores', async () => {
  const reportes = demorada<unknown>();
  const sueltos: unknown[] = [];
  const oir = (e: unknown) => sueltos.push(e);
  process.on('unhandledRejection', oir);
  const m = await abrir({ 'GET /veeduria/municipios': reportes.promesa });
  m.f.destroy();
  reportes.llegar([{ municipio: 'Pereira', departamento: 'Risaralda', lat: 4.8, lon: -75.7, reportes: 8, vecinos: 8, tipos: {}, ultimo: '', verificado: false }]);
  await new Promise((listo) => setTimeout(listo, 30));
  process.off('unhandledRejection', oir);
  expect(sueltos).toEqual([]);
});

it('R9: los reportes ciudadanos van como capa aparte, sin verificar, y se apagan', async () => {
  const m = await abrir({ 'GET /veeduria/municipios': [{ municipio: 'Pereira', departamento: 'Risaralda', lat: 4.8, lon: -75.7, reportes: '<5', vecinos: '<5', tipos: { no_llego: '<5' }, ultimo: '', verificado: false }] });
  expect(texto(m.el.querySelector('.leaflet-bottom.leaflet-right'))).toContain('Reporte ciudadano, sin verificar: al menos');
  await tocar(m, 'Reportes sin verificar');
  expect(boton(m.el, 'Reportes sin verificar').getAttribute('aria-pressed')).toBe('false');
});

it('R9: sin reportes no hay capa de reportes', async () => {
  expect(buscarBoton((await abrir()).el, 'Reportes sin verificar')).toBeUndefined();
});

describe('quién hace qué', () => {
  it('R9: dice quién, qué, cuánto y cuándo, y las compras duplicadas entre actores', async () => {
    const { el } = await montar(TresWCapa, { rutas: { 'GET /geo/3w': tresw() } });
    expect([...el.querySelectorAll('tbody tr')].map((f) => [...f.children].map(texto))).toEqual([
      ['PereiraRisaralda', 'AlcaldíaPúblico', 'Tanques Rubro Agua · 1 en revisión', expect.stringMatching(/^80 unidad .*80/), '1 de sept de 2026'],
      ['PereiraRisaralda', 'ONGONG', 'Entrega reportada de mercado', '<5', 'Sin fecha']]);
    expect(texto(el.querySelector('.duplicadas'))).toContain('Compra duplicada en Pereira, Risaralda (rubro Agua): Alcaldía contrató «Tanques»');
    expect(texto(el.querySelector('.duplicadas'))).toContain('3 días después');
  });

  it('R9: los filtros viajan a la API, y una respuesta vieja no tapa la del filtro nuevo', async () => {
    const todo = demorada<TresW>();
    const m = await montar(TresWCapa, { rutas: { 'GET /geo/3w': (p: { params: Record<string, string> }) => (p.params['desde'] ? tresw({ municipio: 'Cali' }) : todo.promesa) } });
    m.f.componentInstance.filtroDesde.set('2026-09-01');
    await asentar(m.f);
    expect(m.api.pedidos.at(-1)!.params).toEqual({ desde: '2026-09-01' });
    todo.llegar(tresw());
    await asentar(m.f);
    expect(texto(m.el.querySelector('tbody td'))).toContain('Cali');
  });
});
