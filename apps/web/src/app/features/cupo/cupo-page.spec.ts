import { Router } from '@angular/router';
import { TestBed } from '@angular/core/testing';

import { actor, alerta, asignacion, compromiso, cuadre, fase, gasto, proveedor, rubro } from '../../../pruebas/datos';
import { Montaje, Rutas, accesibilidad, asentar, boton, buscarBoton, falla, llenar, montar, texto, tocar } from '../../../pruebas/pruebas';
import { Asignacion, porQueNo } from './cupo.service';
import { CupoPage } from './cupo-page';

const abrir = (rutas: Rutas = {}, cargo = 'ordenador') => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(Response.json([['Pereira', 'Risaralda', 4.8, -75.7]])));
  return montar(CupoPage, { rutas: gasto({ 'GET /proveedores/999000001/reputacion': { maximo: null }, ...rutas }), cargo });
};
const contrato = (cantidad = '1.000', precioUnitario = '50.000') => ({
  rubroId: '1', actorId: '1', proveedorId: '1', municipio: 'Pereira, Risaralda', item: 'Tanques de agua', cantidad, precioUnitario,
  acto: 'Resolución 1 de 2026', justificacion: 'Sin agua potable',
});
const asignar = (m: Montaje<CupoPage>) => ({ ...m, el: m.el.querySelector<HTMLElement>('[data-tour=asignar]')! });
const ventana = (m: Montaje<CupoPage>) => ({ ...m, el: m.el.querySelector('dialog')! as HTMLElement });
const alertaDe = (el: HTMLElement) => texto(el.querySelector('form [role=alert]'));

describe('tablero', () => {
  it('R7: por rubro muestra porcentaje, tope, asignado, facturado, pagado y disponible', async () => {
    const { el } = await abrir({ 'GET /alertas': [alerta()] });
    const agua = el.querySelector('.rubros li')!;
    expect(texto(agua.querySelector('h3'))).toBe('Agua 30 %');
    expect(texto(agua.querySelector('.rubro-linea p'))).toBe('Disponible$ 20.000.000');
    expect([...agua.querySelectorAll('dd')].map(texto)).toEqual(['$ 280.000.000', '$ 50.000.000', '$ 20.000.000', '$ 300.000.000']);
    expect([...el.querySelectorAll('.strip dd')].map(texto)).toEqual(['$ 1.000.000.000', '$ 280.000.000', '10 %', '1']);
    expect(await accesibilidad(el)).toEqual([]);
  });

  it('R7: un rubro por encima de su tope aparece como excedente, en palabras (C5)', async () => {
    const { el } = await abrir({ 'GET /cuadre': cuadre({ rubros: [rubro({ tope: 270_000_000, asignado: 330_000_000, disponible: 0, excedente: 60_000_000 }), rubro({ id: 2, disponible: 0 })] }) });
    expect([...el.querySelectorAll('.rubro-linea p')].map(texto)).toEqual(['Excedido en $ 60.000.000', 'Sin cupo']);
  });

  it('R4: cada contrato dice su resultado y la regla que lo frenó', async () => {
    const { el } = await abrir({ 'GET /asignaciones': [asignacion(), asignacion({ id: 2, estado: 'bloqueada', regla: 'C1', faltante: 30_000_000 }), asignacion({ id: 3, estado: 'revision' })] });
    expect([...el.querySelectorAll('[data-tour=contratos] tbody tr')].map((f) => texto(f.children[2]))).toEqual(
      ['Aceptado Anular', 'BloqueadoLe faltaban $ 30.000.000 al rubro', 'En revisión']);
  });

  it('R7: sin la fase de la urgencia el cupo se muestra igual; si la API falla, se puede reintentar', async () => {
    const m = await abrir({ 'GET /cupo/fase': falla(500), 'GET /cuadre': falla(0, null) });
    expect(texto(m.el.querySelector('[role=alert]'))).toContain('No se pudo leer el cupo');
    m.api.rutas['GET /cuadre'] = cuadre();
    await tocar(m, 'Reintentar');
    expect(m.el.querySelector('.rubros')).not.toBeNull();
    expect(m.el.querySelector('.fase')).toBeNull();
  });
});

