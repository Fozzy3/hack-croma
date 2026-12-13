import { TestBed } from '@angular/core/testing';

import { Montaje, Pedido, Rutas, accesibilidad, asentar, falla, llenar, montar, texto, tocar } from '../../../pruebas/pruebas';
import { microfono, vozFalsa } from '../../../pruebas/voz';
import { CLAVE_CIUDADANO } from '../../core/api';
import { modo } from '../../core/sesion';
import { Celular } from '../llamada/celular';
import { CasoDetalle } from './caso-detalle';
import { Caso, Ciudadania } from './ciudadania';
import { CiudadaniaPage } from './ciudadania-page';
import { RutasPanel } from './rutas-panel';

/** El agente de ElevenLabs de mentira: anota que no llegó nada y cuelga él. */
vi.mock('@elevenlabs/client', () => ({ Conversation: { startSession: async (o: {
  clientTools: { registrar_respuesta: (r: object) => Promise<string> }; onDisconnect: (d: { reason: string }) => void;
}) => {
  setTimeout(() => void o.clientTools.registrar_respuesta({ cantidad: 0 }).then(() => o.onDisconnect({ reason: 'agent' })));
  return { endSession: async () => undefined };
} } }));

const caso = (x: Partial<Caso> = {}): Caso => ({
  numero: 'KC-4821-0937', ruta: 'peticion', estado: 'borrador', urgente: false, ayudaId: 3, entidad: 'Alcaldía de Pereira', municipio: 'Pereira',
  hechos: 'No me llegó.', pide: 'Una respuesta.', documento: '# Derecho de petición\n\n## Hechos\n- No me llegó.', huella: null,
  creadoEn: '2026-12-13T07:00:00Z', presentadoEl: null, presentadoEn: null, radicado: null, limite: null, vencido: false, eventos: [], ...x,
});
const ruta = (codigo: string, nombre: string) => ({ codigo, nombre, para: 'Para algo.', requisitos: ['Uno'], plazo: 'Quince días.', donde: 'En la ventanilla.', fuentes: [{ nombre: 'Ley', url: 'https://ejemplo.gov.co' }] });
const orientacion = (recomendada = 'peticion') => ({
  consejo: { ruta: recomendada, porque: 'Es gratis.' }, aviso: 'Es orientación y no reemplaza a un abogado.',
  rutas: [ruta('peticion', 'Derecho de petición'), ruta('veeduria', 'Veeduría ciudadana'), ruta('tutela', 'Acción de tutela')],
  personas: [{ nombre: 'Defensoría del Pueblo', telefono: '01 8000 914 814', cuando: 'Orientación gratis.' }],
});
const guia = { 'GET /ciudadania/rutas': (p: Pedido) => orientacion(p.params['urgente'] ? 'tutela' : p.params['colectivo'] ? 'veeduria' : 'peticion') };
const cuenta = { ayudas: [{ id: 3, item: 'Tanques', unidad: 'unidades', municipio: 'Pereira', entidad: 'Alcaldía', etapa: 'pagada', respuesta: 'no' }], novedades: [], casos: [caso()] };

beforeEach(() => {
  localStorage.removeItem(CLAVE_CIUDADANO);
  sessionStorage.clear();
  modo.set(null);
});

