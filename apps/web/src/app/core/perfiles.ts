/** Lo que hace cada cargo, en el mismo reparto de permisos que RolesConfig en el back. La norma está en docs/legal.md. */
export interface Perfil {
  nombre: string;
  /** Sus verbos, para elegir el cargo sin adivinar. */
  hace: string;
  /** Las pantallas donde actúa: llevan una marca en el menú. */
  rutas: string[];
}

/** En el orden en que actúan. La llave es la que viaja en `X-Rol` y queda en la auditoría. */
export const PERFILES: Record<string, Perfil> = {
  coordinador: {
    nombre: 'Coordinador de la emergencia',
    hace: 'Reparte el presupuesto',
    rutas: ['/cupo', '/proveedores'],
  },
  ordenador: {
    nombre: 'Ordenador del gasto',
    hace: 'Contrata y registra facturas',
    rutas: ['/contratos', '/cupo', '/proveedores'],
  },
  supervisor: {
    nombre: 'Supervisor del contrato',
    hace: 'Confirma lo recibido y resuelve alertas',
    rutas: ['/contratos', '/alertas'],
  },
  tesorero: {
    nombre: 'Tesorero',
    hace: 'Registra los pagos',
    rutas: ['/contratos'],
  },
};