describe('contratar', () => {
  it('R4: antes de enviar dice cuánto quedaría o cuánto falta en el rubro y en el actor (C1 y C2)', async () => {
    const m = await abrir();
    const efecto = () => [...m.el.querySelectorAll('.efecto div')].map(texto);
    await llenar(asignar(m), contrato('100', '100.000'));
    expect(efecto()).toEqual(['Valor del contrato$ 10.000.000', 'Quedarían en Agua$ 10.000.000']);
    await llenar(asignar(m), contrato('3.000', '50.000'));
    expect(efecto()).toEqual(['Valor del contrato$ 150.000.000', 'Faltan en Agua$ 130.000.000', 'Le faltan al actor$ 30.000.000']);
    expect(m.api.enviados('/asignaciones')).toEqual([]);
  });

  it('R4: contrata con pesos enteros, como ordenador, y abre el contrato nuevo', async () => {
    const m = await abrir({ 'POST /asignaciones': asignacion({ id: 12 }) });
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate');
    await llenar(asignar(m), contrato());
    await tocar(asignar(m), 'Contratar');
    expect(m.api.enviados('/asignaciones')).toEqual([expect.objectContaining({
      rol: 'ordenador',
      cuerpo: { ...contrato(), unidad: 'unidad', actorId: 1, rubroId: 1, proveedorId: 1, cantidad: 1000, precioUnitario: 50000, cotizaciones: undefined },
    })]);
    expect(navegar).toHaveBeenCalledExactlyOnceWith(['/contrato', 12]);
  });

  it('R13: sin el acto que lo justifica no se contrata (L2); la justificación la exige la fase (U3)', async () => {
    const m = await abrir({ 'POST /asignaciones': asignacion() });
    await llenar(asignar(m), { ...contrato(), acto: '' });
    await tocar(asignar(m), 'Contratar');
    await llenar(asignar(m), { ...contrato(), justificacion: '' });
    await tocar(asignar(m), 'Contratar');
    expect(m.api.enviados('/asignaciones')).toEqual([]);
  });

  it('R4: en la fase 1 la justificación es opcional', async () => {
    const m = await abrir({ 'GET /cupo/fase': fase({ numero: 1, exigeJustificacion: false }), 'POST /asignaciones': asignacion() });
    await llenar(asignar(m), { ...contrato(), justificacion: '' });
    await tocar(asignar(m), 'Contratar');
    expect(m.api.enviados('/asignaciones')).toHaveLength(1);
  });

  it('R4: un valor ambiguo no se envía', async () => {
    const m = await abrir({ 'POST /asignaciones': asignacion() });
    for (const malo of ['50,5', '1.5', '0']) {
      await llenar(asignar(m), contrato('10', malo));
      await tocar(asignar(m), 'Contratar');
      expect(alertaDe(asignar(m).el), malo).toContain('números enteros mayores que cero');
    }
    expect(m.api.enviados('/asignaciones')).toEqual([]);
  });

  const C = /Agua le faltan \$ 30\.000\.000 de cupo/;
  it.each([
    ['C1', C, true], ['C2', /A Alcaldía de Pereira le faltan \$ 30\.000\.000 de presupuesto/, false], ['P1', /no está aprobado/, false],
    ['P2', /Supera en \$ 30\.000\.000 el monto máximo/, false], ['P3', /la comunidad\. Faltan \$ 30\.000\.000/, false], ['U1', /ya no cubre la contratación directa/, false],
    ['U2', /Supera en \$ 30\.000\.000 el tope/, false], ['U3', /necesita justificación/, false],
  ])('R4: si lo bloquea %s dice por qué y cuánto falta', async (regla, dice, moverPuntos) => {
    const m = await abrir({ 'POST /asignaciones': falla(409, { regla, faltante: 30_000_000, error: 'Bajó por la comunidad.' }) });
    await llenar(asignar(m), contrato());
    await tocar(asignar(m), 'Contratar');
    expect(alertaDe(asignar(m).el)).toMatch(/Contrato bloqueado/);
    expect(alertaDe(asignar(m).el)).toMatch(dice);
    expect(!!buscarBoton(asignar(m).el, 'Mover puntos a Agua')).toBe(moverPuntos);
    expect(m.el.querySelector<HTMLInputElement>('[name=item]')!.value, 'lo escrito no se pierde').toBe('Tanques de agua');
  });

  it('R4: un fallo que no es una regla no se presenta como bloqueo', async () => {
    const m = await abrir({ 'POST /asignaciones': falla(0, null) });
    await llenar(asignar(m), contrato());
    await tocar(asignar(m), 'Contratar');
    expect(alertaDe(asignar(m).el)).toBe('No se asignó: no se pudo contactar la API.');
    expect(boton(asignar(m).el, 'Contratar').disabled).toBe(false);
  });

  it('R6: unas cotizaciones a medias no viajan: se piden completas antes de contratar', async () => {
    const m = await abrir({ 'POST /asignaciones': asignacion() });
    await llenar(asignar(m), contrato());
    const nit = m.el.querySelector<HTMLInputElement>('app-cotizaciones input')!;
    nit.value = 'x';
    nit.dispatchEvent(new Event('input', { bubbles: true }));
    await tocar(asignar(m), 'Contratar');
    expect(alertaDe(asignar(m).el)).toMatch(/^Cotizaciones: /);
    expect(m.api.enviados('/asignaciones')).toEqual([]);
  });

  it('R4: sugiere los ítems con precio de referencia y pone primero su unidad', async () => {
    const m = await abrir({ 'GET /analisis/precios': [{ item: 'Cemento gris', unidad: 'kg', mediana: 900 }] });
    await llenar(asignar(m), { item: 'Cemento gris' });
    await new Promise((listo) => setTimeout(listo, 350));
    await asentar(m.f);
    expect(m.api.pedidos.filter((p) => p.ruta === '/analisis/precios').map((p) => p.params)).toEqual([{ item: 'Cemento gris' }]);
    expect(texto(m.el.querySelector('#l-items'))).toBe('kg, mediana $ 900');
    expect(m.f.componentInstance.unidades()[0]).toBe('kg');
  });

  it('R4: sin rubros, actores o proveedores dice qué hace falta', async () => {
    const { el } = await abrir({ 'GET /proveedores': [] });
    expect(texto(el.querySelector('[data-tour=asignar]'))).toContain('Para asignar hacen falta un rubro, un actor');
  });

  it('R4: cada regla tiene su explicación', () => {
    const por = (regla: string | null) => porQueNo(asignacion({ regla, faltante: 5 }) as Asignacion);
    for (const r of ['P1', 'P2', 'P3', 'C1', 'C2', 'U1', 'U2', 'U3']) expect(por(r), r).toBeTruthy();
    expect(por(null)).toBeNull();
  });
});

