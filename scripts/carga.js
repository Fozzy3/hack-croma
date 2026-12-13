// Dispara asignaciones simultáneas contra un mismo rubro: el tope nunca se pasa (C8).
// Se corre con `make carga`. Deja datos en la base: no usar la de la demo.
import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';

const API = __ENV.API || 'http://localhost:8080';
const CABEN = 100;

export const options = {
  scenarios: { pico: { executor: 'shared-iterations', vus: 50, iterations: 500, maxDuration: '2m' } },
  thresholds: {
    checks: ['rate==1'],
    // Igual al lock_timeout de la API: más que eso y alguien habría recibido un 503.
    'http_req_duration{paso:asignar}': ['p(95)<5000'],
  },
};

// Un 409 es la respuesta correcta cuando ya no cabe.
http.setResponseCallback(http.expectedStatuses(200, 201, 204, 409));

function enviar(ruta, cuerpo, rol = 'coordinador', paso = 'preparar') {
  return http.post(API + ruta, JSON.stringify(cuerpo), {
    headers: { 'Content-Type': 'application/json', 'X-Rol': rol },
    tags: { paso },
  });
}

const rubro = (id) => http.get(`${API}/cuadre`).json('rubros').find((r) => r.id === id);
const ultimo = (ruta) => Math.max(...http.get(API + ruta).json().map((x) => x.id));

export function setup() {
  // Crea actores, rubros y un proveedor inventados: nunca contra una API con datos reales (MODO_DATOS=real).
  const modo = http.get(`${API}/modo`);
  if (modo.status === 200 && modo.json('modo') === 'real') exec.test.abort('la API sirve datos reales: la carga solo va contra una de demo');
  // Sin precio de referencia el contrato va a revisión y no usa cupo: no habría nada que medir.
  const precios = http.get(`${API}/analisis/precios?item=${__ENV.ITEM || 'cemento'}`);
  const referencia = precios.status === 200 && precios.json()[0];
  if (!referencia) exec.test.abort('hace falta el warehouse y un ítem con precio de referencia (ITEM=...)');
  const { item, unidad } = referencia;
  const valor = Math.round(referencia.mediana);
  const marca = Date.now();
  enviar('/actores', { nombre: `Carga ${marca}`, tipo: 'publico' });
  const actor = ultimo('/actores');
  enviar('/compromisos', { actorId: actor, valor: CABEN * valor * 10, respaldo: 'Prueba de carga' }, 'ordenador');
  enviar(`/compromisos/${ultimo('/compromisos')}/verificar`, {});
  const cuadre = http.get(`${API}/cuadre`).json();
  // Los puntos que dejan cupo para unas cien asignaciones, sea cual sea el total.
  const puntos = Math.min(cuadre.reservaPb, Math.ceil((CABEN * valor * 10000) / cuadre.total));
  enviar('/rubros', { nombre: `Carga ${marca}`, porcentajePb: puntos, ciiu: '' });
  const id = http.get(`${API}/cuadre`).json('rubros').find((r) => r.nombre === `Carga ${marca}`)?.id;
  const proveedor = enviar('/proveedores', {
    nit: `9${String(marca).slice(-8)}`, razonSocial: `Carga ${marca}`, fechaCreacion: '2015-01-01', ciiu: '3600',
    direccion: `Carga ${marca}`, contratosPrevios: 5, beneficiarios: true, antecedentes: false,
  }, 'ordenador').json();
  // SECOP no conoce a este proveedor inventado: lo aprueba el supervisor.
  for (const a of http.get(`${API}/alertas`).json().filter((x) => x.proveedorId === proveedor.id && x.estado === 'abierta')) {
    enviar(`/alertas/${a.id}/liberar`, { motivo: 'justificado', justificacion: 'Prueba de carga' }, 'supervisor');
  }
  proveedor.estado = http.get(`${API}/proveedores`).json().find((x) => x.id === proveedor.id).estado;
  if (!id || proveedor.estado !== 'aprobado') exec.test.abort(`no se pudo preparar: rubro ${id}, ${JSON.stringify(proveedor)}`);
  return { actor, rubro: id, proveedor: proveedor.id, item, unidad, valor, caben: Math.floor(rubro(id).tope / valor) };
}

export default function (d) {
  const r = enviar('/asignaciones', {
    actorId: d.actor, rubroId: d.rubro, proveedorId: d.proveedor, municipio: 'Pereira', item: d.item, unidad: d.unidad,
    cantidad: 1, precioUnitario: d.valor, acto: 'Prueba de carga',
    // Fase 3 de la urgencia: sin 150 caracteres o más, la asignación iría al supervisor y no probaría el tope.
    justificacion: 'Prueba de carga del cupo: '.padEnd(160, 'x'),
  }, 'ordenador', 'asignar');
  check(r, {
    'aceptada, o bloqueada por el tope': (x) => x.status === 201 || (x.status === 409 && x.json('codigo') === 'tope_excedido'),
  });
}

export function teardown(d) {
  const r = rubro(d.rubro);
  console.log(`caben ${d.caben}; asignado ${r.asignado} de un tope de ${r.tope}`);
  check(r, {
    'nunca pasa el tope': (x) => x.asignado <= x.tope,
    'se aceptan exactamente las que caben': (x) => x.asignado === d.caben * d.valor,
  });
  check(http.get(`${API}/ledger/verify`), { 'la auditoría sigue íntegra': (x) => x.json('valid') === true });
}
