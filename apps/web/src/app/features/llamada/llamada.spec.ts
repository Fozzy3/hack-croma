import { TestBed } from '@angular/core/testing';

import { alerta, factura, llamada } from '../../../pruebas/datos';
import { Montaje, Rutas, asentar, boton, demorada, falla, llenar, montar, texto, tocar } from '../../../pruebas/pruebas';
import { microfono, vozFalsa } from '../../../pruebas/voz';
import { rol } from '../../core/api';
import { Gasto } from '../../core/gasto';
import { Celular } from './celular';
import { CotejoPanel } from './cotejo-panel';
import { DenunciaAsistida } from './denuncia-asistida';
import { VerificacionPanel } from './verificacion-panel';
import { VozDispositivo } from './voz-dispositivo';

const entrante = { id: 9, agente: '', item: 'Tanques', municipio: 'Pereira', unidad: 'unidades', atributoTipo: 'marca', pregunta: '¿Cuántas unidades de «Tanques» llegaron a su hogar? ¿Y de qué marca eran?' };

describe('celular', () => {
  const abrir = async (frases: string[], rutas: Rutas = {}) => {
    const voz = vozFalsa(frases);
    const mic = microfono();
    const m = await montar(Celular, { rutas: { 'GET /llamadas/entrante': entrante, 'POST /llamadas/9/respuesta': {}, ...rutas }, entradas: { factura: 5, item: 'Tanques' }, cargo: 'supervisor' });
    const colgada = vi.fn();
    m.f.componentInstance.colgada.subscribe(colgada);
    return { ...m, voz, mic, colgada };
  };
  const llamar = async (m: Montaje<Celular>) => { await tocar(m, 'Llamar'); await asentar(m.f); };

  it('R5: la familia contesta con su voz y se guarda solo lo que confirmó', async () => {
    const m = await abrir(['sí', 'me llegaron tres', 'Rotoplas', 'sí, correcto']);
    await llamar(m);
    expect(m.api.enviados('/llamadas/9/respuesta').map((p) => p.cuerpo)).toEqual([{ cantidad: 3, atributo: 'Rotoplas' }]);
    expect(m.colgada).toHaveBeenCalledExactlyOnceWith(9);
    expect(texto(m.el.querySelector('[role=status]'))).toBe('Respuesta registrada.');
    expect(m.mic.pista.stop).toHaveBeenCalled();
  });

  it('R5: si dice que no era eso, vuelve a preguntar antes de guardar', async () => {
    const m = await abrir(['sí', 'ocho', 'no sé', 'no', 'dos', 'no sé', 'sí']);
    await llamar(m);
    expect(m.api.enviados('/llamadas/9/respuesta').map((p) => p.cuerpo)).toEqual([{ cantidad: 2 }]);
  });

  it('R5: si no está pendiente la lanza el supervisor, y así queda en la auditoría', async () => {
    let sonando = false;
    const m = await abrir([], { 'GET /llamadas/entrante': () => (sonando ? entrante : null), 'POST /facturas/5/llamadas': () => { sonando = true; return {}; }, 'GET /llamadas': [] });
    rol.set('coordinador');
    await llamar(m);
    expect(m.api.enviados('/facturas/5/llamadas').map((p) => p.rol)).toEqual(['supervisor']);
  });

  it('R5: también se contesta en la pantalla, sin micrófono', async () => {
    const m = await abrir([]);
    microfono(false);
    vi.stubGlobal('SpeechRecognition', undefined);
    await llamar(m);
    await llenar(m, { cantidad: '4' });
    await tocar(m, 'Enviar');
    expect(m.api.enviados('/llamadas/9/respuesta').map((p) => p.cuerpo)).toEqual([{ cantidad: 4 }]);
    expect(m.colgada).toHaveBeenCalledWith(9);
  });

  it('R5: en un celular que no sabe hablar, la familia igual contesta en la pantalla', async () => {
    const m = await abrir([]);
    vi.unstubAllGlobals();
    microfono();
    await llamar(m);
    expect(texto(m.el.querySelector('[role=status]'))).toBe(entrante.pregunta);
    await tocar(m, 'No llegó nada');
    expect(m.api.enviados('/llamadas/9/respuesta').map((p) => p.cuerpo)).toEqual([{ cantidad: 0 }]);
  });

  it('R5: «No llegó nada» y «No sé» son respuestas distintas', async () => {
    const m = await abrir([]);
    vi.stubGlobal('SpeechRecognition', undefined);
    await llamar(m);
    await tocar(m, 'No llegó nada');
    await llamar(m);
    await tocar(m, 'No sé');
    expect(m.api.enviados('/llamadas/9/respuesta').map((p) => p.cuerpo)).toEqual([{ cantidad: 0 }, { respuesta: 'no_sabe' }]);
  });

  it('R5: colgar sin contestar no guarda nada y la llamada sigue pendiente', async () => {
    const m = await abrir([]);
    await llamar(m);
    await tocar(m, 'Colgar');
    expect(m.api.enviados('/llamadas/9/respuesta')).toEqual([]);
    expect(m.colgada).toHaveBeenCalledExactlyOnceWith(null);
    expect(texto(m.el.querySelector('[role=status]'))).toBe('Quedó sin respuesta.');
    expect(m.voz.oidos.every((o) => o.abortado)).toBe(true);
  });

  it('R5: si la respuesta no se guarda, lo dice y no la da por registrada', async () => {
    const m = await abrir([], { 'POST /llamadas/9/respuesta': falla(409, { error: 'ya la cerraron' }) });
    await llamar(m);
    await tocar(m, 'No llegó nada');
    expect(texto(m.el.querySelector('[role=alert]'))).toBe('ya la cerraron.');
    expect(m.colgada).not.toHaveBeenCalled();
  });

  it('R5: si no se puede llamar dice por qué y deja volver a intentar', async () => {
    const m = await abrir([], { 'GET /llamadas/entrante': falla(0, null) });
    await llamar(m);
    expect(texto(m.el.querySelector('[role=status]'))).toBe('No se pudo llamar: no se pudo contactar la API.');
    expect(boton(m.el, 'Llamar')).toBeTruthy();
  });

  it('R5: la voz nunca dice cuántos se esperan, y con «no» a la primera pregunta se despide', async () => {
    const { dicho } = vozFalsa(['no']);
    expect(await new VozDispositivo(() => undefined).preguntar('Marta', entrante)).toBeNull();
    expect(dicho.at(-1)).toBe('Con gusto llamamos en otro momento. Que esté muy bien.');
  });

  it('R5: tras dos intentos sin entender, pasa a la pantalla en vez de inventar', async () => {
    const { dicho } = vozFalsa(['sí', 'aló', 'quién habla']);
    expect(await new VozDispositivo(() => undefined).preguntar('Marta', entrante)).toBeNull();
    expect(dicho.at(-1)).toBe('No le pude entender. Por favor responda en la pantalla.');
  });
});

