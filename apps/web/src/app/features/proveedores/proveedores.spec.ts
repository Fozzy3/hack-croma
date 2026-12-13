import { alerta, gasto, proveedor } from '../../../pruebas/datos';
import { Rutas, asentar, boton, demorada, falla, llenar, montar, texto, tocar } from '../../../pruebas/pruebas';
import { ProveedoresPage } from './proveedores-page';
import { Reputacion, ReputacionProveedor, altura, trazo } from './reputacion';
import { VozComunidad } from './voz-comunidad';

const politica = { fechaCorte: '2026-09-01', maximoTardio: 100_000_000 };
const abrir = (rutas: Rutas = {}, cargo = 'ordenador') => montar(ProveedoresPage, { rutas: gasto({ 'GET /proveedores/politica': politica, ...rutas }), cargo });
const datos = { razonSocial: 'Nueva S.A.S.', nit: '900123456', fechaCreacion: '2020-01-01', ciiu: '3600', contratosPrevios: '10', direccion: 'Calle 1' };
const verificacion = { fuente: 'SECOP y RUES', contratos: 1, matricula: null, corte: '2026-12-10' };

it('R3: compara lo declarado con lo verificado y dice la fuente y su corte', async () => {
  const { el } = await abrir({
    'GET /proveedores': [proveedor({ contratosPrevios: 10, estado: 'revision', montoMaximo: 5_000_000, verificacion }), proveedor({ id: 2, verificacion: null, estado: 'revision' })],
    'GET /alertas': [alerta({ proveedorId: 1, asignacionId: null, evidencia: 'Declaró 10 y tiene 1' }), alerta({ id: 8, proveedorId: 1, estado: 'liberada', evidencia: 'Ya resuelta' })],
  });
  const [a, b] = [...el.querySelectorAll('#v-inscritos tbody tr')].map((f) => [...f.children].map(texto));
  expect(a.slice(1)).toEqual(['En revisiónDeclaró 10 y tiene 1', '1 contrato, declaró 10 Fecha de creación sin verificarSECOP y RUES, datos al 10/12/2026', '$ 0 Máximo $ 5.000.000']);
  expect(b[2], 'sin fuente nunca se da por bueno').toContain('Sin verificar');
});

it('R3: si todos los datos son simulados lo dice en pantalla', async () => {
  const simulado = proveedor({ verificacion: { ...verificacion, fuente: 'simulado' } });
  expect(texto((await abrir({ 'GET /proveedores': [simulado] })).el)).toContain('Datos simulados.');
});

it('R3: inscribe con lo declarado, y las casillas viajan como sí o no', async () => {
  const m = await abrir({ 'POST /proveedores': proveedor({ razonSocial: 'Nueva S.A.S.', estado: 'revision', montoMaximo: 100_000_000 }) });
  await llenar(m, datos);
  m.el.querySelector<HTMLInputElement>('[name=beneficiarios]')!.click();
  await tocar(m, 'Inscribir');
  await tocar({ ...m, el: m.el.querySelector('form')! }, 'Inscribir');
  expect(m.api.enviados('/proveedores')).toEqual([expect.objectContaining({
    rol: 'ordenador', cuerpo: { ...datos, contratosPrevios: 10, beneficiarios: true, antecedentes: false },
  })]);
  expect(texto(m.el.querySelector('#v-inscribir [role=status]'))).toBe('Nueva S.A.S. quedó en revisión. Puede acumular hasta $ 100.000.000.');
});

it('R3: solo inscribe el ordenador; la política la cambia el coordinador', async () => {
  const { el } = await abrir({}, 'supervisor');
  expect(boton(el.querySelector('form')!, 'Inscribir').disabled).toBe(true);
  expect(boton(el, 'Cambiar').disabled).toBe(true);
});

it('R3: la política de inscripción tardía se guarda en pesos enteros', async () => {
  const m = await abrir({ 'POST /proveedores/politica': {} }, 'coordinador');
  await tocar(m, 'Cambiar');
  await llenar(m, { maximoTardio: 'cien' });
  await tocar(m, 'Guardar');
  expect(texto(m.el.querySelector('dialog [role=alert]'))).toContain('pesos enteros');
  await llenar(m, { maximoTardio: '50.000.000' });
  await tocar(m, 'Guardar');
  expect(m.api.enviados('/proveedores/politica').map((p) => p.cuerpo)).toEqual([{ fechaCorte: '2026-09-01', maximoTardio: 50_000_000 }]);
  expect(m.el.querySelector('dialog')!.open).toBe(false);
});