describe('la llamada sigue con las rutas', () => {
  const entrante = { id: 9, agente: '', item: 'Tanques', municipio: 'Pereira', unidad: 'unidades', atributoTipo: null, pregunta: '¿Cuántas llegaron?' };
  const llamar = async (frases: string[], rutas: Rutas = {}) => {
    const voz = vozFalsa(frases);
    microfono();
    const m = await montar(Celular, { cargo: 'supervisor', entradas: { factura: 5, item: 'Tanques' }, rutas: {
      'GET /llamadas/entrante': entrante, 'POST /llamadas/9/respuesta': { pase: 'p1' }, 'POST /ciudadania/entrar': { clave: 'c1', ayudaId: 3 },
      'POST /ciudadania/casos': caso({ ruta: 'veeduria' }), 'POST /ciudadania/persona': null, ...rutas } });
    await tocar(m, 'Llamar');
    for (let i = 0; i < 8; i++) await asentar(m.f);
    return { ...m, voz };
  };

  it('no le llegó, elige veeduría, autoriza y oye el número del caso', async () => {
    const m = await llamar(['sí', 'ninguna', 'sí', 'sí', 'no', 'no', 'la veeduría', 'sí']);
    const [enviado] = m.api.enviados('/ciudadania/casos');
    expect(enviado.cuerpo).toMatchObject({ ruta: 'veeduria', ayudaId: 3, urgente: false, consentimiento: true });
    expect((enviado.cuerpo as { hechos: string }).hechos).toContain('no me llegó «Tanques»');
    expect(enviado.rol, 'a la ciudadanía no le va ningún cargo').toBeNull();
    expect(m.voz.dicho.at(-1)).toMatch(/4, 8, 2, 1.*Nadie lo ha presentado/);
  });

  it('si contestó el agente de ElevenLabs y no le llegó, el celular sigue con las rutas', async () => {
    const m = await llamar(['sí', 'no', 'no', 'la veeduría', 'sí'], { 'GET /llamadas/entrante': { ...entrante, agente: 'a1' } });
    expect(m.voz.dicho[0]).toContain('qué puede hacer');
    expect(m.api.enviados('/ciudadania/casos').map((p) => (p.cuerpo as { ruta: string }).ruta)).toEqual(['veeduria']);
  });

  it('si no autoriza, no se abre ningún caso ni se gasta el pase', async () => {
    const m = await llamar(['sí', 'ninguna', 'sí', 'sí', 'no', 'no', 'petición', 'no']);
    expect(m.api.enviados('/ciudadania/entrar')).toEqual([]);
    expect(m.api.enviados('/ciudadania/casos')).toEqual([]);
  });

  it('si pide una persona, queda anotado', async () => {
    const m = await llamar(['sí', 'ninguna', 'sí', 'quiero hablar con una persona']);
    expect(m.api.enviados('/ciudadania/persona').map((p) => p.cuerpo)).toEqual([{ pase: 'p1' }]);
    expect(m.voz.dicho.at(-1)).toContain('Defensoría');
  });

  it('si el caso no se abre, la voz lo dice', async () => {
    const m = await llamar(['sí', 'ninguna', 'sí', 'sí', 'no', 'no', 'petición', 'sí'], { 'POST /ciudadania/casos': falla(500) });
    expect(m.voz.dicho.at(-1)).toContain('No pude abrir el caso');
  });

  it('si le llegó completa, se despide sin ofrecer nada', async () => {
    const m = await llamar(['sí', 'tres', 'sí'], { 'POST /llamadas/9/respuesta': null });
    expect(TestBed.inject(Ciudadania).entrega()).toBeNull();
    expect(m.voz.dicho.join(' ')).not.toContain('petición');
  });
});