describe('cotejo', () => {
  it('R5: compara lo reportado con la factura solo cuando ya contestaron', async () => {
    const m = await montar(CotejoPanel, { rutas: { 'GET /alertas': [alerta({ tipo: 'telefono_compartido', facturaId: 5, evidencia: 'Dos familias' }), alerta()] } });
    const gasto = TestBed.inject(Gasto);
    gasto.facturas.set([factura()]);
    gasto.llamadas.set([
      llamada({ id: 3, simulada: false, familia: 'F3', respuesta: null, cantidadEsperada: null }),
      llamada({ id: 1, familia: 'F1', veredicto: 'entrega_incompleta', cantidadEsperada: 4, cantidadReportada: 1, familiasMismoTelefono: 2 }),
      llamada({ id: 2, familia: 'F2', veredicto: 'confirmado', cantidadEsperada: 4, cantidadReportada: 4 }),
    ]);
    await asentar(m.f);
    expect([...m.el.querySelectorAll('tbody tr')].map((f) => [...f.children].map(texto))).toEqual([
      ['F1 (simulada) Teléfono compartido con 1 familia(s) más', '4', '1', 'Entrega incompleta: faltan 3 Preparar denuncia'],
      ['F2 (simulada)', '4', '4', 'Cuadra con la factura'],
      ['F3', '—', '—', 'Sin contestar'],
    ]);
    expect([...m.el.querySelectorAll('ul.small li')].map(texto)).toEqual(['Factura #5 (abierta): Dos familias']);
  });
});