const reputacion = (x: Partial<Reputacion> = {}): Reputacion => ({
  proveedorId: 1, nit: '999000001', razonSocial: 'Acueductos', puntaje: 62, factorPb: 5000, critica: false, base: 100, maximo: 50, mensaje: null, reportes: {},
  curva: [{ fecha: '', puntaje: 100 }, { fecha: '', puntaje: 62 }],
  eventos: [{ id: 1, origen: 'llamada', tipo: 'no', delta: -38, puntaje: 62, detalle: 'No recibió', creadoEn: '2026-12-01T10:00:00Z' }], ...x,
});

it('R4: la reputación dice el puntaje, el recorte y de dónde salió', async () => {
  const { el } = await montar(ReputacionProveedor, { rutas: { 'GET /proveedores/999000001/reputacion': reputacion() }, entradas: { nit: '999000001' } });
  expect(el.querySelector('svg')!.getAttribute('aria-label')).toBe('Reputación de Acueductos: 62 de 100 tras 1 eventos');
  expect(texto(el.querySelector('figcaption'))).toBe('Reputación 62/100. Cupo máximo: $ 100 $ 50 (50 %).');
  expect(texto(el.querySelector('.eventos li'))).toContain('-38 → 62. No recibió');
});

it('R4: la curva nunca se sale del cuadro, ni con un solo punto', () => {
  expect(trazo([])).toEqual([]);
  expect(trazo([{ puntaje: 50 }])).toEqual([{ x: 8, y: 60 }]);
  expect(trazo([{ puntaje: 100 }, { puntaje: 0 }])).toEqual([{ x: 8, y: 8 }, { x: 312, y: 112 }]);
  expect(altura(80)).toBeLessThan(altura(50));
});

it('R4: si la reputación no se puede leer, lo dice; crítica y sin cupo, también', async () => {
  const m = await montar(ReputacionProveedor, { rutas: {}, entradas: { nit: '1', dada: reputacion({ base: null, maximo: 0, critica: true, mensaje: 'Rehabilítelo' }) } });
  expect(texto(m.el)).toContain('No recibe contratos.');
  expect(m.api.pedidos, 'la del simulacro no se vuelve a pedir').toEqual([]);
  await m.f.componentInstance.cargar('1');
  expect(m.f.componentInstance.error()).toContain('No se pudo leer la reputación');
});

it('R4: tres quejas bajan el cupo y bloquean el próximo contrato, en un simulacro', async () => {
  const m = await montar(VozComunidad, { rutas: { 'POST /demo/reputacion': {
    pasos: [{ tipo: 'freno', accion: 'Contratar', resultado: 'Bloqueado' }], bloqueado: true, regla: 'P3', faltante: 40, bloque: { id: 3, contenido: '', hash: 'a'.repeat(64) }, informe: reputacion(),
  } } });
  await tocar(m, 'Simular tres quejas');
  expect(texto(m.el.querySelector('.notice.bad'))).toBe('Contrato bloqueado (P3). Faltan $ 40. Sellado en el bloque #3 (aaaaaaaaaaaa…).');
  m.api.rutas = { 'POST /demo/reputacion': falla(403, { error: 'apagado' }) };
  await tocar(m, 'Simular tres quejas');
  expect(texto(m.el.querySelector('[role=alert]'))).toBe('No corrió la simulación: apagado.');
});

it('R4: al pasar de un proveedor a otro nunca muestra la reputación del anterior', async () => {
  const lenta = demorada<Reputacion>();
  const m = await montar(ReputacionProveedor, { rutas: { 'GET /proveedores/1/reputacion': lenta.promesa, 'GET /proveedores/2/reputacion': reputacion({ puntaje: 90 }) }, entradas: { nit: '1' } });
  m.f.componentRef.setInput('nit', '2');
  await asentar(m.f);
  lenta.llegar(reputacion({ puntaje: 10 }));
  await asentar(m.f);
  expect(texto(m.el.querySelector('figcaption'))).toContain('90/100');
});
