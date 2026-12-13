export interface Pantalla {
  ruta: string;
  nombre: string;
  /** Lo que hace, en una frase: sale en la portada y en la ayuda. */
  frase: string;
  /** Trazo del ícono, en una caja de 24 × 24. */
  icono: string;
  /** Lo que no se adivina mirando la pantalla. Solo en la ayuda. */
  ayuda: string;
}

const P = {
  contratos: {
    ruta: '/contratos',
    nombre: 'Contratos',
    frase: 'Lleva cada gasto paso a paso, de la factura al pago.',
    icono: 'M6 3h8l4 4v14H6ZM14 3v4h4M9 12h6M9 16h6',
    ayuda: 'Cada tramo del avance es un paso: azul, hecho; negro, el que sigue; rojo, frenado. Abre un contrato para seguirlo.',
  },
  facturas: {
    ruta: '/facturas',
    nombre: 'Facturas',
    frase: 'Reúne todas las facturas y lo que contestaron las familias.',
    icono: 'M5 3v18l2-1.5L9 21l2-1.5 2 1.5 2-1.5 2 1.5 2-1.5V3l-2 1.5L15 3l-2 1.5L11 3 9 4.5ZM9 9h6M9 13h6',
    ayuda: 'Es para consultar: registrar, recibir y pagar se hace dentro de cada contrato. En Sorteo se escoge, a la vista de todos, a quién se le pregunta.',
  },
  entregas: {
    ruta: '/entregas',
    nombre: 'Entregas de ayuda',
    frase: 'Registra quién entregó qué y avisa si un hogar recibe lo mismo dos veces.',
    icono: 'M3 9l9-6 9 6v11a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1ZM9 21v-7h6v7',
    ayuda: 'La cédula se convierte en un código en tu navegador y no llega al servidor. Si el hogar ya recibió lo mismo, sale un aviso.',
  },
  cupo: {
    ruta: '/cupo',
    nombre: 'Presupuesto',
    frase: 'Reparte el presupuesto y frena el contrato que se pase.',
    icono: 'M3 6h11M3 12h17M3 18h7M18 3v6M14 15v6',
    ayuda: 'La línea negra de cada barra es el tope del rubro. «Probar sin guardar» dice si un contrato pasaría y por qué no.',
  },
  proveedores: {
    ruta: '/proveedores',
    nombre: 'Proveedores',
    frase: 'Revisa a cada empresa antes de contratarla.',
    icono: 'M3 21h18M5 21V5l8-2v18M13 9l6 2v10M8 8h2M8 12h2M8 16h2',
    ayuda: 'Al inscribir una empresa, lo que declara se compara con SECOP y el RUES. Si algo no cuadra, queda en revisión.',
  },
  colusion: {
    ruta: '/colusion',
    nombre: 'Cotizaciones',
    frase: 'Busca señales de que las empresas se pusieron de acuerdo.',
    icono: 'M8 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h3M16 3h3a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-3M12 4v16M7 9h2M7 13h2M15 9h2M15 13h2',
    ayuda: 'Compara de 2 a 20 cotizaciones de una misma compra. El resultado es una señal para revisar, no una prueba.',
  },
  alertas: {
    ruta: '/alertas',
    nombre: 'Alertas',
    frase: 'Reúne lo que no cuadra para que una persona decida.',
    icono: 'M12 4 2.5 20h19ZM12 10v4M12 17h.01',
    ayuda: 'Una alerta es un riesgo, no una acusación. El supervisor la libera para que el gasto siga o la rechaza para frenarlo, siempre con un motivo.',
  },
  geo: {
    ruta: '/geo',
    nombre: 'Mapa',
    frase: 'Muestra dónde está la plata y dónde falta ayuda.',
    icono: 'M14.106 5.553a2 2 0 0 0 1.788 0l3.659-1.83A1 1 0 0 1 21 4.619v12.764a1 1 0 0 1-.553.894l-4.553 2.277a2 2 0 0 1-1.788 0l-4.212-2.106a2 2 0 0 0-1.788 0l-3.659 1.83A1 1 0 0 1 3 19.381V6.618a1 1 0 0 1 .553-.894l4.553-2.277a2 2 0 0 1 1.788 0ZM15 5.764v15M9 3.236v15',
    ayuda: 'La barra de capas también es la leyenda. Cada contrato de SECOP enlaza a su ficha pública.',
  },
  cadena: {
    ruta: '/cadena',
    nombre: 'Auditoría',
    frase: 'Guarda cada movimiento y muestra si alguien lo cambió.',
    icono: 'M2.97 12.92A2 2 0 0 0 2 14.63v3.24a2 2 0 0 0 .97 1.71l3 1.8a2 2 0 0 0 2.06 0L12 19v-5.5l-5-3-4.03 2.42ZM12 13.5V19l3.97 2.38a2 2 0 0 0 2.06 0l3-1.8a2 2 0 0 0 .97-1.71v-3.24a2 2 0 0 0-.97-1.71L17 10.5l-5 3ZM7.97 4.42A2 2 0 0 0 7 6.13v4.37l5 3 5-3V6.13a2 2 0 0 0-.97-1.71l-3-1.8a2 2 0 0 0-2.06 0l-3 1.8Z',
    ayuda: 'Cada movimiento lleva la huella del anterior. Si alguien edita uno por fuera, la verificación dice en qué bloque se rompió.',
  },
  ataca: {
    ruta: '/ataca',
    nombre: 'Ataca el sistema',
    frase: 'Intenta un fraude y mira qué regla lo detiene.',
    icono: 'M5 11h14a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-8a1 1 0 0 1 1-1ZM8 11V7a4 4 0 0 1 7.5-2',
    ayuda: 'Es un simulacro: nada de lo que intentes aquí cambia los contratos.',
  },
  contrafactual: {
    ruta: '/contrafactual',
    nombre: 'Máquina del tiempo',
    frase: 'Muestra qué contratos del sismo habrían quedado en revisión.',
    icono: 'M3 12a9 9 0 1 0 3-6.7L3 8M3 3v5h5M12 7v5l3 2',
    ayuda: 'Aplica las reglas de KUPO a los contratos reales del sismo, con la información que había en cada fecha.',
  },
  observacion: {
    ruta: '/observacion',
    nombre: 'Observación SECOP',
    frase: 'Busca señales de riesgo en contratos de todo el país.',
    icono: 'M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12ZM9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0',
    ayuda: 'Usa datos públicos de SECOP. Una señal indica qué revisar primero; no dice que haya un delito.',
  },
} satisfies Record<string, Pantalla>;

