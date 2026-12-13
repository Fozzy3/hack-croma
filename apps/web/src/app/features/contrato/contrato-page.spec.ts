import { Title } from '@angular/platform-browser';
import { TestBed } from '@angular/core/testing';

import { alerta, asignacion, factura, gasto, llamada } from '../../../pruebas/datos';
import { Rutas, accesibilidad, boton, buscarBoton, falla, llenar, montar, texto, tocar } from '../../../pruebas/pruebas';
import { hoy } from '../../core/formulario';
import { modo } from '../../core/sesion';
import { ContratoPage } from './contrato-page';

const abrir = (rutas: Rutas = {}, cargo = 'coordinador', id = '1') =>
  montar(ContratoPage, { rutas: gasto(rutas), cargo, entradas: { id } });
const paso = (el: HTMLElement) => texto(el.querySelector('#t-paso'));
const lista = factura({ recibida: 80 });
const llamadaPendiente = factura({ recibida: 80, pendientes: [{ motivo: 'Falta llamar a los beneficiarios', responsable: 'supervisor', dias: 0 }] });

it('R5: el contrato muestra su recorrido y solo el paso que sigue', async () => {
  const { el } = await abrir();
  expect([...el.querySelectorAll('ol strong')].map(texto)).toEqual(['Contrato', 'Factura', 'Recibido', 'Llamada', 'Pago', 'Auditoría']);
  expect(texto(el.querySelector('[aria-current=step] strong'))).toBe('Factura');
  expect(paso(el)).toBe('Registrar factura');
  expect(TestBed.inject(Title).getTitle()).toBe('Tanques de agua');
  expect(await accesibilidad(el)).toEqual([]);
});

it('R5: quien no tiene el cargo no ve el formulario, y puede tomar el cargo ahí mismo', async () => {
  const m = await abrir({}, 'tesorero');
  expect(m.el.querySelector('app-registrar-factura')).toBeNull();
  await tocar(m, 'Seguir como ordenador del gasto');
  expect(m.el.querySelector('app-registrar-factura')).not.toBeNull();
});

it('R5: el recibido manda quién recibe, cuánto y con qué soporte, como supervisor', async () => {
  const m = await abrir({ 'GET /facturas': [factura({ recibida: 30 })], 'POST /facturas/5/recibido': {} }, 'supervisor');
  expect(paso(m.el)).toBe('Registrar recibido');
  expect(m.el.querySelector<HTMLInputElement>('[name=cantidad]')!.value).toBe('50');
  await tocar(m, 'Registrar recibido');
  expect(m.api.enviados('/facturas/5/recibido'), 'sin dependencia ni soporte no se envía').toEqual([]);
  await llenar(m, { recibe: 'Almacén', soporte: 'Remisión 45' });
  await tocar(m, 'Registrar recibido');
  expect(m.api.enviados('/facturas/5/recibido')).toEqual([expect.objectContaining({
    rol: 'supervisor', cuerpo: { recibe: 'Almacén', soporte: 'Remisión 45', cantidad: 50, fecha: hoy() },
  })]);
});

it('R5: si el recibido falla, dice por qué y deja reintentar', async () => {
  const m = await abrir({ 'GET /facturas': [factura()], 'POST /facturas/5/recibido': falla(403, { error: 'quien contrató no confirma' }) }, 'supervisor');
  await llenar(m, { recibe: 'Almacén', soporte: 'Remisión 45' });
  await tocar(m, 'Registrar recibido');
  expect(texto(m.el.querySelector('[role=alert]'))).toBe('No se guardó: quien contrató no confirma.');
  expect(boton(m.el, 'Registrar recibido').disabled).toBe(false);
});

it('R13: sin recibido no hay botón de pagar, ni siquiera para el tesorero (L6)', async () => {
  const { el } = await abrir({ 'GET /facturas': [factura()] }, 'tesorero');
  expect(buscarBoton(el, 'Registrar pago')).toBeUndefined();
});

it('R13: sin preguntarle a la familia tampoco se paga (L6)', async () => {
  const { el } = await abrir({ 'GET /facturas': [llamadaPendiente] }, 'tesorero');
  expect(paso(el)).toBe('Preguntarle a la familia');
  expect(buscarBoton(el, 'Registrar pago')).toBeUndefined();
});

it('R5: solo el tesorero paga, y una sola vez', async () => {
  const m = await abrir({ 'GET /facturas': [lista], 'POST /facturas/5/pagar': {} }, 'supervisor');
  expect(buscarBoton(m.el, 'Registrar pago')).toBeUndefined();
  await tocar(m, 'Seguir como tesorero');
  m.api.rutas['GET /facturas'] = [{ ...lista, estado: 'pagada' }];
  await tocar(m, 'Registrar pago');
  expect(m.api.enviados('/facturas/5/pagar')).toEqual([expect.objectContaining({ rol: 'tesorero' })]);
  expect(paso(m.el)).toBe('Contrato pagado y sellado');
  expect(buscarBoton(m.el, 'Registrar pago')).toBeUndefined();
});

it('R6: una alerta abierta frena el pago, aunque todo lo demás esté completo', async () => {
  const { el } = await abrir({ 'GET /facturas': [lista], 'GET /alertas': [alerta({ asignacionId: null, facturaId: 5 })] }, 'tesorero');
  expect(paso(el)).toBe('Una alerta frena el contrato');
  expect(buscarBoton(el, 'Registrar pago')).toBeUndefined();
  expect(boton(el, 'Seguir como supervisor del contrato')).toBeTruthy();
});

