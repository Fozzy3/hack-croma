export interface Esperimento {
  slug: string;
  numero: string;
  titolo: string;
  sottotitolo: string;
  descrizione: string;
  librerie: string[];
  opera: string;
  /** Peso aproximado de la técnica para decidir si vale la pena */
  costo: 'ligero' | 'medio' | 'pesado';
}

export const esperimenti: Esperimento[] = [
  {
    slug: 'parallasse', numero: 'I', titolo: 'Parallasse', sottotitolo: 'Profundidad por capas',
    descrizione: 'Capas que se mueven a distinta velocidad con el scroll. Comparamos GSAP ScrollTrigger con animaciones nativas de CSS (animation-timeline: view()).',
    librerie: ['GSAP ScrollTrigger', 'CSS scroll-driven'], opera: 'citta-ideale', costo: 'ligero',
  },
  {
    slug: 'sfumato', numero: 'II', titolo: 'Sfumato', sottotitolo: 'Emerger de la niebla',
    descrizione: 'La obra pasa del desenfoque y la grisalla al color pleno, atada al scroll. El texto entra línea a línea con SplitText.',
    librerie: ['GSAP ScrollTrigger', 'SplitText', 'Lenis'], opera: 'gioconda', costo: 'ligero',
  },
  {
    slug: 'chiaroscuro', numero: 'III', titolo: 'Chiaroscuro', sottotitolo: 'El cursor como vela',
    descrizione: 'Una máscara radial sigue al puntero e ilumina el cuadro en la oscuridad. CSS puro con variables actualizadas por 10 líneas de JS.',
    librerie: ['CSS mask', 'GSAP quickTo'], opera: 'cena', costo: 'ligero',
  },
  {
    slug: 'dettaglio', numero: 'IV', titolo: 'Dettaglio', sottotitolo: 'Zoom al gesto',
    descrizione: 'La sección se fija y el scroll acerca la cámara hasta las manos de Adán y Dios. Narrativa guiada por un punto focal.',
    librerie: ['GSAP ScrollTrigger pin', 'Lenis'], opera: 'adamo', costo: 'ligero',
  },
  {
    slug: 'prospettiva', numero: 'V', titolo: 'Prospettiva', sottotitolo: 'Caminar hacia el punto de fuga',
    descrizione: 'Un túnel de cuadros en 3D con CSS perspective: el scroll mueve la cámara en el eje Z a través de una galería.',
    librerie: ['CSS 3D', 'GSAP ScrollTrigger'], opera: 'atene', costo: 'medio',
  },
  {
    slug: 'affresco', numero: 'VI', titolo: 'Affresco', sottotitolo: 'Shader sobre la pintura',
    descrizione: 'WebGL con OGL: la imagen se ondula como pigmento húmedo bajo el cursor y aparece un craquelado procedural. Lo más cercano a Immersive Garden.',
    librerie: ['OGL (WebGL)', 'GLSL'], opera: 'venere', costo: 'pesado',
  },
  {
    slug: 'flip', numero: 'VII', titolo: 'Galleria Flip', sottotitolo: 'De la sala al detalle',
    descrizione: 'GSAP Flip anima una obra desde la retícula de la galería hasta su vista de detalle, conservando la continuidad visual.',
    librerie: ['GSAP Flip'], opera: 'primavera', costo: 'ligero',
  },
  {
    slug: 'nativo', numero: 'VIII', titolo: 'Senza librerie', sottotitolo: 'Solo la plataforma',
    descrizione: 'Barra de progreso, revelados y parallax con animation-timeline, más transiciones entre páginas con View Transitions. Cero JavaScript.',
    librerie: ['CSS scroll-driven', 'View Transitions'], opera: 'vitruviano', costo: 'ligero',
  },
];

export const indiceDi = (slug: string) => esperimenti.findIndex((e) => e.slug === slug);
