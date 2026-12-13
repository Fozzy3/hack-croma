import { TestBed } from '@angular/core/testing';

import { alerta } from '../../../pruebas/datos';
import { Rutas, accesibilidad, boton, buscarBoton, falla, llenar, montar, texto, tocar } from '../../../pruebas/pruebas';
import { rol } from '../../core/api';
import { AlertaAbierta, TIPOS } from './alerta-abierta';

const abrir = (rutas: Rutas = {}, cargo = 'supervisor', a = alerta()) => montar(AlertaAbierta, { rutas, cargo, entradas: { alerta: a } });
const dialogo = (el: HTMLElement) => el.querySelector('dialog')!;

it('R6: muestra el dato que la causó y solo el supervisor decide', async () => {
  for (const cargo of ['coordinador', 'ordenador', 'tesorero']) {
    const { el } = await abrir({}, cargo);
    expect(texto(el.querySelector('p'))).toBe('Cuesta 45 % más que la mediana. Abierta el 02/09/2026.');
    expect(buscarBoton(el.querySelector('.acciones-alerta')!, /^(Liberar|Rechazar)/), cargo).toBeUndefined();
    TestBed.resetTestingModule();
  }
  const { el } = await abrir();
  expect(boton(el, 'Liberar alerta de Tanques de agua')).toBeTruthy();
  expect(await accesibilidad(el)).toEqual([]);
});

it('R6: liberar exige motivo y justificación', async () => {
  const m = await abrir({ 'POST /alertas/7/liberar': {} });
  const resuelta = vi.fn();
  m.f.componentInstance.resuelta.subscribe(resuelta);
  await tocar(m, 'Liberar alerta de Tanques de agua');
  expect(dialogo(m.el).open).toBe(true);
  await tocar({ ...m, el: dialogo(m.el) }, 'Liberar');
  expect(m.api.pedidos).toEqual([]);
  await llenar(m, { motivo: 'justificado', justificacion: 'Tres cotizaciones' });
  await tocar({ ...m, el: dialogo(m.el) }, 'Liberar');
  expect(m.api.enviados('/alertas/7/liberar')).toEqual([expect.objectContaining({
    rol: 'supervisor', cuerpo: { motivo: 'justificado', justificacion: 'Tres cotizaciones' },
  })]);
  expect(dialogo(m.el).open).toBe(false);
  expect(resuelta).toHaveBeenCalledOnce();
});

it('R6: rechazar va a otra ruta y con otros motivos', async () => {
  const m = await abrir({ 'POST /alertas/7/confirmar': {} });
  await tocar(m, 'Rechazar Tanques de agua');
  expect([...m.el.querySelectorAll<HTMLOptionElement>('option')].map((o) => o.value)).toEqual(['', 'riesgo_confirmado', 'sin_soporte', 'otro']);
  await llenar(m, { motivo: 'sin_soporte', justificacion: 'No hay remisión' });
  await tocar({ ...m, el: dialogo(m.el) }, 'Rechazar');
  expect(m.api.pedidos.map((p) => p.ruta)).toEqual(['/alertas/7/confirmar']);
});

it('R4: al liberar se vuelve a revisar el cupo; si no alcanza, lo dice y la ventana sigue abierta', async () => {
  const m = await abrir({ 'POST /alertas/7/liberar': falla(409, { regla: 'C1', error: 'el rubro no alcanza', faltante: 5_000_000 }) });
  await tocar(m, 'Liberar alerta de Tanques de agua');
  await llenar(m, { motivo: 'justificado', justificacion: 'x' });
  await tocar({ ...m, el: dialogo(m.el) }, 'Liberar');
  expect(texto(dialogo(m.el).querySelector('[role=alert]'))).toBe('No se guardó: el rubro no alcanza, faltan $ 5.000.000.');
  expect(dialogo(m.el).open).toBe(true);
});

it('R6: antes de decidir dice qué va a pasar con el proveedor, el contrato o la factura', async () => {
  const { f } = await abrir();
  const efecto = (x: Parameters<typeof alerta>[0]) => {
    f.componentRef.setInput('alerta', alerta(x));
    return [true, false].map((l) => f.componentInstance.efecto(l));
  };
  expect(efecto({ proveedorId: 3, asignacionId: null })).toEqual(['El proveedor podrá recibir contratos si no le quedan más alertas.', 'El proveedor quedará rechazado.']);
  expect(efecto({})).toEqual(['El contrato pasará a usar el cupo del rubro, si todavía alcanza.', 'El contrato quedará rechazado.']);
  expect(efecto({ tipo: 'colusion_amarillo' })[0]).toBe('El contrato ya usa el cupo: solo se cierra la alerta.');
  expect(efecto({ asignacionId: null, facturaId: 5 })).toEqual(['Esta alerta dejará de frenar el pago.', 'La factura quedará rechazada.']);
});

it('R6: la IA explica pero no decide; si falla, se puede volver a pedir', async () => {
  const m = await abrir({ 'POST /ai/alertas/7/explicacion': falla(503, { error: 'sin IA' }) });
  await tocar(m, 'Explicar alerta de Tanques de agua');
  expect(texto(m.el.querySelector('[role=alert]'))).toBe('No se pudo explicar la alerta: sin IA.');
  m.api.rutas['POST /ai/alertas/7/explicacion'] = { texto: 'Está <b>caro</b>.' };
  await tocar(m, 'Explicar alerta de Tanques de agua');
  expect(texto(m.el.querySelector('[role=status]'))).toBe('Explicación de la IA: Está <b>caro</b>.');
  expect(m.api.pedidos.every((p) => p.ruta === '/ai/alertas/7/explicacion')).toBe(true);
});

it('R6: el expediente lo exportan el supervisor y el coordinador, en JSON y para imprimir', async () => {
  const vista = { location: { href: '' }, close: vi.fn() };
  vi.spyOn(window, 'open').mockReturnValue(vista as never);
  const bajados: string[] = [];
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) { bajados.push(this.download); });
  const m = await abrir({ 'GET /alertas/7/expediente.json': '{}', 'GET /alertas/7/expediente.md': '# E' }, 'coordinador');
  await tocar(m, 'Exportar expediente Contraloría de Tanques de agua');
  expect(bajados).toEqual(['expediente-alerta-7.json']);
  expect(vista.location.href).toMatch(/^blob:/);
});

it('R6: si el expediente falla se cierra la ventana vacía; un cargo sin permiso no lo puede pedir', async () => {
  const vista = { location: { href: '' }, close: vi.fn() };
  vi.spyOn(window, 'open').mockReturnValue(vista as never);
  const m = await abrir({}, 'supervisor');
  await tocar(m, 'Exportar expediente Contraloría de Tanques de agua');
  expect(vista.close).toHaveBeenCalledOnce();
  expect(texto(m.el.querySelector('[role=alert]'))).toContain('No se pudo exportar el expediente');
  rol.set('tesorero');
  await m.f.whenStable();
  expect(boton(m.el, 'Exportar expediente Contraloría de Tanques de agua').disabled).toBe(true);
});

it('R12: cada tipo de alerta tiene un nombre en palabras', () => {
  for (const [tipo, nombre] of Object.entries(TIPOS)) expect(nombre, tipo).not.toMatch(/_|^$/);
});