it('R4: un contrato bloqueado dice la regla y cuánto faltaba', async () => {
  const { el } = await abrir({ 'GET /asignaciones': [asignacion({ estado: 'bloqueada', regla: 'C1', faltante: 30_000_000 })] });
  expect(paso(el)).toBe('Bloqueado por una regla');
  expect(texto(el.querySelector('section.paso'))).toContain('Le faltaban $ 30.000.000 al rubro.');
});

it('R5: una factura bloqueada dice el motivo y pide otra', async () => {
  const { el } = await abrir({ 'GET /facturas': [factura({ estado: 'bloqueada', regla: 'F2', faltante: 1_000_000 })] }, 'ordenador');
  expect(texto(el.querySelector('.notice.bad'))).toBe('EJ-101: Supera lo que quedaba del contrato, por $ 1.000.000.');
  expect(el.querySelector('app-registrar-factura')).not.toBeNull();
});

it('R5: quien falta por contestar no ve cuántas unidades dijeron las otras familias', async () => {
  const ronda = [llamada({ id: 1, respuesta: 'incompleto', cantidadEsperada: 4, cantidadReportada: 2 }), llamada({ id: 2, simulada: false, respuesta: null })];
  const m = await abrir({ 'GET /facturas': [llamadaPendiente], 'GET /llamadas': ronda, 'POST /facturas/5/llamadas/cerrar': {} }, 'supervisor');
  expect([...m.el.querySelectorAll('.llamada li')].map(texto)).toEqual(['Familia 1Le llegó menos (simulada)', 'Familia 2Falta que conteste']);
  await tocar(m, 'No contestan');
  expect(m.api.enviados('/facturas/5/llamadas/cerrar')).toHaveLength(1);
});

it('R10: con datos reales llama el supervisor y los demás ven a quién le toca, sin botón para tomar su cargo', async () => {
  modo.set({ modo: 'real', fuente: 'SECOP', corte: null });
  const otro = await abrir({ 'GET /facturas': [llamadaPendiente] }, 'tesorero');
  expect(otro.el.querySelector('app-celular')).toBeNull();
  expect(texto(otro.el)).toContain('Lo hace el supervisor del contrato, con su correo.');
  expect(buscarBoton(otro.el, /Seguir como/)).toBeUndefined();
});

it('R10: con datos reales el supervisor llama y se dice que nadie comprueba quién contesta', async () => {
  modo.set({ modo: 'real', fuente: 'SECOP', corte: null });
  const { el } = await abrir({ 'GET /facturas': [llamadaPendiente] }, 'supervisor');
  expect(el.querySelector('app-celular')).not.toBeNull();
  expect(texto(el)).toContain('KUPO no comprueba quién contesta.');
});

it('R10: con datos reales el tesorero aprueba y se dice que no se mueve dinero', async () => {
  modo.set({ modo: 'real', fuente: 'SECOP', corte: null });
  const m = await abrir({ 'GET /facturas': [lista], 'POST /facturas/5/pagar': {} }, 'tesorero');
  expect(texto(m.el)).toContain('KUPO registra la aprobación; el giro lo hace la entidad.');
  await tocar(m, 'Registrar pago');
  expect(m.api.enviados('/facturas/5/pagar')).toEqual([expect.objectContaining({ rol: 'tesorero' })]);
});

it('R5: si queda saldo del contrato se puede registrar otra factura y volver', async () => {
  const m = await abrir({ 'GET /facturas': [{ ...lista, estado: 'pagada' }] }, 'ordenador');
  await tocar(m, /^Registrar otra factura \(quedan \$\s40\.000\.000\)$/);
  expect(paso(m.el)).toBe('Registrar factura');
  await tocar(m, 'Volver a la factura registrada');
  expect(paso(m.el)).toBe('Contrato pagado y sellado');
});

it('R8: enlaza a los movimientos sellados de este contrato', async () => {
  const { el } = await abrir();
  expect(boton(el, 'Ver sus movimientos sellados').getAttribute('href')).toBe('/cadena?contrato=1');
});

it('R12: si la API no responde lo dice y al reintentar se recupera; un contrato que no existe, también', async () => {
  const m = await abrir({ 'GET /asignaciones': falla(0, null) });
  expect(texto(m.el.querySelector('[role=alert]'))).toContain('No se pudo leer el contrato: no se pudo contactar la API.');
  m.api.rutas['GET /asignaciones'] = [asignacion()];
  await tocar(m, 'Reintentar');
  expect(texto(m.el.querySelector('h1'))).toBe('Tanques de agua');
  m.f.componentRef.setInput('id', '99');
  await m.f.whenStable();
  expect(texto(m.el.querySelector('h1'))).toBe('Ese contrato no existe');
});

it('R5: la hoja del QR se abre en la ventana pedida; si falla, la ventana se cierra y lo dice', async () => {
  const vista = { location: { href: '' }, close: vi.fn() };
  vi.spyOn(window, 'open').mockReturnValue(vista as never);
  const m = await abrir({ 'GET /facturas': [factura()], 'GET /entregas/qr/1.svg': '<svg></svg>', 'GET /entregas/qr/1': '{"asignacionId":1,"web":"https://x","telegram":null}' });
  await tocar(m, 'QR para la comunidad');
  expect(vista.location.href).toMatch(/^blob:/);
  m.api.rutas['GET /entregas/qr/1'] = falla(403, { error: 'sin permiso' });
  await tocar(m, 'QR para la comunidad');
  expect(vista.close).toHaveBeenCalledOnce();
  expect(texto(m.el.querySelector('[role=alert]'))).toContain('No se pudo sacar el QR de la entrega');
});