describe('fases de la urgencia', () => {
  it('R4: probar sin guardar no contrata, y dice la regla que lo frenaría', async () => {
    const m = await abrir({ 'POST /cupo/simular-fase?dia=244': { fase: fase({ dia: 244, nombre: 'Fase 3' }), estado: 'bloqueada', regla: 'U2', faltante: 1_000_000, mensaje: null, alertas: [] },
      'GET /cupo/fase': (p: { params: Record<string, string> }) => fase({ dia: p.params['fecha'] ? 244 : 40, fecha: p.params['fecha'] ?? '2026-09-18' }) });
    await tocar(m, 'Mes 8');
    expect(m.api.pedidos.at(-1)!.params, 'el día 1 es el de la declaratoria').toEqual({ fecha: '2027-04-10' });
    await tocar(m, 'Probar el día 244');
    expect(texto(m.el)).toContain('Llena la nueva asignación');
    await llenar(asignar(m), contrato());
    await tocar(m, 'Probar el día 244');
    expect(texto(asignar(m).el.querySelector('.notice[role=status]'))).toContain('se bloquearía por U2, faltan $ 1.000.000.');
    expect(m.api.enviados('/asignaciones')).toEqual([]);
    await tocar(m, 'Volver a hoy');
    expect(texto(m.el.querySelector('.fase summary'))).toContain('Día 40');
  });
});

