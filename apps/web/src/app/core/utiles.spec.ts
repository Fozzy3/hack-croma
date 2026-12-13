import '../../pruebas/pruebas';
import { factura } from '../../pruebas/datos';
import { campos, haceDias, hoy } from './formulario';
import { porLlamar } from './gasto';
import { paginaImprimible } from './imprimible';
import { cargarMunicipios } from './municipios';

it('R5: la fecha de hoy es la de Bogotá, aunque en UTC ya sea mañana', () => {
  vi.useFakeTimers({ now: new Date('2026-12-13T03:00:00Z') });
  expect(hoy()).toBe('2026-12-12');
});

it('R12: los días se dicen en palabras', () => {
  expect([0, 1, 3].map(haceDias)).toEqual(['desde hoy', 'hace 1 día', 'hace 3 días']);
});

it('R12: un formulario se lee por el nombre de sus campos', () => {
  const form = document.createElement('form');
  form.innerHTML = '<input name="a" value="1"><input name="b" value="dos"><input value="sin nombre">';
  let leido = {};
  form.addEventListener('submit', (e) => { e.preventDefault(); leido = campos(e); });
  form.dispatchEvent(new Event('submit', { cancelable: true }));
  expect(leido).toEqual({ a: '1', b: 'dos' });
});

it('R5: una factura está por llamar solo si la llamada es lo único que falta', () => {
  const falta = { motivo: 'Falta llamar a los beneficiarios', responsable: 'supervisor', dias: 0 };
  expect(porLlamar(factura({ pendientes: [falta] }))).toBe(true);
  expect(porLlamar(factura({ pendientes: [falta, { ...falta, motivo: 'Falta el recibido' }] }))).toBe(false);
  expect(porLlamar(factura({ estado: 'bloqueada', pendientes: [falta] }))).toBe(false);
  expect(porLlamar(factura())).toBe(false);
});

it('R6: el expediente impreso escapa el título y los datos', () => {
  const html = paginaImprimible('# Hola\n<img src=x onerror=alert(1)>', '</title><script>alert(1)</script>');
  expect(html).not.toMatch(/<script|<img/);
  expect(new DOMParser().parseFromString(html, 'text/html').title).toBe('</title><script>alert(1)</script>');
});

it('R9: si la lista de municipios no carga, lo dice en vez de dar una vacía', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('', { status: 500 })));
  await expect(cargarMunicipios()).rejects.toThrow('no se pudo leer la lista de municipios');
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(Response.json([['Cali', 'Valle del Cauca', 3.4, -76.5]])));
  expect(await cargarMunicipios()).toHaveLength(1);
});
