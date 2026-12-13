import { readFileSync } from 'node:fs';

import { alerta, asignacion, factura, gasto, llamada } from '../../../pruebas/datos';
import { Rutas, accesibilidad, asentar, boton, falla, llenar, montar, texto, tocar } from '../../../pruebas/pruebas';
import { leerFactura } from './factura-xml';
import { FacturasPage } from './facturas-page';
import { RegistrarFactura } from './registrar-factura';
import { porQueBloqueada, respuestas, verificada } from './textos';

const xml = (nombre: string) => readFileSync(`public/demo/${nombre}.xml`, 'utf8');
const CUFE = 'a'.repeat(96);
const datos = { numero: 'EJ-1', fecha: '2026-09-01', nit: '999000001', cufe: CUFE, cantidad: '1.000', precioUnitario: '$ 50.000' };

const abrir = async (rutas: Rutas = {}, unidad = 'unidad') => {
  const m = await montar(RegistrarFactura, { rutas, cargo: 'ordenador', entradas: { contrato: asignacion({ id: 4, unidad }) } });
  const registrada = vi.fn();
  m.f.componentInstance.registrada.subscribe(registrada);
  return { ...m, registrada };
};

async function cargarArchivo(m: Awaited<ReturnType<typeof abrir>>, archivo: File): Promise<void> {
  const entrada = m.el.querySelector<HTMLInputElement>('input[type=file]')!;
  Object.defineProperty(entrada, 'files', { configurable: true, value: [archivo] });
  entrada.dispatchEvent(new Event('change'));
  await asentar(m.f);
}
const valor = (el: HTMLElement, nombre: string) => el.querySelector<HTMLInputElement>(`[name=${nombre}]`)!.value;

it('R5: lee una factura electrónica de la DIAN, sola o dentro de su contenedor', () => {
  const leida = leerFactura(xml('factura-tanques'))!;
  expect(leida).toMatchObject({ numero: 'EJ-101', nit: '999000001' });
  expect(leida.cufe).toHaveLength(96);
  const dentro = `<AttachedDocument xmlns:cbc="urn:c"><cbc:Description><![CDATA[${xml('factura-tanques')}]]></cbc:Description></AttachedDocument>`;
  expect(leerFactura(dentro)).toEqual(leida);
});

it('R5: lo que no es una factura no llena nada, y con varias líneas no se inventa la cantidad', () => {
  for (const malo of ['', 'hola', '<html/>', '<AttachedDocument/>', '<Invoice']) expect(leerFactura(malo), malo).toBeNull();
  const linea = (n: number) => `<InvoiceLine><InvoicedQuantity>${n}</InvoicedQuantity></InvoiceLine>`;
  const dos = leerFactura(`<Invoice><ID>F1</ID>${linea(2)}${linea(3)}<LegalMonetaryTotal><PayableAmount>100</PayableAmount></LegalMonetaryTotal></Invoice>`);
  expect(dos).toEqual({ nit: '', numero: 'F1', cufe: '', fecha: '', cantidad: '', precioUnitario: '' });
  const inexacta = leerFactura(`<Invoice>${linea(3)}<LegalMonetaryTotal><PayableAmount>100</PayableAmount></LegalMonetaryTotal></Invoice>`);
  expect(inexacta).toMatchObject({ cantidad: '3', precioUnitario: '' });
});

it('R5: registra con pesos enteros, contra su contrato y como ordenador', async () => {
  const m = await abrir({ 'POST /facturas': {} });
  expect(await accesibilidad(m.el)).toEqual([]);
  await llenar(m, datos);
  await tocar(m, 'Registrar factura');
  expect(m.api.enviados('/facturas')).toEqual([expect.objectContaining({
    rol: 'ordenador', cuerpo: { ...datos, cantidad: 1000, precioUnitario: 50000, asignacionId: 4, maquinas: null, dias: null },
  })]);
  expect(m.registrada).toHaveBeenCalledExactlyOnceWith(true);
  expect(valor(m.el, 'numero')).toBe('');
});

it('R5: un valor ambiguo o un CUFE incompleto no se envía', async () => {
  const m = await abrir({ 'POST /facturas': {} });
  for (const malo of ['50,5', '1.5', '0', '-3']) {
    await llenar(m, { ...datos, precioUnitario: malo });
    await tocar(m, 'Registrar factura');
    expect(texto(m.el.querySelector('[role=alert]')), malo).toContain('números enteros mayores que cero');
  }
  await llenar(m, { ...datos, cufe: '' });
  await tocar(m, 'Registrar factura');
  expect(m.api.pedidos).toEqual([]);
});

it('R5: si una regla la bloquea dice cuál, por cuánto y que el intento quedó guardado', async () => {
  const m = await abrir({ 'POST /facturas': falla(409, { regla: 'F2', error: 'supera el contrato', faltante: 2_000_000 }) });
  await llenar(m, datos);
  await tocar(m, 'Registrar factura');
  expect(texto(m.el.querySelector('[role=alert]'))).toBe('Factura bloqueada: supera el contrato, por $ 2.000.000. El intento quedó en la auditoría.');
  expect(m.registrada).toHaveBeenCalledExactlyOnceWith(false);
  expect(valor(m.el, 'numero'), 'lo escrito no se pierde').toBe('EJ-1');
});