describe('cargos y presupuesto', () => {
  it('R1: verificar un compromiso es del coordinador; registrarlo y retirarlo, del ordenador', async () => {
    const rutas = { 'GET /compromisos': [compromiso({ verificado: false })], 'POST /compromisos/1/verificar': {} };
    const m = await abrir(rutas, 'coordinador');
    expect(boton(m.el, 'Registrar compromiso').disabled).toBe(true);
    expect(buscarBoton(m.el, 'Retirar Convenio 45 de 2026')).toBeUndefined();
    await tocar(m, 'Verificar Convenio 45 de 2026');
    expect(m.api.enviados('/compromisos/1/verificar')[0].rol).toBe('coordinador');
    TestBed.resetTestingModule();
    const o = await abrir(rutas, 'ordenador');
    expect(buscarBoton(o.el, 'Verificar Convenio 45 de 2026')).toBeUndefined();
    expect(boton(o.el, 'Retirar Convenio 45 de 2026')).toBeTruthy();
    expect(boton(o.el, 'Crear rubro').disabled).toBe(true);
  });

  it('R1: un compromiso retirado no se muestra como vigente', async () => {
    const { el } = await abrir({ 'GET /compromisos': [compromiso({ vigente: false })] });
    expect(texto(el.querySelector('#v-presupuesto'))).toContain('No hay presupuesto comprometido.');
  });

  it('R1: retirar pide valor y motivo, y si ya lo contrató dice cuánto falta (C10)', async () => {
    const m = await abrir({ 'POST /compromisos/1/retirar': falla(409, { error: 'ya lo contrató', faltante: 280_000_000 }) });
    await tocar(m, 'Retirar Convenio 45 de 2026');
    await llenar(ventana(m), { valor: '400.000.000', motivo: 'Cambio de destino' });
    await tocar(ventana(m), 'Retirar');
    expect(m.api.enviados('/compromisos/1/retirar')[0].cuerpo).toEqual({ valor: 400_000_000, motivo: 'Cambio de destino' });
    expect(alertaDe(ventana(m).el)).toBe('No se guardó: ya lo contrató, por $ 280.000.000.');
    expect((ventana(m).el as HTMLDialogElement).open).toBe(true);
  });

  it('R2: no se reparte más de lo que queda en la reserva (C3)', async () => {
    const m = await abrir({ 'POST /rubros': {} }, 'coordinador');
    await tocar(m, 'Crear rubro');
    await llenar(ventana(m), { nombre: 'Salud', porcentaje: '10,5' });
    await tocar(ventana(m), 'Guardar');
    expect(alertaDe(ventana(m).el)).toBe('La reserva solo tiene 10 %.');
    await llenar(ventana(m), { porcentaje: '7,123' });
    await tocar(ventana(m), 'Guardar');
    expect(alertaDe(ventana(m).el)).toContain('máximo dos decimales');
    expect(m.api.enviados('/rubros')).toEqual([]);
    await llenar(ventana(m), { porcentaje: '7,5' });
    await tocar(ventana(m), 'Guardar');
    expect(m.api.enviados('/rubros')[0].cuerpo).toEqual({ nombre: 'Salud', porcentajePb: 750, ciiu: '' });
  });

  it('R2: mover puntos exige un motivo y sale de la reserva o de otro rubro (C6)', async () => {
    const m = await abrir({ 'POST /rubros/mover-puntos': {} }, 'coordinador');
    await tocar(m, 'Mover puntos');
    await llenar(ventana(m), { origenId: '2', destinoId: '1', porcentaje: '7' });
    await tocar(ventana(m), 'Mover');
    expect(m.api.enviados('/rubros/mover-puntos'), 'sin motivo').toEqual([]);
    await llenar(ventana(m), { motivo: 'Más agua' });
    await tocar(ventana(m), 'Mover');
    expect(m.api.enviados('/rubros/mover-puntos')).toEqual([expect.objectContaining({
      rol: 'coordinador', cuerpo: { origenId: 2, destinoId: 1, puntosPb: 700, motivo: 'Más agua' },
    })]);
    expect((ventana(m).el as HTMLDialogElement).open).toBe(false);
  });

  it('R5: anular un contrato pide un motivo', async () => {
    const m = await abrir({ 'POST /asignaciones/1/anular': {} });
    await tocar(m, 'Anular Tanques de agua, Acueductos Ejemplo S.A.S.');
    await tocar(ventana(m), 'Anular');
    expect(m.api.enviados('/asignaciones/1/anular')).toEqual([]);
    await llenar(ventana(m), { motivo: 'Error de digitación' });
    await tocar(ventana(m), 'Anular');
    expect(m.api.enviados('/asignaciones/1/anular')[0].cuerpo).toEqual({ motivo: 'Error de digitación' });
  });

  it('R1: registra un actor y un compromiso con su respaldo', async () => {
    const m = await abrir({ 'POST /compromisos': {}, 'POST /actores': {}, 'GET /actores': [actor(), actor({ id: 2, nombre: 'ONG' })] });
    await tocar(m, 'Registrar compromiso');
    await llenar(ventana(m), { actorId: '2', valor: '200.000.000', respaldo: 'Convenio 9' });
    await tocar(ventana(m), 'Guardar');
    expect(m.api.enviados('/compromisos')[0].cuerpo).toEqual({ actorId: 2, valor: 200_000_000, respaldo: 'Convenio 9' });
  });

  it('R3: un proveedor sin aprobar se reconoce al elegirlo', async () => {
    const { el } = await abrir({ 'GET /proveedores': [proveedor(), proveedor({ id: 2, razonSocial: 'Nueva', estado: 'revision' }), proveedor({ id: 3, razonSocial: 'Mala', estado: 'rechazado' })] });
    expect([...el.querySelectorAll('[name=proveedorId] option')].map(texto)).toEqual(['Elige un proveedor', 'Acueductos Ejemplo S.A.S.', 'Nueva (en revisión)', 'Mala (rechazado)']);
  });
});
