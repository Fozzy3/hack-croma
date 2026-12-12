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
    descrizione: 'Un panorama con capas a distinta velocidad y la galería del sistema con un parallax interno sutil en cada miniatura.',
    librerie: ['GSAP ScrollTrigger', 'Lenis'], opera: 'citta-ideale', costo: 'ligero',
  },
  {
    slug: 'sfumato', numero: 'II', titolo: 'Sfumato', sottotitolo: 'Los mecenas',
    descrizione: 'La sección de patrocinadores: cada nivel emerge del sfumato en 0.7 s al entrar en pantalla, con logos monocromos del color del tema.',
    librerie: ['GSAP ScrollTrigger', 'CSS mask'], opera: 'primavera', costo: 'ligero',
  },
  {
    slug: 'dettaglio', numero: 'III', titolo: 'Dettaglio', sottotitolo: 'Zoom sin pérdida',
    descrizione: 'De la bóveda de la Sixtina a las manos de Adán y Dios. Pirámide de resolución: el zoom nunca supera 1 px nativo por px de pantalla.',
    librerie: ['GSAP ScrollTrigger pin', 'Lenis'], opera: 'sistina', costo: 'medio',
  },
  {
    slug: 'affresco', numero: 'IV', titolo: 'Affresco', sottotitolo: 'El velo de humo',
    descrizione: 'Shader WebGL hecho a mano: un velo de ruido con dominio deformado (Inigo Quilez) cubre la obra y el cursor lo disipa con calma.',
    librerie: ['OGL (WebGL)', 'GLSL'], opera: 'venere', costo: 'pesado',
  },
  {
    slug: 'flip', numero: 'V', titolo: 'Galleria', sottotitolo: 'De la sala al detalle',
    descrizione: 'El componente de galería del sistema: GSAP Flip lleva la obra desde la retícula hasta su ficha y la devuelve a su lugar.',
    librerie: ['GSAP Flip'], opera: 'dama', costo: 'ligero',
  },
  {
    slug: 'nativo', numero: 'VI', titolo: 'Senza librerie', sottotitolo: 'Solo la plataforma',
    descrizione: 'Barra de progreso, rotación, texto y cartas apiladas con animation-timeline y sticky; transiciones con View Transitions. Sin librerías.',
    librerie: ['CSS scroll-driven', 'View Transitions'], opera: 'vitruviano', costo: 'ligero',
  },
];

export const indiceDi = (slug: string) => esperimenti.findIndex((e) => e.slug === slug);
