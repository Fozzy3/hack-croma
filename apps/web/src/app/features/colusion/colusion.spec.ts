import { proveedor } from '../../../pruebas/datos';
import { Montaje, accesibilidad, asentar, boton, buscarBoton, falla, llenar, montar, texto, tocar } from '../../../pruebas/pruebas';
import { Modo } from '../../core/modo';
import { modo } from '../../core/sesion';
import { ColusionPage } from './colusion-page';
import { CotizacionesEditor } from './cotizaciones-editor';
import { Red } from './red';
import { RedProveedores } from './red-proveedores';

const comparacion = (x = {}) => ({
  id: 4, nivel: 'rojo', asignacionId: 12, huella: 'f'.repeat(64), creadaEn: '2026-12-01T10:00:00Z', proveedores: [{ nit: '1', razonSocial: 'A' }, { nit: '2', razonSocial: 'B' }],
  senales: [{ tipo: 'misma_direccion', proveedores: ['A', 'B'], evidencia: 'Calle 10 # 5-20' }, { tipo: 'texto_copiado', proveedores: ['A', 'B'], evidencia: '98 % igual' }], ...x,
});

/** «Comparar» también es una pestaña. */
const formulario = (m: Montaje<ColusionPage>) => ({ f: m.f, el: m.el.querySelector('form')! });

describe('comparar cotizaciones', () => {
  it('R6: compara la misma compra y muestra la evidencia de cada señal', async () => {
    const m = await montar(ColusionPage, { rutas: { 'GET /analisis/colusion': [], 'POST /analisis/colusion': comparacion() } });
    await tocar(m, 'Cargar ejemplo');
    m.api.rutas['GET /analisis/colusion'] = [comparacion()];
    await tocar(formulario(m), 'Comparar');
    const [enviada] = m.api.enviados('/analisis/colusion');
    expect((enviada.cuerpo as { nit: string; precios: unknown }[]).map((c) => [c.nit, c.precios])).toEqual([
      ['999000001', { 'Tanque 2.000 L': 1_100_000, Filtro: 120_000, Manguera: 45_000 }], ['999000002', { 'Tanque 2.000 L': 1_155_000, Filtro: 126_000, Manguera: 47_250 }]]);
    const resultado = m.el.querySelector('#v-comparar app-colusion-resultado')!;
    expect(texto(resultado)).toContain('Rojo: varias señales entre las mismas empresas');
    expect([...resultado.querySelectorAll('dl div')].map(texto)).toEqual(['Misma direcciónCalle 10 # 5-20', 'Texto copiado98 % igual']);
    expect(texto(resultado)).toContain('Son señales, no pruebas.');
    expect(texto(boton(m.el, /^Guardadas/))).toBe('Guardadas1');
    expect(await accesibilidad(m.el)).toEqual([]);
  });

  it('R6: con una sola cotización no compara y dice por qué; si la API falla, también', async () => {
    const m = await montar(ColusionPage, { rutas: { 'GET /analisis/colusion': falla(500), 'POST /analisis/colusion': falla(422, { error: 'precio inválido' }) } });
    expect(texto(m.el.querySelector('#v-guardadas [role=alert]'))).toContain('No se pudieron leer las comparaciones guardadas');
    await tocar(formulario(m), 'Comparar');
    expect(texto(m.el.querySelector('form [role=alert]'))).toBe('Se comparan entre 2 y 20 cotizaciones.');
    expect(m.api.enviados('/analisis/colusion')).toEqual([]);
    await tocar(m, 'Cargar ejemplo');
    await tocar(formulario(m), 'Comparar');
    expect(texto(m.el.querySelector('form [role=alert]'))).toBe('No se comparó: precio inválido.');
  });

  it('R6: verde no quiere decir que no haya acuerdo', async () => {
    const m = await montar(ColusionPage, { rutas: { 'GET /analisis/colusion': [comparacion({ nivel: 'verde', senales: [], asignacionId: null })] } });
    await tocar(m, 'Ver evidencia');
    expect(texto(m.el.querySelector('#v-guardadas app-colusion-resultado'))).toContain('No descarta un acuerdo.');
    await tocar(m, 'Ocultar');
    expect(m.el.querySelector('#v-guardadas app-colusion-resultado')).toBeNull();
  });

  it('R6: con datos reales no se ofrecen las empresas ficticias', async () => {
    modo.set({ modo: 'real' } as Modo);
    const { el } = await montar(ColusionPage, { rutas: { 'GET /analisis/colusion': [] }, entradas: { tab: 'red' } });
    expect(buscarBoton(el, 'Cargar ejemplo')).toBeUndefined();
    expect(buscarBoton(el, 'Ejemplo con empresas ficticias')).toBeUndefined();
  });
});