describe('las rutas en la pantalla', () => {
  const abrir = async (rutas: Rutas = {}) => {
    const m = await montar(RutasPanel, { rutas: { ...guia, 'POST /ciudadania/entrar': { clave: 'c1', ayudaId: 3 }, 'POST /ciudadania/casos': caso(), ...rutas } });
    TestBed.inject(Ciudadania).iniciar({ factura: 5, pase: 'p1', hechos: 'No llegó.' });
    await asentar(m.f);
    return m;
  };

  it('con urgencia manda primero al 123 y recomienda la tutela; sin ella, la petición', async () => {
    const m = await abrir();
    await tocar(m, 'Ver qué puedo hacer');
    await tocar(m, 'No');
    await tocar(m, 'No, solo a mí');
    expect(texto(m.el.querySelector('.consejo')?.parentElement)).toContain('Derecho de petición');
    TestBed.inject(Ciudadania).tocar({ paso: 'elegir', urgente: true });
    await asentar(m.f);
    expect(texto(m.el.querySelector('.notice'))).toContain('123');
    expect(texto(m.el.querySelector('.consejo')?.parentElement)).toContain('Acción de tutela');
    expect(texto(m.el)).toContain('no reemplaza a un abogado');
    expect(await accesibilidad(m.el)).toEqual([]);
  });

  it('si les pasó a varias familias recomienda la veeduría', async () => {
    const m = await abrir();
    for (const b of ['Ver qué puedo hacer', 'No', 'Sí, a varias']) await tocar(m, b);
    expect(texto(m.el.querySelector('.consejo')?.parentElement)).toContain('Veeduría ciudadana');
  });

  it('si la voz no entendió la urgencia, la pantalla la vuelve a preguntar', async () => {
    const m = await abrir();
    TestBed.inject(Ciudadania).estado.set({ paso: 'pausa', pausaEn: 'urgente', urgente: false, ruta: null, fallos: 0, silencio: false });
    await asentar(m.f);
    await tocar(m, 'Sí');
    expect(texto(m.el.querySelector('.notice'))).toContain('123');
  });

  it('si falla después de entrar, reintenta sin volver a gastar el pase', async () => {
    let falla1 = true;
    const m = await abrir({ 'POST /ciudadania/casos': () => (falla1 ? falla(503, { error: 'caída' }) : caso()) });
    for (const b of ['Ver qué puedo hacer', 'No', 'No, solo a mí', 'Elegir derecho de petición']) await tocar(m, b);
    m.el.querySelector<HTMLInputElement>('[name=acepto]')!.checked = true;
    await tocar(m, 'Abrir mi caso');
    expect(texto(m.el.querySelector('[role=alert]'))).toContain('No se abrió el caso');
    falla1 = false;
    m.el.querySelector<HTMLInputElement>('[name=acepto]')!.checked = true;
    await tocar(m, 'Abrir mi caso');
    expect(m.api.enviados('/ciudadania/entrar')).toHaveLength(1);
    expect(texto(m.el.querySelector('h2'))).toBe('Su caso es KC-4821-0937');
  });
});

describe('la página de la persona', () => {
  it('en la demo entra con una clave que solo viaja a sus rutas', async () => {
    const m = await montar(CiudadaniaPage, { rutas: { 'GET /modo': { modo: 'demo' }, 'POST /ciudadania/demo': { clave: 'c1', ayudaId: null }, 'GET /ciudadania/yo': cuenta } });
    await asentar(m.f);
    await tocar(m, 'Entrar como persona de ejemplo');
    expect(localStorage.getItem(CLAVE_CIUDADANO)).toBe('c1');
    expect(texto(m.el)).toContain('Tanques');
    expect(texto(m.el)).toContain('KC-4821-0937');
    expect(await accesibilidad(m.el)).toEqual([]);
  });

  it('el caso que abre aquí se muestra de una vez y queda en su lista', async () => {
    localStorage.setItem(CLAVE_CIUDADANO, 'c1');
    const m = await montar(CiudadaniaPage, { rutas: { ...guia, 'GET /modo': { modo: 'demo' }, 'GET /ciudadania/yo': { ...cuenta, casos: [] }, 'POST /ciudadania/casos': caso() } });
    await asentar(m.f);
    for (const b of [/No me llegó completa/, 'No', 'No, solo a mí', 'Elegir derecho de petición']) await tocar(m, b);
    m.el.querySelector<HTMLInputElement>('[name=acepto]')!.checked = true;
    await tocar(m, 'Abrir mi caso');
    expect(texto(m.el.querySelector('#t-caso'))).toContain('KC-4821-0937');
    await tocar(m, 'Volver a sus casos');
    expect(texto(m.el.querySelector('[aria-labelledby=t-casos]'))).toContain('KC-4821-0937');
  });

  it('si la demo se reinició, olvida la clave y deja volver a entrar', async () => {
    localStorage.setItem(CLAVE_CIUDADANO, 'vieja');
    const m = await montar(CiudadaniaPage, { rutas: { 'GET /modo': { modo: 'demo' }, 'GET /ciudadania/yo': falla(401, { error: 'esa clave no sirve' }) } });
    await asentar(m.f);
    expect(localStorage.getItem(CLAVE_CIUDADANO)).toBeNull();
    expect(texto(m.el)).toContain('Entrar como persona de ejemplo');
  });

  it('borrar pide confirmación y deja el celular limpio', async () => {
    localStorage.setItem(CLAVE_CIUDADANO, 'c1');
    const m = await montar(CiudadaniaPage, { rutas: { 'GET /modo': { modo: 'demo' }, 'GET /ciudadania/yo': cuenta, 'DELETE /ciudadania/yo': null } });
    await asentar(m.f);
    await tocar(m, 'Borrar mis casos y mis datos');
    expect(m.api.pedidos.some((p) => p.metodo === 'DELETE')).toBe(false);
    await tocar(m, 'Sí, borrar todo');
    expect(localStorage.getItem(CLAVE_CIUDADANO)).toBeNull();
    expect(texto(m.el.querySelector('[role=status]'))).toContain('Borramos sus casos');
  });
});

