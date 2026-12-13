import { Rutas, accesibilidad, asentar, boton, falla, montar, texto, tocar } from '../../../pruebas/pruebas';
import { AgentePanel } from './agente-panel';
import { AtacaPage } from './ataca-page';

const corrida = (x = {}) => ({ id: 1, semilla: 7, n: 2, origen: 'manual', rol: null, estado: 'terminada', procesados: 2, frenados: 1, retenidos: 0, pasaron: 1, errores: 0, porRegla: { C1: 1 },
  porTipo: { exceso_cupo: { frenados: 1 }, cufe: { pasaron: 1 } }, pesosEnJuego: 100, pesosQuePasaron: 40, milisegundos: 1500, error: null, iniciadaEn: '2026-12-01T10:00:00Z', terminadaEn: null, ...x });
const propuesta = { id: 3, corridaId: 1, semilla: 7, numero: 2, tipo: 'cufe', variante: 'con_espacios', descripcion: 'CUFE con espacios', parametros: { cufe: 'x', traza: ['Factura', 'Pago'] }, pesos: 40, reglaPropuesta: 'Normalizar el CUFE' };
const fila = (numero: number) => ({ numero, tipo: 'cufe', variante: '', descripcion: 'd', clase: 'PASO', regla: null, detalle: 'salió', pesos: 40 });
const agente = (rutas: Rutas = {}) => ({ 'GET /demo/redteam': { corridas: [corrida()], ultima: corrida(), enCurso: null, pendientes: 1 }, 'GET /demo/redteam/propuestas': [propuesta], ...rutas });
const resultado = (numero: number, frenado = true) => ({ numero, pasos: [{ tipo: 'ataque', rol: 'ordenador', accion: 'Contratar', resultado: 'Rechazado' }], frenado, llave: 'Cupo', regla: 'C1', mensaje: 'No cabe', bloque: { id: 9, contenido: '', hash: 'a'.repeat(64) },
  cadenaIntegra: true, bloquesSellados: 3, pesosEnJuego: 100, pesosGirados: frenado ? 0 : 100, milisegundos: 5 });
const ataque = (numero: number) => ({ numero, titulo: `Fraude ${numero}`, intento: 'i', llave: '', caso: '', fuente: 'https://caso', evidencia: 'A' });
const abrir = (rutas: Rutas = {}) => {
  vi.stubGlobal('matchMedia', () => ({ matches: true, addEventListener: () => undefined }));
  return montar(AtacaPage, { rutas: { ...agente(), 'GET /demo/ataques': [ataque(1), ataque(2)], 'POST /demo/ataques/1': resultado(1), 'POST /demo/ataques/2': resultado(2, false), ...rutas } });
};

it('R6: corre los fraudes y el marcador suma cuánto se intentó sacar y cuánto salió', async () => {
  const m = await abrir();
  await tocar(m, 'Correr los 2');
  for (let i = 0; i < 5; i++) await asentar(m.f);
  expect([...m.el.querySelectorAll('.marcador__cifra')].map(texto)).toEqual(['2', '1', '$ 200', '$ 100']);
  expect(texto(m.el.querySelector('#ataque-1 .llave__titulo'))).toBe('Frenado por la llave «Cupo» · regla C1');
  expect(texto(m.el.querySelector('#ataque-2 [role=alert]')), 'si uno pasa, se dice').toContain('Este intento no se frenó: $ 100 girados.');
  expect(await accesibilidad(m.el)).toEqual([]);
});

it('R6: si un ataque no corre no cuenta como frenado', async () => {
  const m = await abrir({ 'POST /demo/ataques/1': falla(500) });
  boton(m.el.querySelector('#ataque-1')!, 'Intentar robar').click();
  await asentar(m.f);
  expect(texto(m.el.querySelector('#ataque-1 [role=alert]'))).toContain('No se pudo correr el ataque');
  expect(texto(m.el.querySelector('.marcador__cifra'))).toBe('0');
});

describe('agente atacante', () => {
  it('R6: sigue la ráfaga en vivo y trae solo los intentos nuevos', async () => {
    const vueltas = [{ corrida: corrida({ estado: 'corriendo', procesados: 1 }), intentos: [fila(1)] }, { corrida: corrida(), intentos: [fila(2)] }];
    const m = await montar(AgentePanel, { rutas: agente({ 'POST /demo/redteam?n=50': corrida({ estado: 'corriendo', procesados: 0 }), 'GET /demo/redteam/1': () => vueltas.shift() }) });
    await tocar(m, 'Lanzar ráfaga en vivo (50)');
    expect(m.el.querySelector('[role=progressbar]')!.getAttribute('aria-valuenow')).toBe('50');
    await vi.waitFor(() => expect(m.api.pedidos.filter((p) => p.ruta === '/demo/redteam/1').map((p) => p.params)).toEqual([{ desde: '0' }, { desde: '1' }]), 3000);
    await asentar(m.f);
    expect([...m.el.querySelectorAll('.feed__que')].map((x) => texto(x).slice(0, 2))).toEqual(['#2', '#1']);
    expect(boton(m.el, 'Lanzar ráfaga en vivo (50)').disabled).toBe(false);
  });

  it('R6: si la ráfaga se corta, lo dice y deja lanzar otra', async () => {
    const m = await montar(AgentePanel, { rutas: agente({ 'POST /demo/redteam?n=50': corrida({ estado: 'corriendo' }), 'GET /demo/redteam/1': falla(0, null) }) });
    await tocar(m, 'Lanzar ráfaga en vivo (50)');
    expect(texto(m.el.querySelector('[role=alert]'))).toContain('no se pudo contactar la API');
    expect(boton(m.el, 'Lanzar ráfaga en vivo (50)').disabled).toBe(false);
  });

  it('R6: si se corta la que ya venía corriendo, tampoco se queda pegado', async () => {
    const m = await montar(AgentePanel, { rutas: agente({ 'GET /demo/redteam': { corridas: [], ultima: null, enCurso: 1, pendientes: 0 }, 'GET /demo/redteam/1': falla(500) }) });
    expect(m.el.querySelector('[role=alert]')).not.toBeNull();
    expect(boton(m.el, 'Lanzar ráfaga en vivo (50)').disabled).toBe(false);
  });

  it('R6: lo que pasó queda en la cola y lo resuelve una persona con su motivo', async () => {
    const m = await montar(AgentePanel, { cargo: 'supervisor', rutas: agente({ 'POST /demo/redteam/propuestas/3/aceptar': {} }) });
    expect(texto(m.el.querySelector('.propuesta'))).toContain('Habría salido $ 40. Corrida #1, intento 2, semilla 7');
    const motivo = m.el.querySelector<HTMLInputElement>('.propuesta input')!;
    motivo.value = 'Cierra el hueco';
    motivo.dispatchEvent(new Event('input'));
    await tocar(m, 'Aceptar');
    expect(m.api.enviados('/demo/redteam/propuestas/3/aceptar')).toEqual([expect.objectContaining({ rol: 'supervisor', cuerpo: { motivo: 'Cierra el hueco' } })]);
    expect(texto(m.el.querySelector('.cola'))).toBe('No hay propuestas pendientes.');
  });
});
