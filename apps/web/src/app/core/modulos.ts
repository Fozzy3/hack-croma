export interface Modulo {
  ruta: string;
  nombre: string;
  /** Lo que hace, en una frase. */
  frase: string;
  /** Trazo del ícono, en una caja de 24 × 24. */
  icono: string;
}

export interface Etapa {
  nombre: string;
  frase: string;
  /** No es un paso del gasto: va al final y sin número. */
  aparte?: boolean;
  modulos: Modulo[];
}

/** Las pantallas en el orden en que se gasta la ayuda. De aquí salen el menú y la portada. */
export const ETAPAS: Etapa[] = [
  {
    nombre: 'Comprar',
    frase: 'Con plata que existe y empresas revisadas.',
    modulos: [
      {
        ruta: '/cupo',
        nombre: 'Cupo',
        frase: 'Reparte el presupuesto y frena el contrato que se pase.',
        icono: 'M3 6h11M3 12h17M3 18h7M18 3v6M14 15v6',
      },
      {
        ruta: '/proveedores',
        nombre: 'Proveedores',
        frase: 'Revisa a cada empresa antes de contratarla.',
        icono: 'M3 21h18M5 21V5l8-2v18M13 9l6 2v10M8 8h2M8 12h2M8 16h2',
      },
      {
        ruta: '/colusion',
        nombre: 'Cotizaciones',
        frase: 'Busca señales de que las empresas se pusieron de acuerdo.',
        icono: 'M8 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h3M16 3h3a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-3M12 4v16M7 9h2M7 13h2M15 9h2M15 13h2',
      },
    ],
  },
  {
    nombre: 'Entregar',
    frase: 'La ayuda llega a los hogares.',
    modulos: [
      {
        ruta: '/entregas',
        nombre: 'Entregas de ayuda',
        frase: 'Registra quién entregó qué y avisa si un hogar recibe lo mismo dos veces.',
        icono: 'M3 9l9-6 9 6v11a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1ZM9 21v-7h6v7',
      },
    ],
  },
  {
    nombre: 'Pagar',
    frase: 'Solo después de comprobar que llegó.',
    modulos: [
      {
        ruta: '/facturas',
        nombre: 'Facturas y pagos',
        frase: 'Paga solo si la factura cuadra y la ayuda se recibió.',
        icono: 'M5 3v18l2-1.5L9 21l2-1.5 2 1.5 2-1.5 2 1.5 2-1.5V3l-2 1.5L15 3l-2 1.5L11 3 9 4.5ZM9 9h6M9 13h6',
      },
      {
        ruta: '/llamada',
        nombre: 'Celular del beneficiario',
        frase: 'Le pregunta a la familia cuánto le llegó.',
        icono: 'M22 16.9v3a2 2 0 0 1-2.2 2 19.8 19.8 0 0 1-8.6-3.1 19.5 19.5 0 0 1-6-6A19.8 19.8 0 0 1 2.1 4.2 2 2 0 0 1 4.1 2h3a2 2 0 0 1 2 1.7c.1.9.4 1.9.7 2.8a2 2 0 0 1-.5 2.1L8 9.8a16 16 0 0 0 6 6l1.3-1.3a2 2 0 0 1 2.1-.4c.9.3 1.8.6 2.8.7a2 2 0 0 1 1.7 2Z',
      },
      {
        ruta: '/alertas',
        nombre: 'Alertas',
        frase: 'Reúne lo que no cuadra para que una persona decida.',
        icono: 'M12 4 2.5 20h19ZM12 10v4M12 17h.01',
      },
    ],
  },
  {
    nombre: 'Rendir cuentas',
    frase: 'Que cualquiera pueda revisar.',
    modulos: [
      {
        ruta: '/geo',
        nombre: 'Geovisor',
        frase: 'Muestra en el mapa dónde está la plata y dónde falta ayuda.',
        icono: 'M14.106 5.553a2 2 0 0 0 1.788 0l3.659-1.83A1 1 0 0 1 21 4.619v12.764a1 1 0 0 1-.553.894l-4.553 2.277a2 2 0 0 1-1.788 0l-4.212-2.106a2 2 0 0 0-1.788 0l-3.659 1.83A1 1 0 0 1 3 19.381V6.618a1 1 0 0 1 .553-.894l4.553-2.277a2 2 0 0 1 1.788 0ZM15 5.764v15M9 3.236v15',
      },
      {
        ruta: '/cadena',
        nombre: 'Auditoría',
        frase: 'Guarda cada movimiento y muestra si alguien lo cambió.',
        icono: 'M2.97 12.92A2 2 0 0 0 2 14.63v3.24a2 2 0 0 0 .97 1.71l3 1.8a2 2 0 0 0 2.06 0L12 19v-5.5l-5-3-4.03 2.42ZM12 13.5V19l3.97 2.38a2 2 0 0 0 2.06 0l3-1.8a2 2 0 0 0 .97-1.71v-3.24a2 2 0 0 0-.97-1.71L17 10.5l-5 3ZM7.97 4.42A2 2 0 0 0 7 6.13v4.37l5 3 5-3V6.13a2 2 0 0 0-.97-1.71l-3-1.8a2 2 0 0 0-2.06 0l-3 1.8Z',
      },
    ],
  },
  {
    nombre: 'Poner a prueba',
    frase: 'Fuera del proceso: datos reales y simulacros.',
    aparte: true,
    modulos: [
      {
        ruta: '/observacion',
        nombre: 'Observación SECOP',
        frase: 'Busca señales de riesgo en contratos de todo el país.',
        icono: 'M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12ZM9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0',
      },
      {
        ruta: '/contrafactual',
        nombre: 'Máquina del tiempo',
        frase: 'Muestra qué contratos del sismo habrían quedado en revisión.',
        icono: 'M3 12a9 9 0 1 0 3-6.7L3 8M3 3v5h5M12 7v5l3 2',
      },
      {
        ruta: '/ataca',
        nombre: 'Ataca el sistema',
        frase: 'Intenta un fraude y mira qué regla lo detiene.',
        icono: 'M5 11h14a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-8a1 1 0 0 1 1-1ZM8 11V7a4 4 0 0 1 7.5-2',
      },
    ],
  },
];
