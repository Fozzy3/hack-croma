import { accesibilidad, falla, montar, texto } from '../../../pruebas/pruebas';
import { modo } from '../../core/sesion';
import { ReportesCiudadanos } from './reportes-ciudadanos';

const reporte = { id: 1, tipo: 'no_llego', tipoNombre: 'No llegó', municipio: 'Pereira', departamento: 'Risaralda', lat: 4.8, lon: -75.7, reportes: '<5', vecinos: 1, contratos: 1, valor: 80_000_000, estado: 'abierta', abiertaEn: '', ultimoEn: '2026-12-01T10:00:00Z', verificado: false,
  principales: [{ fuente: 'secop', id: '1', objeto: 'Tanques', proveedor: 'A', valor: 80_000_000 }], muestras: ['<img src=x onerror=alert(1)> no llegó'] };

it('R6: los reportes ciudadanos se dicen sin verificar, con «<5» y sin interpretar su texto', async () => {
  const { el } = await montar(ReportesCiudadanos, { rutas: { 'GET /veeduria/alertas': [reporte] } });
  expect(texto(el.querySelector('.badge'))).toBe('Reporte ciudadano, sin verificar');
  expect(texto(el.querySelector('li'))).toContain('<5 reportes de 1 persona.');
  expect(texto(el.querySelector('q'))).toContain('<img src=x');
  expect(el.querySelector('img')).toBeNull();
  expect(await accesibilidad(el)).toEqual([]);
});

it('R6: con el módulo apagado la sección no aparece; con datos reales vacíos, lo dice', async () => {
  const m = await montar(ReportesCiudadanos, { rutas: { 'GET /veeduria/alertas': falla(404) } });
  expect(texto(m.el)).toBe('');
  m.f.componentInstance.error.set(false);
  modo.set({ modo: 'real', fuente: '', corte: null });
  await m.f.whenStable();
  expect(texto(m.el)).toContain('Aún no hay reportes ciudadanos reales.');
});
