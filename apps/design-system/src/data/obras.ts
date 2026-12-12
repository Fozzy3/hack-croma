/**
 * Catálogo de obras usadas por el sistema.
 * Todas son de dominio público (autores fallecidos hace más de 400 años)
 * y las reproducciones provienen de Wikimedia Commons.
 */
export interface Obra {
  id: string;
  titulo: string;
  tituloOriginal: string;
  autor: string;
  anio: string;
  tecnica: string;
  ubicacion: string;
  src: string;
  ancho: number;
  alto: number;
  /** Punto focal en % (para recortes, zooms y efectos) */
  foco: { x: number; y: number };
  fuente: string;
  /** Resolución del original (px reales) cuando el src es una versión reducida */
  nativo?: { ancho: number; alto: number };
  /** Recorte a resolución nativa para zooms sin pérdida, en px del original */
  ritaglio?: { src: string; x: number; y: number; ancho: number; alto: number };
}

const commons = (file: string) => `https://commons.wikimedia.org/wiki/File:${file}`;

export const obras: Obra[] = [
  {
    id: 'gioconda', titulo: 'La Gioconda', tituloOriginal: 'Ritratto di Monna Lisa del Giocondo',
    autor: 'Leonardo da Vinci', anio: 'c. 1503–1519', tecnica: 'Óleo sobre tabla de álamo',
    ubicacion: 'Musée du Louvre, París', src: '/obras/gioconda.jpg', ancho: 1342, alto: 2000,
    foco: { x: 50, y: 27 }, fuente: commons('Mona_Lisa,_by_Leonardo_da_Vinci,_from_C2RMF_retouched.jpg'),
  },
  {
    id: 'venere', titulo: 'El nacimiento de Venus', tituloOriginal: 'La nascita di Venere',
    autor: 'Sandro Botticelli', anio: 'c. 1484–1486', tecnica: 'Temple sobre lienzo',
    ubicacion: 'Galleria degli Uffizi, Florencia', src: '/obras/venere.jpg', ancho: 2000, alto: 1256,
    foco: { x: 49, y: 28 }, fuente: commons('Sandro_Botticelli_-_La_nascita_di_Venere_-_Google_Art_Project_-_edited.jpg'),
  },
  {
    id: 'adamo', titulo: 'La creación de Adán', tituloOriginal: 'Creazione di Adamo',
    autor: 'Michelangelo Buonarroti', anio: 'c. 1508–1512', tecnica: 'Fresco',
    ubicacion: 'Capilla Sixtina, Ciudad del Vaticano', src: '/obras/adamo.jpg', ancho: 2000, alto: 907,
    foco: { x: 38.5, y: 46 }, fuente: commons('Michelangelo_-_Creation_of_Adam_(cropped).jpg'),
  },
  {
    id: 'atene', titulo: 'La escuela de Atenas', tituloOriginal: "Scuola di Atene",
    autor: 'Rafael Sanzio', anio: '1509–1511', tecnica: 'Fresco',
    ubicacion: 'Stanza della Segnatura, Vaticano', src: '/obras/atene.jpg', ancho: 2000, alto: 1552,
    foco: { x: 50, y: 49 }, fuente: commons('"The_School_of_Athens"_by_Raffaello_Sanzio_da_Urbino.jpg'),
  },
  {
    id: 'vitruviano', titulo: 'El hombre de Vitruvio', tituloOriginal: 'Uomo vitruviano',
    autor: 'Leonardo da Vinci', anio: 'c. 1490', tecnica: 'Pluma y tinta sobre papel',
    ubicacion: "Gallerie dell'Accademia, Venecia", src: '/obras/vitruviano.jpg', ancho: 1471, alto: 2000,
    foco: { x: 50, y: 50 }, fuente: commons('Da_Vinci_Vitruve_Luc_Viatour.jpg'),
  },
  {
    id: 'dama', titulo: 'La dama del armiño', tituloOriginal: "Dama con l'ermellino",
    autor: 'Leonardo da Vinci', anio: 'c. 1489–1491', tecnica: 'Óleo sobre tabla de nogal',
    ubicacion: 'Museo Czartoryski, Cracovia', src: '/obras/dama.jpg', ancho: 1487, alto: 2000,
    foco: { x: 52, y: 30 }, fuente: commons('Lady_with_an_Ermine_-_Leonardo_da_Vinci_-_Google_Art_Project.jpg'),
  },
  {
    id: 'citta-ideale', titulo: 'La ciudad ideal', tituloOriginal: 'Città ideale',
    autor: 'Atribuida a Piero della Francesca', anio: 'c. 1480–1490', tecnica: 'Óleo sobre tabla',
    ubicacion: 'Galleria Nazionale delle Marche, Urbino', src: '/obras/citta-ideale.jpg', ancho: 2000, alto: 589,
    foco: { x: 50, y: 55 }, fuente: commons('Formerly_Piero_della_Francesca_-_Ideal_City_-_Galleria_Nazionale_delle_Marche_Urbino_2.jpg'),
  },
  {
    id: 'primavera', titulo: 'La primavera', tituloOriginal: 'Primavera',
    autor: 'Sandro Botticelli', anio: 'c. 1480', tecnica: 'Temple sobre tabla',
    ubicacion: 'Galleria degli Uffizi, Florencia', src: '/obras/primavera.jpg', ancho: 2000, alto: 1314,
    foco: { x: 50, y: 35 }, fuente: commons('Botticelli-primavera.jpg'),
  },
  {
    id: 'cena', titulo: 'La última cena', tituloOriginal: 'Ultima Cena',
    autor: 'Leonardo da Vinci', anio: '1495–1498', tecnica: 'Temple y óleo sobre yeso',
    ubicacion: 'Santa Maria delle Grazie, Milán', src: '/obras/cena.jpg', ancho: 2000, alto: 1127,
    foco: { x: 50, y: 40 }, fuente: commons('Última_Cena_-_Da_Vinci_5.jpg'),
  },
  {
    id: 'sistina', titulo: 'Bóveda de la Capilla Sixtina', tituloOriginal: 'Volta della Cappella Sistina',
    autor: 'Michelangelo Buonarroti', anio: '1508–1512', tecnica: 'Fresco',
    ubicacion: 'Capilla Sixtina, Ciudad del Vaticano', src: '/obras/sistina.jpg', ancho: 2400, alto: 1600,
    // Hueco entre los dedos de Dios y Adán, medido sobre el original de 6720 px
    foco: { x: 47.01, y: 47.25 },
    nativo: { ancho: 6720, alto: 4480 },
    ritaglio: { src: '/obras/sistina-dettaglio.jpg', x: 1143, y: 857, ancho: 4032, alto: 2520 },
    fuente: commons('Sistine_Chapel_ceiling,_Creation_of_Adam.jpg'),
  },
  {
    id: 'pacioli', titulo: 'Retrato de fra Luca Pacioli', tituloOriginal: 'Ritratto di Luca Pacioli',
    autor: "Atribuido a Jacopo de' Barbari", anio: '1495', tecnica: 'Óleo sobre tabla',
    ubicacion: 'Museo di Capodimonte, Nápoles', src: '/obras/pacioli.jpg', ancho: 1500, alto: 1250,
    foco: { x: 48, y: 25 }, fuente: commons('Pacioli.jpg'),
  },
];

export const obra = (id: string): Obra => {
  const o = obras.find((x) => x.id === id);
  if (!o) throw new Error(`Obra desconocida: ${id}`);
  return o;
};