export interface Modulo {
  nombre: string;
  /** La primera es la que abre el menú y le da el ícono; con más de una, se elige arriba en la pantalla. */
  pantallas: Pantalla[];
}

/** El menú. El gasto se recorre dentro de cada contrato; lo demás lo prepara, lo vigila o lo pone a prueba. */
export const MENU: Modulo[] = [
  { nombre: 'Contratos', pantallas: [P.contratos, P.facturas, P.entregas] },
  { nombre: 'Presupuesto', pantallas: [P.cupo] },
  { nombre: 'Proveedores', pantallas: [P.proveedores, P.colusion] },
  { nombre: 'Alertas', pantallas: [P.alertas] },
  { nombre: 'Mapa', pantallas: [P.geo] },
  { nombre: 'Auditoría', pantallas: [P.cadena] },
  { nombre: 'Poner a prueba', pantallas: [P.ataca, P.contrafactual, P.observacion] },
];

export interface Etapa extends Modulo {
  frase: string;
  /** No es un paso del gasto: va al final y sin número. */
  aparte?: boolean;
}

/** La portada: las mismas pantallas, en el orden en que se gasta la ayuda. */
export const ETAPAS: Etapa[] = [
  { nombre: 'Comprar', frase: 'Con plata que existe y empresas revisadas.', pantallas: [P.cupo, P.proveedores, P.colusion] },
  { nombre: 'Entregar', frase: 'La ayuda llega a los hogares.', pantallas: [P.entregas] },
  { nombre: 'Pagar', frase: 'Solo después de comprobar que llegó.', pantallas: [P.contratos, P.facturas, P.alertas] },
  { nombre: 'Rendir cuentas', frase: 'Que cualquiera pueda revisar.', pantallas: [P.geo, P.cadena] },
  { nombre: 'Poner a prueba', frase: 'Fuera del proceso: datos reales y simulacros.', aparte: true, pantallas: [P.observacion, P.contrafactual, P.ataca] },
];

const sinConsulta = (url: string): string => url.split(/[?#]/)[0];

/** A qué entrada del menú pertenece una dirección. El contrato abierto es de Contratos; la portada, de ninguna. */
export function moduloDe(url: string): Modulo | undefined {
  const ruta = sinConsulta(url);
  return ruta.startsWith('/contrato/') ? MENU[0] : MENU.find((m) => m.pantallas.some((p) => p.ruta === ruta));
}

/** La pantalla abierta, para la ayuda. */
export function pantallaDe(url: string): Pick<Pantalla, 'ruta' | 'nombre' | 'frase' | 'ayuda'> {
  const ruta = sinConsulta(url);
  if (ruta.startsWith('/contrato/')) {
    return {
      ruta: P.contratos.ruta, nombre: 'Contrato', frase: P.contratos.frase,
      ayuda: 'Solo está abierto el paso que sigue. Si le toca a otro cargo, «Seguir como…» lo cambia sin salir de aquí.',
    };
  }
  return Object.values(P).find((p) => p.ruta === ruta) ?? {
    ruta: '/inicio', nombre: 'Inicio', frase: 'Muestra todo el recorrido del gasto y en qué va un contrato.',
    ayuda: 'Elige un contrato arriba: cada etapa dice cómo va y la que sigue abierta te lleva a él.',
  };
}
