// Service worker: es el único que habla con la API. Desde aquí no hay CORS ni
// contenido mixto (la página de SECOP es https y otro origen), porque la extensión
// tiene host_permissions sobre la API. No lleva ninguna clave de Croma: esa vive
// solo en el back. Lo único que sale es el código consultado (R11).

const POR_DEFECTO = { api: 'https://api.kupo.lumak.co', web: 'https://kupo.lumak.co' };

async function config() {
  const c = await chrome.storage.sync.get(POR_DEFECTO);
  return { api: c.api.replace(/\/+$/, ''), web: c.web.replace(/\/+$/, '') };
}

// credentials: 'include' para que viaje la sesión del navegador (Google o la cookie
// hack_demo de «Probar la demo»); sin ella Caddy responde 401 sin_sesion.
async function pedir(api, ruta) {
  const r = await fetch(api + ruta, { credentials: 'include', headers: { Accept: 'application/json' } });
  if (r.ok) return r.json();
  const cuerpo = await r.json().catch(() => ({}));
  const e = new Error(cuerpo.error || `HTTP ${r.status}`);
  e.status = r.status;
  e.codigo = r.status === 404 ? 'sin_datos' : cuerpo.codigo || (r.status === 503 ? 'sin_warehouse' : 'error');
  throw e;
}

const num = (v) => (v === null || v === undefined || v === '' ? null : Number(v));
const pesos = (v) => new Intl.NumberFormat('es-CO', { style: 'currency', currency: 'COP', maximumFractionDigits: 0 }).format(v);

// Hechos y comparaciones, nunca «sospechoso» (R11). Cada señal dice de dónde sale.
function senales(d, prov) {
  const s = [];
  const c = d.contrato || {};
  const h = d.hechos || {};
  const p = d.proceso || {};
  const valor = num(c.valor);
  const med = h.valor_vs_mediana_unspsc;
  if (med && num(med.veces_mediana) >= 1.5) {
    const veces = num(med.veces_mediana);
    s.push({ nivel: veces >= 3 ? 'rojo' : 'amarillo', tipo: 'Precio',
      texto: `Vale ${veces.toLocaleString('es-CO', { maximumFractionDigits: 1 })} veces la mediana de contratos con el mismo código UNSPSC (${pesos(num(med.mediana))}).` });
  }
  if (num(p.precio_base) > 0 && valor > num(p.precio_base) * 1.05) {
    s.push({ nivel: 'amarillo', tipo: 'Precio',
      texto: `El contrato supera en ${Math.round((valor / num(p.precio_base) - 1) * 100)} % el precio base del proceso.` });
  }
  if (num(h.facturado) > valor) s.push({ nivel: 'rojo', tipo: 'Facturas', texto: 'Lo facturado supera el valor del contrato.' });
  if (num(h.pagos_con_cufe_repetido) > 0) {
    s.push({ nivel: 'rojo', tipo: 'Facturas', texto: `${h.pagos_con_cufe_repetido} pago(s) con un CUFE que aparece en otro pago.` });
  }
  if (num(h.n_multas) > 0) s.push({ nivel: 'rojo', tipo: 'Proveedor', texto: `El proveedor tiene ${h.n_multas} multa(s) en SECOP.` });
  if (h.dias_matricula_a_firma !== null && h.dias_matricula_a_firma !== undefined && num(h.dias_matricula_a_firma) < 90) {
    s.push({ nivel: 'amarillo', tipo: 'Proveedor', texto: `Firmó ${h.dias_matricula_a_firma} días después de su matrícula en el RUES.` });
  }
  if (num(h.otras_empresas_misma_direccion) > 0) {
    s.push({ nivel: 'amarillo', tipo: 'Colusión', texto: `Comparte dirección con ${h.otras_empresas_misma_direccion} empresa(s) más.` });
  }
  if (num(p.oferentes_unicos) === 1) s.push({ nivel: 'amarillo', tipo: 'Colusión', texto: 'El proceso tuvo un solo oferente.' });
  if (!c.doc_proveedor) s.push({ nivel: 'info', tipo: 'Proveedor', texto: 'Sin NIT en datos abiertos (persona natural o unión temporal): no se cruza su historial.' });
  if (prov && prov.resumen) {
    const r = prov.resumen;
    s.push({ nivel: 'info', tipo: 'Proveedor',
      texto: `${r.contratos} contrato(s) con ${r.entidades} entidad(es) desde ${r.primer_contrato || 's. f.'}, por ${pesos(num(r.valor) || 0)}.` });
  }
  return s;
}

function semaforo(s) {
  if (s.some((x) => x.nivel === 'rojo')) return 'rojo';
  return s.some((x) => x.nivel === 'amarillo') ? 'amarillo' : 'verde';
}

async function analizarContrato(cfg, id) {
  const d = await pedir(cfg.api, `/analisis/contratos/${encodeURIComponent(id)}`);
  const nit = d.contrato && d.contrato.doc_proveedor;
  const prov = nit ? await pedir(cfg.api, `/analisis/proveedores/${encodeURIComponent(nit)}`).catch(() => null) : null;
  const s = senales(d, prov);
  const c = d.contrato;
  return {
    tipo: 'contrato', id: c.id_contrato, entidad: c.entidad, proveedor: c.proveedor, nit,
    objeto: c.objeto, valor: num(c.valor), fecha: c.fecha_firma, estado: c.estado,
    senales: s, semaforo: semaforo(s), corte: d.corte || [],
    enlaces: { web: `${cfg.web}/alertas?contrato=${encodeURIComponent(c.id_contrato)}`, json: `${cfg.api}/analisis/contratos/${encodeURIComponent(c.id_contrato)}` },
  };
}

async function analizar({ codigo, q }) {
  const cfg = await config();
  if (q) return { tipo: 'lista', contratos: await pedir(cfg.api, `/analisis/buscar?q=${encodeURIComponent(q)}`) };
  if (/^CO1\.NTC\./i.test(codigo)) {
    const a = await pedir(cfg.api, `/analisis/avisos/${encodeURIComponent(codigo)}`);
    // Un aviso puede tener varios contratos: si hay uno, se analiza; si no, se elige.
    if (a.contratos.length === 1) return analizarContrato(cfg, a.contratos[0].id_contrato);
    return { tipo: 'lista', codigo, contratos: a.contratos, procesos: a.procesos };
  }
  return analizarContrato(cfg, codigo);
}

chrome.runtime.onMessage.addListener((msg, _origen, responder) => {
  if (msg.tipo !== 'analizar') return false;
  analizar(msg)
    .then((r) => responder({ ok: true, r }))
    .catch(async (e) => responder({ ok: false, codigo: e.codigo || 'red', error: e.message, web: (await config()).web }));
  return true; // respuesta asíncrona
});

chrome.action.onClicked.addListener(() => chrome.runtime.openOptionsPage());
