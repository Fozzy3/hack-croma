import { TestBed } from '@angular/core/testing';

import { asentar, boton, demorada, falla, montar, texto, tocar } from '../../../pruebas/pruebas';
import { ConfirmarPage } from './confirmar-page';
import { MAXIMO, achicarFoto, bytesDe, medidas } from './foto';
import { hojaQr } from './hoja-qr';

const entrega = { item: 'Tanques', unidad: 'unidades', cantidad: 80, municipio: 'Pereira', telegram: null, aviso: 'Es un simulacro.' };
const recibo = { ticket: 'R-1', respuesta: 'no_llego', foto: false, aviso: 'Guárdalo.' };
const abrir = (rutas = {}) => montar(ConfirmarPage, { rutas: { 'GET /entregas/confirmar/a%2Fb': entrega, 'POST /entregas/confirmar/a%2Fb': recibo, ...rutas }, entradas: { token: 'a/b' } });
const escoger = async (m: Awaited<ReturnType<typeof abrir>>) => {
  m.el.querySelectorAll<HTMLInputElement>('[type=radio]')[1].click();
  await asentar(m.f);
};
/** Un canvas que entrega la foto con el peso que se le diga en cada intento. */
const lienzo = (...pesos: number[]) => {
  vi.stubGlobal('createImageBitmap', vi.fn().mockResolvedValue({ width: 4000, height: 3000, close: vi.fn() }));
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue({ drawImage: vi.fn() } as never);
  return vi.spyOn(HTMLCanvasElement.prototype, 'toDataURL').mockImplementation(() => `data:image/jpeg;base64,${'A'.repeat(Math.ceil((pesos.shift()! * 4) / 3))}`);
};
const foto = (m: Awaited<ReturnType<typeof abrir>>) => {
  const campo = m.el.querySelector<HTMLInputElement>('[type=file]')!;
  Object.defineProperty(campo, 'files', { value: [new File(['x'], 'f.jpg')] });
  campo.dispatchEvent(new Event('change'));
};

it('R5: cualquiera responde desde el QR, sin sesión ni datos personales', async () => {
  const m = await abrir();
  expect(texto(m.el)).toContain('Orden de entrega: 80 unidades de Tanques en Pereira.');
  expect(boton(m.el, 'Enviar respuesta').disabled).toBe(true);
  await escoger(m);
  await tocar(m, 'Enviar respuesta');
  expect(m.api.enviados('/entregas/confirmar/a%2Fb').map((p) => p.cuerpo)).toEqual([{ respuesta: 'no_llego', foto: null }]);
  expect(texto(m.el.querySelector('[role=status]'))).toContain('Recibimos tu respuesta R-1.');
});

it('R5: un código que no existe se dice; si el envío falla se puede repetir', async () => {
  expect(texto((await montar(ConfirmarPage, { rutas: { 'GET /entregas/confirmar/x': falla(404, { error: 'Ese código no existe' }) }, entradas: { token: 'x' } })).el.querySelector('[role=alert]'))).toBe('Ese código no existe');
  TestBed.resetTestingModule();
  const m = await abrir({ 'POST /entregas/confirmar/a%2Fb': falla(0, null) });
  await escoger(m);
  await tocar(m, 'Enviar respuesta');
  expect(texto(m.el.querySelector('[role=alert]'))).toBe('no se pudo contactar la API');
  expect(boton(m.el, 'Enviar respuesta').disabled).toBe(false);
});

it('R5: mientras se achica la foto no se puede enviar: si no, la evidencia se perdería callada', async () => {
  const m = await abrir();
  const imagen = demorada<unknown>();
  lienzo(1000);
  vi.stubGlobal('createImageBitmap', () => imagen.promesa);
  await escoger(m);
  foto(m);
  await asentar(m.f);
  expect(boton(m.el, /Enviar respuesta|Preparando/).disabled).toBe(true);
  imagen.llegar({ width: 10, height: 10, close: vi.fn() });
  await asentar(m.f);
  await tocar(m, 'Enviar respuesta');
  expect((m.api.enviados('/entregas/confirmar/a%2Fb')[0].cuerpo as { foto: string }).foto).toMatch(/^data:image\/jpeg;base64,A+$/);
});

it('R5: una foto que no se puede leer no impide responder', async () => {
  const m = await abrir();
  vi.stubGlobal('createImageBitmap', () => Promise.reject(new Error()));
  await escoger(m);
  foto(m);
  await asentar(m.f);
  expect(texto(m.el.querySelector('[role=alert]'))).toContain('envía sin foto');
  expect(boton(m.el, 'Enviar respuesta').disabled).toBe(false);
});

it('R5: la foto se achica hasta que quepa, y si no cabe se dice', async () => {
  expect(medidas(4000, 3000)).toEqual([1600, 1200]);
  expect(medidas(100, 50), 'no agranda').toEqual([100, 50]);
  const pintar = lienzo(MAXIMO * 2, MAXIMO / 2);
  expect(bytesDe(await achicarFoto(new File([], 'f')))).toBeLessThanOrEqual(MAXIMO);
  expect(pintar).toHaveBeenCalledTimes(2);
  lienzo(MAXIMO * 3, MAXIMO * 3, MAXIMO * 3);
  await expect(achicarFoto(new File([], 'f'))).rejects.toThrow('pesando mucho');
});

it('R5: la hoja del QR no deja pasar código y no dice el valor', () => {
  const hoja = hojaQr('<svg onload="x"></svg>', { asignacionId: 1, web: 'https://k/"><script>1</script>', telegram: null }, '80 <b>Tanques</b>');
  expect(hoja).not.toContain('<script');
  expect(hoja).not.toContain('onload');
  expect(hoja).toContain('80 &lt;b&gt;Tanques');
  expect(hojaQr('<svg><path/></svg>', { asignacionId: 1, web: 'w', telegram: 't.me/x' }, 'q')).toContain('<svg><path/></svg>');
});
