import { actor } from '../../../pruebas/datos';
import { Montaje, Rutas, accesibilidad, asentar, boton, demorada, falla, llenar, montar, texto, tocar } from '../../../pruebas/pruebas';
import { Modo } from '../../core/modo';
import { modo } from '../../core/sesion';
import { Cobertura } from './beneficiarios';
import { CoberturaAyuda } from './cobertura-ayuda';
import { EntregasPage } from './entregas-page';

const zona = { id: 8, divipola: '66001', municipio: 'Pereira', zona: 'La Florida', lat: 4.8, lon: -75.7, hogares: 40, fuente: 'x', sintetica: false };
const alerta = { id: 1, tipo: 'ayuda_duplicada', loteId: 2, divipola: '66001', municipio: 'Pereira', tipoAyuda: 'mercado', actores: ['Alcaldía', 'ONG'], beneficiarios: 6, entregas: 12, ventanaDias: 15, estado: 'abierta', creadaEn: '2026-12-01T10:00:00Z' };
const lote = (x = {}) => ({ id: 2, actorId: 1, actor: 'Alcaldía', entregas: 2, huella: 'a'.repeat(64), sintetico: false, creadoEn: '2026-12-01T10:00:00Z', integro: true, sellado: true, alertas: [], ...x });
const abrir = (rutas: Rutas = {}, cargo = 'coordinador') => montar(EntregasPage, { cargo, rutas: {
  'GET /actores': [actor()], 'GET /beneficiarios/zonas': [zona], 'GET /beneficiarios/alertas': [], 'GET /beneficiarios/lotes': [], 'GET /beneficiarios/entregas': [], ...rutas } });

async function escribir(m: Montaje<EntregasPage>, cedulas: string, sal = 'sal-de-prueba') {
  const poner = (campo: HTMLInputElement | HTMLSelectElement, valor: string) => {
    campo.value = valor;
    campo.dispatchEvent(new Event('input'));
    campo.dispatchEvent(new Event('change'));
  };
  poner(m.el.querySelectorAll<HTMLSelectElement>('select')[2], '8');
  poner(m.el.querySelector<HTMLInputElement>('[type=password]')!, sal);
  await llenar(m, { cedulas });
}

it('R13: las cédulas nunca salen del navegador: viaja solo el seudónimo, y la sal tampoco', async () => {
  const m = await abrir({ 'POST /beneficiarios/entregas': lote({ alertas: [alerta] }) });
  await escribir(m, '1.088.123.456\n42 123 456\n');
  expect(texto(m.el.querySelector('form [role=status]'))).toBe('2 cédulas listas');
  await tocar(m, 'Registrar entregas');
  const [{ cuerpo }] = m.api.enviados('/beneficiarios/entregas') as { cuerpo: { actorId: number; entregas: Record<string, string>[] } }[];
  expect(cuerpo.actorId).toBe(1);
  expect(cuerpo.entregas.map(({ beneficiario, fecha, ...resto }) => resto)).toEqual(Array(2).fill({ tipo: 'mercado', divipola: '66001', municipio: 'Pereira', zona: 'La Florida' }));
  expect(new Set(cuerpo.entregas.map((e) => e['beneficiario'])).size).toBe(2);
  const todo = JSON.stringify([m.api.pedidos, { ...localStorage }, { ...sessionStorage }]);
  for (const secreto of ['1088123456', '1.088.123.456', '42123456', 'sal-de-prueba']) expect(todo, secreto).not.toContain(secreto);
  expect(m.el.querySelector('textarea')!.value, 'se borran del formulario').toBe('');
  expect(texto(m.el)).toContain('Ayuda duplicada: 6 hogares de Pereira ya recibieron mercado de otro actor (Alcaldía, ONG).');
});

it('R13: una línea que no es una cédula detiene todo el lote, sin mandar nada', async () => {
  const m = await abrir({ 'POST /beneficiarios/entregas': lote() });
  await escribir(m, '1088123456\nMaría');
  expect(texto(m.el.querySelector('form [role=status]'))).toBe('1 cédulas listas · 1 líneas sin un número válido');
  await tocar(m, 'Registrar entregas');
  expect(texto(m.el.querySelector('form [role=alert]'))).toBe('Escribe una cédula por línea, solo con números.');
  expect(m.api.enviados('/beneficiarios/entregas')).toEqual([]);
});