describe('editor', () => {
  it('R6: la cédula del representante sale del navegador convertida en huella', async () => {
    const { f } = await montar(CotizacionesEditor);
    const e = f.componentInstance;
    const una = (nit: string, representante: string) => ({ nit, razonSocial: 'E' + nit, direccion: 'C 1', representante, propuesta: '', precios: ['10'] });
    e.cargar({ items: ['Filtro'], empresas: [una('900000001', '1.088.123.456'), una('900000002', '1088123456')] });
    const r = await e.armar();
    const huellas = 'cotizaciones' in r ? r.cotizaciones.map((c) => c.representante) : [];
    expect(huellas[0], 'la misma cédula, escrita distinto, da la misma huella').toBe(huellas[1]);
    expect(huellas[0]).toMatch(/^[0-9a-f]{64}$/);
    expect(JSON.stringify(r)).not.toContain('1088123456');
  });

  it('R6: quitar un ítem quita su precio en todas las empresas', async () => {
    const m = await montar(CotizacionesEditor);
    m.f.componentInstance.cargar({ items: ['A', 'B'], empresas: [1, 2].map((n) => ({ nit: '', razonSocial: '', direccion: '', representante: '', propuesta: '', precios: [`${n}0`, `${n}1`] })) });
    await tocar(m, 'Quitar ítem 1');
    expect(m.f.componentInstance.items()).toEqual(['B']);
    expect(m.f.componentInstance.empresas().map((e) => e.precios)).toEqual([['11'], ['21']]);
    expect(boton(m.el, 'Quitar ítem 1').disabled, 'siempre queda uno').toBe(true);
    await tocar(m, 'Agregar ítem');
    await tocar(m, 'Agregar cotización');
    expect(m.f.componentInstance.empresas().map((e) => e.precios.length)).toEqual([2, 2, 2]);
    await tocar(m, 'Quitar cotización 3');
    expect(buscarBoton(m.el, /^Quitar cotización/), 'nunca menos de dos').toBeUndefined();
  });
});

const red = (raiz = '999000001', otra = '999000002'): Red => ({
  raiz, fuentes: ['RUES'], recortada: false,
  nodos: [{ nit: raiz, razonSocial: 'Acueductos S.A.S.', nivel: 0, matricula: '2026-09-01', ciiu: '3600', actividad: 'Agua', fuente: 'RUES', banderas: [{ tipo: 'creada_despues_sismo', evidencia: 'Creada el 01/09/2026' }] },
    { nit: otra, razonSocial: null, nivel: 1, matricula: null, ciiu: null, actividad: null, fuente: 'RUES', banderas: [] }],
  aristas: [{ origen: raiz, destino: otra, vinculos: [{ tipo: 'mismo_representante', evidencia: 'Mismo representante legal' }] }],
});

describe('red de proveedores', () => {
  it('R6: el grafo se lee también en texto, con sus vínculos, banderas y fuente', async () => {
    const m = await montar(RedProveedores, { rutas: { 'GET /analisis/red': red() }, entradas: { nit: proveedor().nit } });
    expect(texto(m.el.querySelector('[role=status] p'))).toBe('1 empresa vinculada. Fuentes: RUES.');
    expect(texto(m.el.querySelector('.lista li'))).toContain('Acueductos S.A.S. y NIT 999000002');
    expect(texto(m.el.querySelector('.detalle'))).toContain('Creada después del sismo. Creada el 01/09/2026');
    expect(await accesibilidad(m.el)).toEqual([]);
  });

  it('R12: cada empresa del grafo se elige con el teclado, con Enter y con la barra', async () => {
    const m = await montar(RedProveedores, { rutas: { 'GET /analisis/red': red() }, entradas: { nit: '999000001' } });
    const nodo = m.el.querySelectorAll<SVGGElement>('g.nodo')[1];
    nodo.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }));
    await asentar(m.f);
    expect(texto(m.el.querySelector('.detalle h3'))).toBe('Sin razón social NIT 999000002');
    const barra = new KeyboardEvent('keydown', { key: ' ', cancelable: true });
    nodo.dispatchEvent(barra);
    await asentar(m.f);
    expect(m.el.querySelector('.detalle'), 'la barra también la elige').toBeNull();
    expect(barra.defaultPrevented, 'y no baja la página').toBe(true);
  });

  it('R6: un NIT que no es de empresa o un código malo no se consultan', async () => {
    const m = await montar(RedProveedores);
    await llenar(m, { nit: '1088123456' });
    await tocar(m, 'Ver red');
    expect(texto(m.el.querySelector('[role=alert]'))).toContain('nueve dígitos que empiezan por 8 o 9');
    await llenar(m, { nit: '900.123.456-7', unspsc: 'x' });
    await tocar(m, 'Ver red');
    expect(texto(m.el.querySelector('[role=alert]'))).toContain('UNSPSC va en dígitos');
    expect(m.api.pedidos).toEqual([]);
    await llenar(m, { unspsc: '24' });
    await tocar(m, 'Ver red');
    expect(m.api.pedidos[0].params).toEqual({ nit: '900123456', unspsc: '24' });
    expect(texto(m.el.querySelector('[role=alert]'))).toContain('No se armó la red');
  });
});
