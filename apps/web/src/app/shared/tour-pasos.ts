import { Api } from '../core/api';
import { hoy } from '../core/formulario';
import { Alerta, Factura, Gasto, porLlamar } from '../core/gasto';
import { pesos } from '../core/pesos';
import { Asignacion, Cupo, Cuadre } from '../features/cupo/cupo.service';
import { leerFactura } from '../features/facturas/factura-xml';

/** Lo que comparten los pasos: los servicios y la factura que se va siguiendo. */
export interface Contexto {
  api: Api;
  gasto: Gasto;
  cupo: Cupo;
  factura: number | null;
  ir: (ruta: string) => void;
}

export interface Paso {
  id: string;
  titulo: string;
  texto: string;
  /** Con la factura que se sigue, la de su contrato. */
  ruta: string | ((c: Contexto) => string);
  rol: string;
  /** Selector del elemento a resaltar. */
  foco?: (c: Contexto) => string;
  /** Antes de resaltar: elige la factura que sigue el paso. */
  preparar?: (c: Contexto) => Promise<void>;
  /** «Hazlo por mí»: hace la acción por la API y dice qué pasó. */
  hacer?: (c: Contexto) => Promise<string>;
  /** Si la persona ya lo hizo, el tour avanza solo. */
  listo?: (c: Contexto) => Promise<boolean>;
  descarga?: { href: string; texto: string };
}

const XML_TANQUES = 'demo/factura-tanques.xml';

const sinRecibido = (f: Factura) => f.estado === 'registrada' && f.recibida < f.cantidad && f.nivel !== 'rojo';
const paraPagar = (f: Factura) => f.estado === 'registrada' && !f.pendientes.length;

async function facturas(c: Contexto): Promise<Factura[]> {
  await Promise.all([c.gasto.cargarFacturas(), c.gasto.cargarLlamadas()]);
  return c.gasto.facturas();
}

const seguida = async (c: Contexto) => (await facturas(c)).find((f) => f.id === c.factura);
/** El contrato de la factura que se sigue; sin ella, la lista. */
const enSuContrato = (c: Contexto) => {
  const f = c.gasto.facturas().find((x) => x.id === c.factura);
  return f ? `/contrato/${f.asignacionId}` : '/contratos';
};
const enElPaso = (c: Contexto) => (c.factura ? '[data-tour="paso"]' : '[data-tour="contratos"]');

const deTanques = (c: Contexto) => c.cupo.asignaciones()
  .find((a) => a.estado === 'aceptada' && a.proveedor === 'Acueductos Ejemplo S.A.S.' && a.item.startsWith('Tanques'));

/** Cuánto le toca a cada hogar, según las llamadas simuladas: la que suena no lo trae, para no sugerir la respuesta. */
async function pista(c: Contexto, facturaId: number): Promise<string> {
  await c.gasto.cargarLlamadas();
  const n = c.gasto.llamadas().find((l) => l.facturaId === facturaId && l.cantidadEsperada != null)?.cantidadEsperada;
  return n == null ? '' : ` Responde ${n} para que cuadre con la factura; con menos, el pago se frena.`;
}

/** Justificación reforzada: hoy la emergencia va en la fase 3 de la urgencia y sin ella la asignación iría a revisión (U4). */
const JUSTIFICACION = 'Familias damnificadas por el sismo en Risaralda siguen sin techo ni agua potable; la Secretaría de '
  + 'Gestión del Riesgo reporta el daño en su censo y no hay otro proveedor disponible en la zona.';

async function datosCupo(c: Contexto): Promise<{ cuadre: Cuadre; asignaciones: Asignacion[] }> {
  await c.cupo.cargar();
  await c.gasto.cargarProveedores();
  return { cuadre: c.cupo.cuadre()!, asignaciones: c.cupo.asignaciones() };
}

function rubro(cuadre: Cuadre, nombre: string) {
  const r = cuadre.rubros.find((x) => x.nombre === nombre);
  if (!r) throw new Error(`no está el rubro ${nombre}`);
  return r;
}

function proveedor(c: Contexto, nit: string): number {
  const p = c.gasto.proveedores().find((x) => x.nit === nit);
  if (!p) throw new Error(`no está el proveedor con NIT ${nit}`);
  return p.id;
}

/** El actor con más presupuesto sin contratar: así la regla que salta es la del rubro. */
function actorConSaldo(c: Contexto): number {
  const [a] = [...c.cupo.actores()].sort((x, y) => y.comprometido - y.asignado - (x.comprometido - x.asignado));
  if (!a) throw new Error('no hay actores');
  return a.id;
}