it('R1: registra el ordenador o quien coordina; los demás ven las entregas', async () => {
  const { el } = await abrir({}, 'tesorero');
  expect(boton(el, 'Registrar entregas').disabled).toBe(true);
  expect(boton(el, /^Últimas entregas/).getAttribute('aria-selected')).toBe('true');
});

it('R8: un lote alterado o sin bloque no se muestra como íntegro', async () => {
  const { el } = await abrir({ 'GET /beneficiarios/lotes': [lote(), lote({ id: 3, integro: false }), lote({ id: 4, sellado: false })] });
  expect([...el.querySelectorAll('#v-lotes tbody tr')].map((f) => texto(f.children[3]).replace('aaaaaaaaaaaaaaaa…', '').trim()))
    .toEqual(['Íntegro y sellado', 'Alterado después de sellar', 'Sin bloque en la cadena']);
  expect(await accesibilidad(el)).toEqual([]);
});

it('R9: si no se pueden leer las entregas lo dice y deja reintentar', async () => {
  const m = await abrir({ 'GET /beneficiarios/lotes': falla(500) });
  expect(texto(m.el.querySelector('[role=alert]'))).toContain('No se pudieron leer las entregas');
  m.api.rutas['GET /beneficiarios/lotes'] = [lote()];
  await tocar(m, 'Reintentar');
  expect(m.el.querySelectorAll('#v-lotes tbody tr')).toHaveLength(1);
});

const cobertura = (x: Partial<Cobertura> = {}): Cobertura => ({
  divipola: '66001', municipio: 'Pereira', zona: 'La Florida', lat: 4.8, lon: -75.7, hogares: 40, entregas: '<5', atendidos: '<5', duplicados: 0, indice: null, estado: 'de_menos', sintetica: false, ...x });

it('R9: la ayuda por zona respeta el «<5» y dice el estado con palabras, no solo con color', async () => {
  const { el } = await montar(CoberturaAyuda, { rutas: { 'GET /beneficiarios/cobertura': [cobertura(), cobertura({ zona: '', estado: 'sin_dato', hogares: null, entregas: 8, indice: 1.256 })], 'GET /beneficiarios/alertas': [alerta] } });
  expect([...el.querySelectorAll('tbody tr')].map((f) => [...f.children].map(texto))).toEqual([
    ['La FloridaPereira · 66001', '− Ayuda de menos', '40', '<5', '<5', '0', '—'], ['Todo el municipioPereira · 66001', '? Sin dato de afectados', 'Sin dato', '8', '<5', '0', '1,26']]);
  expect(texto(el.querySelector('.alertas'))).toContain('6 hogares de Pereira recibieron mercado de Alcaldía, ONG en menos de 15 días.');
});

it('R9: si cambian el tipo de ayuda antes de que conteste, manda lo último que pidieron', async () => {
  const mercado = demorada<Cobertura[]>();
  const m = await montar(CoberturaAyuda, { rutas: { 'GET /beneficiarios/alertas': [],
    'GET /beneficiarios/cobertura': (p: { params: Record<string, string> }) => (p.params['tipo'] === 'mercado' ? mercado.promesa : [cobertura({ zona: 'Agua' })]) } });
  m.f.componentInstance.tipoAyuda.set('agua');
  await asentar(m.f);
  mercado.llegar([cobertura({ zona: 'Mercado' })]);
  await asentar(m.f);
  expect(texto(m.el.querySelector('tbody td'))).toContain('Agua');
});

it('R9: con datos reales y sin nada registrado, dice quién lo registra', async () => {
  modo.set({ modo: 'real' } as Modo);
  const { el } = await montar(CoberturaAyuda, { rutas: { 'GET /beneficiarios/cobertura': [], 'GET /beneficiarios/alertas': [] } });
  expect(texto(el.querySelector('.empty'))).toBe('Aún no hay zonas ni entregas reales: las registran los actores en Entregas.');
});