it('R5: si la API se cae no dice que la factura se bloqueó', async () => {
  const m = await abrir({ 'POST /facturas': falla(0, null) });
  await llenar(m, datos);
  await tocar(m, 'Registrar factura');
  expect(texto(m.el.querySelector('[role=alert]'))).toBe('No se registró: no se pudo contactar la API.');
  expect(m.registrada).not.toHaveBeenCalled();
});

it('R6: las horas de maquinaria piden máquinas y días, para detectar cantidades imposibles', async () => {
  const m = await abrir({ 'POST /facturas': {} }, 'Horas');
  await llenar(m, { ...datos, maquinas: '2', dias: '10' });
  await tocar(m, 'Registrar factura');
  expect(m.api.enviados('/facturas')[0].cuerpo).toMatchObject({ maquinas: 2, dias: 10 });
});

it('R5: el XML se lee en el navegador, sin mandarlo a la IA', async () => {
  const m = await abrir();
  await cargarArchivo(m, new File([xml('factura-tanques')], 'tanques.xml', { type: 'text/xml' }));
  expect(valor(m.el, 'numero')).toBe('EJ-101');
  expect(texto(m.el.querySelector('[role=status]'))).toBe('Datos leídos de tanques.xml. Revísalos antes de registrar.');
  expect(m.api.pedidos).toEqual([]);
});

it('R5: el PDF lo lee la IA, pero una persona confirma: no se registra solo', async () => {
  const m = await abrir({ 'POST /ai/facturas': { ...datos, cantidad: '10', precioUnitario: '', item: 'Tanques' } });
  await cargarArchivo(m, new File(['%PDF'], 'f.pdf', { type: 'application/pdf' }));
  expect([valor(m.el, 'cantidad'), valor(m.el, 'precioUnitario')]).toEqual(['10', '']);
  expect(texto(m.el.querySelector('[role=status]'))).toContain('La IA leyó f.pdf (Tanques) y puede equivocarse.');
  expect(m.api.pedidos.map((p) => p.ruta)).toEqual(['/ai/facturas']);
});

it('R5: si la IA falla o el archivo no sirve, se llena a mano', async () => {
  const m = await abrir({ 'POST /ai/facturas': falla(503, { error: 'sin IA' }) });
  await cargarArchivo(m, new File(['%PDF'], 'f.pdf', { type: 'application/pdf' }));
  expect(texto(m.el.querySelector('[role=alert]'))).toBe('No se leyó el PDF: sin IA. Puedes llenar los campos a mano.');
  expect(m.el.querySelector<HTMLInputElement>('input[type=file]')!.disabled).toBe(false);
  await cargarArchivo(m, new File(['<nota/>'], 'n.xml', { type: 'text/xml' }));
  expect(texto(m.el.querySelector('[role=alert]'))).toContain('no es una factura electrónica');
});

it('R5: cada bloqueo se dice en palabras, y lo simulado se dice', () => {
  expect(['F1', 'F3', 'F6', 'F7', 'F99'].map((regla) => porQueBloqueada(factura({ regla })))).toEqual(
    ['CUFE repetido', 'El NIT no es el del proveedor', 'La DIAN no tiene ese CUFE', 'Está anulada en la DIAN', 'Factura bloqueada']);
  expect(verificada(factura())).toBe('DIAN (simulada): válida. SECOP: sin cobros anteriores.');
  expect(verificada(factura({ dianSimulada: false, dian: 'sin_respuesta', secop: 'cobrada' }))).toBe('DIAN: no respondió. SECOP: ya se cobró en otro contrato.');
  expect(verificada(factura({ dian: null }))).toBe('');
});

it('R5: el resumen de la llamada cuenta cada respuesta y cuántas fueron simuladas', () => {
  const ronda = [llamada(), llamada(), llamada({ respuesta: 'no' }), llamada({ respuesta: null, simulada: false }), llamada({ facturaId: 99 })];
  expect(respuestas(factura(), ronda)).toBe('2 sí, 1 no, 1 sin contestar (3 simuladas)');
  expect(respuestas(factura(), [llamada({ simulada: false })]), 'con datos reales no hay simuladas').toBe('1 sí');
  expect(respuestas(factura(), [])).toBe('');
});

it('R5: la lista dice en qué va cada factura y lleva a su contrato', async () => {
  const { el } = await montar(FacturasPage, { rutas: gasto({
    'GET /facturas': [factura(), factura({ id: 6, numero: 'B', estado: 'bloqueada', regla: 'F1' }), factura({ id: 7, numero: 'P', estado: 'pagada' }), factura({ id: 8, numero: 'A', recibida: 80 })],
    'GET /alertas': [alerta({ asignacionId: null, facturaId: 8 })],
  }) });
  const filas = [...el.querySelectorAll('#v-facturas tbody tr')].map((f) => texto(f.lastElementChild));
  expect(filas).toEqual(['Faltan 80 de 80', 'CUFE repetido', 'Pagada', 'Una alerta espera al supervisor']);
  expect(boton(el, 'Tanques de agua').getAttribute('href')).toBe('/contrato/1');
});

it('R5: sin facturas o sin API, la lista lo dice', async () => {
  const m = await montar(FacturasPage, { rutas: gasto({ 'GET /facturas': falla(0, null) }) });
  expect(texto(m.el.querySelector('[role=alert]'))).toContain('No se pudieron leer las facturas');
  m.api.rutas['GET /facturas'] = [];
  await tocar(m, 'Reintentar');
  expect(texto(m.el.querySelector('#v-facturas'))).toContain('No hay facturas.');
});