/** El back responde 409 con la regla y lo que falta. */
function bloqueo(err: unknown): { regla?: string; faltante?: number; error?: string } | null {
  const e = err as { status?: number; error?: { regla?: string; faltante?: number; error?: string } };
  return e?.status === 409 && e.error?.regla ? e.error : null;
}

export const PASOS: Paso[] = [
  {
    id: 'bienvenida',
    titulo: 'Bienvenida',
    texto: 'Vas a recorrer el gasto de una emergencia, del presupuesto al pago. Los datos son ficticios, los comparten '
      + 'todos los visitantes y se reinician solos cada 6 horas: prueba sin miedo.',
    ruta: '/inicio',
    rol: 'coordinador',
  },
  {
    id: 'cupo',
    titulo: 'Cupo y topes',
    texto: 'El coordinador reparte el presupuesto verificado en rubros con un % de tope. '
      + 'La barra muestra lo asignado contra el tope; la línea negra es el límite.',
    ruta: '/cupo',
    rol: 'coordinador',
    foco: () => '[data-tour="rubros"]',
  },
  {
    id: 'asignar',
    titulo: 'Asignar un contrato',
    texto: 'El ordenador del gasto contrata. Pasa si cabe en el tope del rubro (C1), en su saldo (C2) y si el proveedor está aprobado (P1). '
      + 'Sin precio de referencia queda en revisión.',
    ruta: '/cupo',
    rol: 'ordenador',
    foco: () => '[data-tour="asignar"]',
    hacer: async (c) => {
      const { cuadre } = await datosCupo(c);
      const a = await c.cupo.enviar<Asignacion>('/asignaciones', {
        actorId: actorConSaldo(c), rubroId: rubro(cuadre, 'Vivienda').id, proveedorId: proveedor(c, '999000003'),
        municipio: 'Pereira, Risaralda', item: 'Tejas de zinc', unidad: 'unidad', cantidad: 100, precioUnitario: 80000,
        acto: 'Resolución 230 de 2026', justificacion: JUSTIFICACION,
      }).catch((err) => {
        const b = bloqueo(err);
        if (b) throw new Error(`se bloqueó por ${b.regla}: ${b.error}`);
        throw err;
      });
      return a.estado === 'aceptada'
        ? 'Tejas de zinc por $8.000.000: aceptado. Cumple tope, saldo y proveedor.'
        : 'Tejas de zinc por $8.000.000: cumple las reglas, pero no hay precio de referencia. Queda en revisión hasta que el supervisor lo libere.';
    },
  },
  {
    id: 'bloqueo',
    titulo: 'Un contrato bloqueado',
    texto: 'Agua está casi lleno. En la tabla está «Bolsas de agua potable»: pidió más de lo que quedaba y lo bloqueó C1. '
      + 'El intento también queda en la auditoría.',
    ruta: '/cupo',
    rol: 'ordenador',
    foco: () => '[data-tour="contratos"]',
    hacer: async (c) => {
      const { cuadre } = await datosCupo(c);
      const agua = rubro(cuadre, 'Agua');
      const cantidad = Math.ceil((Math.max(agua.disponible, 0) + 30_000_000) / 2000);
      try {
        const a = await c.cupo.enviar<Asignacion>('/asignaciones', {
          actorId: actorConSaldo(c), rubroId: agua.id, proveedorId: proveedor(c, '999000001'),
          municipio: 'Dosquebradas, Risaralda', item: 'Bolsas de agua potable', unidad: 'unidad', cantidad, precioUnitario: 2000,
          acto: 'Resolución 236 de 2026', justificacion: JUSTIFICACION,
        });
        return `Esta vez no se bloqueó: quedó ${a.estado}. Alguien ya le dio más cupo a Agua.`;
      } catch (err) {
        const b = bloqueo(err);
        if (!b) throw err;
        return `Bloqueado por ${b.regla}: ${b.error}${b.faltante ? `, faltan ${pesos(b.faltante)}` : ''}. El intento quedó en la auditoría.`;
      }
    },
  },
  {
    id: 'puntos',
    titulo: 'Mover puntos para desbloquear',
    texto: 'El coordinador puede pasar puntos de la reserva a Agua, con un motivo. Con más tope, el mismo contrato ya pasa: '
      + 'vuelve a asignarlo como ordenador del gasto.',
    ruta: '/cupo',
    rol: 'coordinador',
    foco: () => '[data-tour="mover-puntos"]',
    hacer: async (c) => {
      const { cuadre } = await datosCupo(c);
      const puntos = Math.min(cuadre.reservaPb, 500);
      if (!puntos) throw new Error('la reserva está vacía; mueve puntos desde otro rubro');
      await c.cupo.enviar('/rubros/mover-puntos', {
        origenId: null, destinoId: rubro(cuadre, 'Agua').id, puntosPb: puntos, motivo: 'Tour: más cupo para agua potable',
      });
      return `Agua subió ${puntos / 100} puntos, ${pesos(cuadre.total * puntos / 10000)} más de tope.`;
    },
  },
  {
    id: 'proveedores',
    titulo: 'Proveedores en revisión',
    texto: 'Al inscribir, cada proveedor se compara con el RUES y SECOP (simulados aquí). Uno llegó tarde, recién creado y con una '
      + 'dirección repetida; otro declaró 10 contratos y no tiene ninguno.',
    ruta: '/proveedores',
    rol: 'ordenador',
    foco: () => '[data-tour="proveedores"]',
  },
  {
    id: 'alertas',
    titulo: 'Alertas',
    texto: 'Una alerta es un riesgo, no un fraude. «Explicar» pide a la IA que la cuente en palabras simples; '
      + 'el supervisor la libera o la rechaza con una justificación.',
    ruta: '/alertas',
    rol: 'supervisor',
    foco: () => '[data-tour="alertas"]',
    hacer: async (c) => {
      await c.gasto.cargarAlertas();
      const abiertas = c.gasto.alertas().filter((a) => a.estado === 'abierta');
      const a: Alerta | undefined = abiertas.find((x) => x.asignacionId !== null) ?? abiertas[0];
      if (!a) return 'No hay alertas abiertas. Asigna un contrato sin precio de referencia (paso 3) y vuelve.';
      await c.gasto.enviar(`/alertas/${a.id}/liberar`, { motivo: 'justificado', justificacion: 'Tour: precio comparado con tres cotizaciones' });
      return `Liberada: ${a.sobre}. La justificación queda en la auditoría.`;
    },
  },
  {
    id: 'factura',
    titulo: 'Registrar una factura',
    texto: 'Descarga el XML de tanques y cárgalo en el formulario: llena los datos solos. La DIAN está simulada: '
      + 'un CUFE que termina en 0000 no existe y uno en ffff está anulado.',
    ruta: (c) => { const a = deTanques(c); return a ? `/contrato/${a.id}` : '/contratos'; },
    rol: 'ordenador',
    foco: () => '[data-tour="paso"]',
    preparar: (c) => c.cupo.cargar(),
    descarga: { href: XML_TANQUES, texto: 'Descargar factura-tanques.xml' },
    hacer: async (c) => {
      const ya = (await facturas(c)).find((f) => f.numero === 'EJ-101' && f.estado !== 'bloqueada');
      if (ya) return 'La factura EJ-101 ya está registrada. Sigue al recibido.';
      await c.cupo.cargar();
      const contrato = deTanques(c);
      const datos = leerFactura(await (await fetch(XML_TANQUES)).text());
      if (!contrato || !datos) throw new Error('no está el contrato de tanques');
      const f = await c.gasto.enviar<Factura>('/facturas', {
        ...datos, asignacionId: contrato.id, cantidad: Number(datos.cantidad), precioUnitario: Number(datos.precioUnitario),
        maquinas: null, dias: null,
      }).catch((err) => {
        const b = bloqueo(err);
        if (b) throw new Error(`la factura se bloqueó por ${b.regla}: ${b.error}`);
        throw err;
      });
      return `Factura ${f.numero} registrada por ${pesos(f.total)}. Su pago queda frenado hasta el recibido.`;
    },
  },
  {
    id: 'recibido',
    titulo: 'Recibido por el supervisor',
    texto: 'Quien contrató no puede confirmar que llegó: lo hace el supervisor del contrato (Ley 1474 de 2011). '
      + 'Como supervisor, toca «Registrar recibido».',
    ruta: enSuContrato,
    rol: 'supervisor',
    foco: enElPaso,
    preparar: async (c) => {
      c.factura = (await facturas(c)).find(sinRecibido)?.id ?? null;
    },
    hacer: async (c) => {
      const f = (await seguida(c)) ?? c.gasto.facturas().find(sinRecibido);
      if (!f || !sinRecibido(f)) return 'No hay facturas esperando el recibido. Registra una en el paso anterior.';
      await c.gasto.enviar(`/facturas/${f.id}/recibido`, {
        recibe: 'Almacén de la Alcaldía', fecha: hoy(), cantidad: f.cantidad - f.recibida, soporte: 'Remisión del tour',
      });
      c.factura = f.id;
      return `Recibido de la factura ${f.numero} confirmado por el supervisor.`;
    },
    listo: async (c) => {
      const f = await seguida(c);
      return !!f && f.recibida >= f.cantidad;
    },
  },
  {
    id: 'llamar',
    titulo: 'Llamar a los beneficiarios',
    texto: 'Antes de pagar se pregunta a quien debía recibir. Cuatro respuestas son simuladas; '
      + 'la quinta la das tú, con la voz o con los botones.',
    ruta: enSuContrato,
    rol: 'supervisor',
    foco: enElPaso,
    preparar: async (c) => {
      const fs = await facturas(c);
      const sonando = new Set(c.gasto.llamadas().filter((l) => l.respuesta === null).map((l) => l.facturaId));
      c.factura = (fs.find((f) => f.estado === 'registrada' && sonando.has(f.id)) ?? fs.find(porLlamar))?.id ?? null;
    },
    hacer: async (c) => {
      const f = (await seguida(c)) ?? (await facturas(c)).find(porLlamar);
      const sonando = !!f && c.gasto.llamadas().some((l) => l.facturaId === f.id && l.respuesta === null);
      if (!f || (!sonando && !porLlamar(f))) return 'No hay facturas listas para llamar: confirma antes un recibido (paso anterior).';
      c.factura = f.id;
      c.ir(enSuContrato(c));
      return `Toca «Llamar» en el celular.${await pista(c, f.id)}`;
    },
    listo: async (c) => {
      const f = await seguida(c);
      return !!f && (f.estado === 'pagada' || paraPagar(f));
    },
  },
  {
    id: 'pagar',
    titulo: 'Pagar',
    texto: 'Sin pendientes, el tesorero registra el pago. Si un beneficiario dijo que no recibió, '
      + 'el pago queda frenado por una alerta para el supervisor.',
    ruta: enSuContrato,
    rol: 'tesorero',
    foco: enElPaso,
    preparar: async (c) => {
      const fs = await facturas(c);
      const actual = fs.find((f) => f.id === c.factura);
      c.factura = (actual && paraPagar(actual) ? actual : fs.find(paraPagar))?.id ?? null;
    },
    hacer: async (c) => {
      const f = (await seguida(c)) ?? c.gasto.facturas().find(paraPagar);
      if (!f || !paraPagar(f)) return 'No hay facturas listas para pagar. Termina la llamada del paso anterior.';
      await c.gasto.enviar(`/facturas/${f.id}/pagar`);
      c.factura = f.id;
      return `Factura ${f.numero} pagada por ${pesos(f.total)}.`;
    },
    listo: async (c) => (await seguida(c))?.estado === 'pagada',
  },
  {
    id: 'auditoria',
    titulo: 'Auditoría encadenada',
    texto: 'Cada movimiento, hasta los bloqueados, queda sellado con el hash del anterior. '
      + 'Si alguien edita un registro por fuera, la verificación dice en qué bloque se rompió.',
    ruta: '/cadena',
    rol: 'coordinador',
    foco: () => '[data-tour="verificar"]',
    hacer: async (c) => {
      const v = await c.api.get<{ valid: boolean; blocks: number; brokenAt: number | null }>('/ledger/verify');
      return v.valid ? `Cadena verificada: ${v.blocks} bloques, ninguno alterado.` : `La cadena se rompe en el bloque #${v.brokenAt}.`;
    },
  },
  {
    id: 'geo',
    titulo: 'Mapa',
    texto: 'Los contratos por municipio: cada círculo crece con el valor. El borde punteado marca alertas abiertas.',
    ruta: '/geo',
    rol: 'coordinador',
    foco: () => '[data-tour="mapa"]',
  },
  {
    id: 'asistente',
    titulo: 'Asistente y Telegram',
    texto: 'Pregúntale al gasto por chat o con la voz: «¿cuánto cupo le queda a Agua?». '
      + 'El mismo asistente responde en el bot de Telegram del proyecto.',
    ruta: '/geo',
    rol: 'coordinador',
    foco: () => '[data-tour="asistente"]',
    hacer: async () => {
      document.querySelector<HTMLElement>('[data-tour="asistente"]')?.click();
      return 'Asistente abierto. Ciérralo con Esc.';
    },
  },
  {
    id: 'cierre',
    titulo: 'Eso es todo',
    texto: 'Ya viste el gasto completo, del cupo al pago. Para trabajar con datos reales, sal de la demo y entra con Google.',
    ruta: '/inicio',
    rol: 'coordinador',
  },
];
