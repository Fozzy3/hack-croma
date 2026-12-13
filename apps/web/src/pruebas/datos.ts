import { Alerta, Factura, Llamada, Proveedor } from '../app/core/gasto';
import { Actor, Asignacion, Compromiso, Cuadre, Fase, Rubro } from '../app/features/cupo/cupo.service';
import { Rutas } from './pruebas';

/** Datos con los tipos del app: si cambia el contrato con la API, estas pruebas dejan de compilar. */

export const rubro = (x: Partial<Rubro> = {}): Rubro => ({
  id: 1, nombre: 'Agua', porcentajePb: 3000, tope: 300_000_000, asignado: 280_000_000, facturado: 50_000_000, pagado: 20_000_000,
  disponible: 20_000_000, excedente: 0, ...x,
});

/** El ejemplo de los requerimientos (sección 3): mil millones, agua al 30 % con 280 asignados y 10 % de reserva. */
export const cuadre = (x: Partial<Cuadre> = {}): Cuadre => ({
  total: 1_000_000_000, reservaPb: 1000,
  rubros: [rubro(), rubro({ id: 2, nombre: 'Vivienda', porcentajePb: 6000, tope: 600_000_000, asignado: 0, facturado: 0, pagado: 0, disponible: 600_000_000 })],
  ...x,
});

export const actor = (x: Partial<Actor> = {}): Actor =>
  ({ id: 1, nombre: 'Alcaldía de Pereira', tipo: 'publico', comprometido: 400_000_000, asignado: 280_000_000, ...x });

export const compromiso = (x: Partial<Compromiso> = {}): Compromiso =>
  ({ id: 1, actorId: 1, valor: 400_000_000, respaldo: 'Convenio 45 de 2026', vigente: true, verificado: true, ...x });

export const asignacion = (x: Partial<Asignacion> = {}): Asignacion => ({
  id: 1, actorId: 1, rubroId: 1, proveedor: 'Acueductos Ejemplo S.A.S.', municipio: 'Pereira, Risaralda', item: 'Tanques de agua',
  unidad: 'unidad', valor: 80_000_000, precioReferencia: null, rol: 'ordenador', estado: 'aceptada', regla: null, faltante: 0, ...x,
});

export const proveedor = (x: Partial<Proveedor> = {}): Proveedor => ({
  id: 1, nit: '999000001', razonSocial: 'Acueductos Ejemplo S.A.S.', fechaCreacion: '2015-01-01', ciiu: '3600', contratosPrevios: 4,
  inscritoEn: '2026-08-12', montoMaximo: null, asignado: 0, estado: 'aprobado', verificacion: null, ...x,
});

export const factura = (x: Partial<Factura> = {}): Factura => ({
  id: 5, asignacionId: 1, numero: 'EJ-101', fecha: '2026-09-01', cantidad: 80, total: 40_000_000, estado: 'registrada', nivel: 'amarillo',
  regla: null, faltante: 0, recibida: 0, dian: 'valida', dianSimulada: true, secop: 'sin_cobros', pendientes: [], ...x,
});

export const alerta = (x: Partial<Alerta> = {}): Alerta => ({
  id: 7, tipo: 'sobreprecio', proveedorId: null, asignacionId: 1, facturaId: null, sobre: 'Tanques de agua',
  evidencia: 'Cuesta 45 % más que la mediana.', estado: 'abierta', justificacion: null, creadaEn: '2026-09-02T10:00:00Z', ...x,
});

export const llamada = (x: Partial<Llamada> = {}): Llamada => ({ id: 1, facturaId: 5, simulada: true, respuesta: 'si', ...x });

export const fase = (x: Partial<Fase> = {}): Fase => ({
  numero: 2, nombre: 'Fase 2', dia: 40, declaratoria: '2026-08-10', fecha: '2026-09-18', hasta: '2026-11-07', topeDirecto: 750_000_000,
  porcentajeTope: 50, exigeJustificacion: true, reforzadaMinimo: 0, requisitos: ['Justificación obligatoria'], vigente: true, ...x,
});

/** Lo que pide cada pantalla del gasto al abrir. */
export const gasto = (x: Rutas = {}): Rutas => ({
  'GET /cuadre': cuadre(), 'GET /actores': [actor()], 'GET /compromisos': [compromiso()], 'GET /asignaciones': [asignacion()],
  'GET /cupo/fase': fase(), 'GET /proveedores': [proveedor()], 'GET /alertas': [], 'GET /alertas/precision': [], 'GET /facturas': [],
  'GET /llamadas': [], ...x,
});