describe('denuncia asistida', () => {
  const borrador = { llamadaId: 9, aplica: true, veredicto: 'no_recibio', motivo: null, aviso: 'No se envía sola.', markdown: '# Denuncia', entidades: [
    { codigo: 'CGR', nombre: 'Contraloría', cuando: 'Si hay plata pública.', canal: 'Web.', url: 'https://contraloria.gov.co', recomendada: true }] };
  const abrir = (b: unknown = borrador) => montar(DenunciaAsistida, { rutas: { 'GET /llamadas/9/denuncia': b }, entradas: { llamada: 9 } });

  it('R13: orienta a qué entidad acudir y deja editar el borrador, pero nunca lo envía', async () => {
    const escribir = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal('navigator', Object.assign(Object.create(navigator), { clipboard: { writeText: escribir } }));
    const m = await abrir();
    expect(texto(m.el.querySelector('li'))).toContain('Contraloría (recomendada): Si hay plata pública.');
    await tocar(m, 'Preparar denuncia');
    const caja = m.el.querySelector('textarea')!;
    caja.value = '# Editada';
    caja.dispatchEvent(new Event('input'));
    await tocar(m, 'Copiar');
    expect(escribir).toHaveBeenCalledExactlyOnceWith('# Editada');
    expect(m.api.pedidos.every((p) => p.metodo === 'GET')).toBe(true);
  });

  it('R13: si no aplica no muestra nada; si no deja copiar, lo dice', async () => {
    expect(texto((await abrir({ ...borrador, aplica: false })).el)).toBe('');
    TestBed.resetTestingModule();
    vi.stubGlobal('navigator', Object.assign(Object.create(navigator), { clipboard: { writeText: () => Promise.reject(new Error()) } }));
    const m = await abrir();
    await tocar(m, 'Preparar denuncia');
    await tocar(m, 'Copiar');
    expect(texto(m.el.querySelector('[role=status]'))).toContain('cópielo a mano');
  });
});

it('R13: al pasar de una llamada a otra, el borrador nunca es el del caso anterior', async () => {
  const caso = (markdown: string) => ({ aplica: true, aviso: '', entidades: [], markdown });
  const lenta = demorada<unknown>();
  const m = await montar(DenunciaAsistida, { rutas: { 'GET /llamadas/1/denuncia': lenta.promesa, 'GET /llamadas/2/denuncia': caso('dos') }, entradas: { llamada: 1 } });
  m.f.componentRef.setInput('llamada', 2);
  await asentar(m.f);
  lenta.llegar(caso('uno'));
  await asentar(m.f);
  expect(m.f.componentInstance.borrador()?.markdown).toBe('dos');
});

describe('sorteo de a quién llamar', () => {
  const sorteo = { id: 1, semillaSha256: 'abc', semilla: null as string | null, regla: '', porcentaje: 30, elegibles: 2, huellaEntregas: '', huellaPesos: 'p', reveladoEn: null, verificado: false,
    entregas: [{ id: 5, total: 1, peso: 4, riesgos: ['nuevo'] }], seleccion: [{ facturaId: 5, total: 1, motivo: 'azar', puntaje: 1, peso: 4, umbral: 1 }] };
  const abrir = (s: unknown, cargo: string) => montar(VerificacionPanel, { cargo, rutas: {
    'GET /llamadas/sorteos': { regla: 'Al azar', sorteos: s ? [s] : [] }, 'POST /llamadas/sorteos': sorteo, 'POST /llamadas/sorteos/1/revelar': { ...sorteo, semilla: 's', verificado: true } } });

  it('R8: lo hace un cargo y lo revela otro; antes de revelar no dice a quién le tocó', async () => {
    const m = await abrir(null, 'coordinador');
    await tocar(m, 'Sortear a quién llamar');
    expect(texto(m.el)).toContain('Falta revelarlo.');
    expect(texto(m.el)).not.toContain('Le toca a la factura');
    expect(boton(m.el, 'Revelar').disabled).toBe(true);
    rol.set('supervisor');
    await asentar(m.f);
    await tocar(m, 'Revelar');
    expect(texto(m.el)).toContain('Verificado en la cadena.');
    expect(texto(m.el)).toContain('Le toca a la factura #5, por sorteo.');
    expect(texto(m.el), 'la probabilidad no pasa de 100').toContain('peso 4, 100 % (nuevo)');
  });

  it('R8: un sorteo que no cuadra con la cadena se dice', async () => {
    expect(texto((await abrir({ ...sorteo, semilla: 's', verificado: false }, 'supervisor')).el)).toContain('NO verifica: revisa la auditoría.');
  });
});