describe('un caso', () => {
  const abrir = async (k: Caso, rutas: Rutas = {}): Promise<Montaje<CasoDetalle> & { cambio: ReturnType<typeof vi.fn> }> => {
    const m = await montar(CasoDetalle, { entradas: { caso: k }, rutas });
    const cambio = vi.fn();
    m.f.componentInstance.cambio.subscribe(cambio);
    return { ...m, cambio };
  };

  it('autoriza exactamente el texto que se ve', async () => {
    const m = await abrir(caso(), { 'POST /ciudadania/casos/KC-4821-0937/autorizar': caso({ estado: 'autorizado' }) });
    await tocar(m, 'Lo leí y lo autorizo');
    const bytes = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(caso().documento));
    expect(m.api.enviados('/ciudadania/casos/KC-4821-0937/autorizar')[0].cuerpo)
      .toEqual({ huella: [...new Uint8Array(bytes)].map((b) => b.toString(16).padStart(2, '0')).join('') });
    expect(m.cambio).toHaveBeenCalledOnce();
  });

  it('autorizado no es presentado: eso lo anota la persona', async () => {
    const m = await abrir(caso({ estado: 'autorizado' }), { 'POST /ciudadania/casos/KC-4821-0937/presentado': caso({ estado: 'presentado' }) });
    expect(texto(m.el)).toContain('KUPO no lo presenta por usted');
    await llenar(m, { fecha: '2026-12-12', donde: 'Ventanilla' });
    await tocar(m, 'Anotar que lo presenté');
    expect(m.api.enviados('/ciudadania/casos/KC-4821-0937/presentado')[0].cuerpo).toMatchObject({ fecha: '2026-12-12', donde: 'Ventanilla' });
  });

  it('vencido el plazo, ofrece la tutela', async () => {
    const m = await abrir(caso({ estado: 'presentado', presentadoEl: '2026-11-01', presentadoEn: 'Ventanilla', limite: '2026-11-25', vencido: true }));
    const tutela = vi.fn();
    m.f.componentInstance.tutela.subscribe(tutela);
    await tocar(m, 'Preparar la tutela');
    expect(tutela).toHaveBeenCalledOnce();
    expect(await accesibilidad(m.el)).toEqual([]);
  });

  it('si el servidor no acepta, lo dice y no cambia nada', async () => {
    const m = await abrir(caso(), { 'POST /ciudadania/casos/KC-4821-0937/autorizar': falla(409, { error: 'el texto cambió' }) });
    await tocar(m, 'Lo leí y lo autorizo');
    expect(texto(m.el.querySelector('[role=alert]'))).toBe('el texto cambió.');
    expect(m.cambio).not.toHaveBeenCalled();
  });
});
