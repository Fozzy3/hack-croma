import { Montaje, asentar, demorada, falla, montar, texto, tocar } from '../../../pruebas/pruebas';
import { vozFalsa } from '../../../pruebas/voz';
import { RendicionMunicipio } from './rendicion-municipio';

type Lugar = [string, string, number, number];
const CALI: Lugar = ['Cali', 'Valle', 3.4, -76.5];
const PEREIRA: Lugar = ['Pereira', 'Risaralda', 4.8, -75.7];
const ruta = (l: Lugar) => `GET /rendicion/${encodeURIComponent(`${l[0]}, ${l[1]}`)}`;
const rendicion = (l: Lugar, x = {}) => ({
  guion: `Guion de ${l[0]}`, texto: `Guion de ${l[0]}`, hechos: { municipio: l[0], contratos: { total: 12, valor: null } }, huella: 'abc', sellado: true, audio: null,
  verificacion: { fuente: 'deepinfra', cifras: [{}], rechazadas: [{ frase: 'Fueron 99', cifras: ['99'], motivo: '99 no está en los hechos' }], plantillaPorRechazos: false, maximoRechazos: 2 }, ...x });

const sonados: string[] = [];
beforeEach(() => {
  sonados.length = 0;
  let n = 0;
  vi.spyOn(URL, 'createObjectURL').mockImplementation(() => `blob:${++n}`);
  vi.stubGlobal('Audio', class { onended = null; constructor(readonly src: string) {} play() { sonados.push(this.src); return Promise.resolve(); } pause() {} });
});
const abrir = (rutas: Record<string, unknown>): Promise<Montaje<RendicionMunicipio>> => montar(RendicionMunicipio, { rutas, entradas: { municipio: CALI } });

it('R9: lee la rendición en voz alta y muestra los hechos y las frases que descartó', async () => {
  const { dicho, sintesis } = vozFalsa();
  sintesis.termina = false;
  const m = await abrir({ [ruta(CALI)]: rendicion(CALI) });
  expect(dicho).toEqual(['Guion de Cali']);
  expect([...m.el.querySelectorAll('tbody tr')].map((f) => [...f.children].map(texto))).toEqual([['Contratos · total', '12'], ['Contratos · valor', 'sin dato']]);
  expect(texto(m.el.querySelector('.rechazos'))).toBe('Fueron 99 — 99 no está en los hechos.');
  await tocar(m, 'Detener');
  expect(sintesis.cancel).toHaveBeenCalled();
});

it('R9: sin voz en el navegador, el guion queda escrito; si falla, se puede reintentar', async () => {
  const m = await abrir({ [ruta(CALI)]: falla(500) });
  expect(texto(m.el.querySelector('[role=alert]'))).toContain('No se pudo preparar la rendición');
  m.api.rutas = { [ruta(CALI)]: rendicion(CALI) };
  await tocar(m, 'Reintentar');
  await tocar(m, 'Escuchar rendición de cuentas');
  expect(texto(m.el)).toContain('Este navegador no lee en voz alta: el guion está arriba.');
});

it('R9: al cambiar de municipio no suena el audio del anterior', async () => {
  const mp3 = demorada<Blob>();
  const m = await abrir({ [ruta(CALI)]: rendicion(CALI, { audio: '/a/cali' }), 'GET /a/cali': mp3.promesa, [ruta(PEREIRA)]: rendicion(PEREIRA, { audio: '/a/pereira' }), 'GET /a/pereira': new Blob(['p']) });
  m.f.componentRef.setInput('municipio', PEREIRA);
  await asentar(m.f);
  mp3.llegar(new Blob(['c']));
  await asentar(m.f);
  expect(texto(m.el.querySelector('.guion'))).toBe('Guion de Pereira');
  expect(sonados).toEqual(['blob:1']);
});

it('R9: al cerrar mientras llega el audio, no empieza a sonar solo', async () => {
  const mp3 = demorada<Blob>();
  const m = await abrir({ [ruta(CALI)]: rendicion(CALI, { audio: '/a/cali' }), 'GET /a/cali': mp3.promesa });
  m.f.destroy();
  mp3.llegar(new Blob(['c']));
  await new Promise((listo) => setTimeout(listo, 20));
  expect(sonados).toEqual([]);
});
