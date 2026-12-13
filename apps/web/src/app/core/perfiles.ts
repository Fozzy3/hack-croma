/** Lo que hace cada cargo, en el mismo reparto de permisos que RolesConfig en el back. La norma está en docs/legal.md. */
export interface Perfil {
  nombre: string;
  /** Sus verbos, para elegir el cargo sin adivinar. */
  hace: string;
  titulo: string;
  resumen: string;
  norma: string;
  rutas: { ruta: string; nombre: string }[];
}

/** En el orden en que actúan. La llave es la que viaja en `X-Rol` y queda en la auditoría. */
export const PERFILES: Record<string, Perfil> = {
  coordinador: {
    nombre: 'Coordinador de la emergencia',
    hace: 'Reparte el presupuesto',
    titulo: 'Repartes el presupuesto',
    resumen: 'Verificas que cada aporte tenga respaldo, fijas cuánto va a cada rubro y las condiciones para los proveedores.',
    norma: 'Decreto 111 de 1996, art. 71',
    rutas: [
      { ruta: '/cupo', nombre: 'Rubros y compromisos' },
      { ruta: '/proveedores', nombre: 'Política de proveedores' },
    ],
  },
  ordenador: {
    nombre: 'Ordenador del gasto',
    hace: 'Contrata y registra facturas',
    titulo: 'Contratas a nombre de tu entidad',
    resumen: 'Comprometes el presupuesto, contratas y registras las facturas. No confirmas el recibido ni giras.',
    norma: 'Decreto 111 de 1996, art. 110',
    rutas: [
      { ruta: '/cupo', nombre: 'Compromisos y contratos' },
      { ruta: '/proveedores', nombre: 'Inscribir proveedores' },
      { ruta: '/entregas', nombre: 'Registrar entregas' },
      { ruta: '/facturas', nombre: 'Registrar facturas' },
    ],
  },
  supervisor: {
    nombre: 'Supervisor del contrato',
    hace: 'Confirma lo recibido y resuelve alertas',
    titulo: 'Compruebas que la ayuda llegó',
    resumen: 'Confirmas lo recibido, llamas a las familias y resuelves las alertas con una justificación.',
    norma: 'Ley 1474 de 2011, arts. 83 y 84',
    rutas: [
      { ruta: '/facturas', nombre: 'Recibidos y llamadas' },
      { ruta: '/alertas', nombre: 'Alertas por resolver' },
    ],
  },
  tesorero: {
    nombre: 'Tesorero',
    hace: 'Registra los pagos',
    titulo: 'Giras lo que ya está comprobado',
    resumen: 'Registras el pago solo cuando la factura no tiene pendientes. No contratas ni confirmas lo recibido.',
    norma: 'Decreto 1068 de 2015, art. 2.8.1.7.6',
    rutas: [{ ruta: '/facturas', nombre: 'Facturas por pagar' }],
  },
};
