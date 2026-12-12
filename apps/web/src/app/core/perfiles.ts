/** Lo que hace cada rol, en el mismo reparto de permisos que RolesConfig en el back. */
export interface Perfil {
  titulo: string;
  resumen: string;
  rutas: { ruta: string; nombre: string }[];
}

export const PERFILES: Record<string, Perfil> = {
  coordinador: {
    titulo: 'Coordinas la emergencia',
    resumen: 'Repartes el presupuesto: creas rubros y actores, verificas compromisos, fijas la política de proveedores y autorizas pagos.',
    rutas: [
      { ruta: '/cupo', nombre: 'Rubros y compromisos' },
      { ruta: '/proveedores', nombre: 'Política de proveedores' },
      { ruta: '/facturas', nombre: 'Pagos' },
    ],
  },
  actor: {
    titulo: 'Gastas dentro del cupo',
    resumen: 'Comprometes presupuesto, inscribes proveedores, asignas contratos y registras facturas. Nada pasa si no cumple las reglas.',
    rutas: [
      { ruta: '/cupo', nombre: 'Compromisos y contratos' },
      { ruta: '/proveedores', nombre: 'Inscribir proveedores' },
      { ruta: '/facturas', nombre: 'Registrar facturas' },
    ],
  },
  revisor: {
    titulo: 'Revisas antes del pago',
    resumen: 'Resuelves las alertas con una justificación y confirmas que lo facturado se recibió. Tu decisión queda en la auditoría.',
    rutas: [
      { ruta: '/alertas', nombre: 'Alertas por resolver' },
      { ruta: '/facturas', nombre: 'Confirmar recibidos' },
    ],
  },
};
