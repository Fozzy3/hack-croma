import { Respuesta, interpretar } from '../../core/respuesta';

/** Chrome y Safari lo traen con prefijo y TypeScript no lo conoce: solo lo que se usa aquí. */
interface Reconocedor {
  lang: string;
  onresult: (evento: { results: { transcript: string }[][] }) => void;
  onend: () => void;
  start(): void;
  abort(): void;
}

const CONFIRMA: Record<Respuesta, string> = {
  si: 'que sí lo recibió',
  no: 'que no lo recibió',
  incompleto: 'que recibió menos de lo acordado',
  no_sabe: 'que no sabe si llegó',
};

/** La conversación con la voz y el oído del propio celular: sin costo, sin cuenta y con guion fijo. */
export class VozDispositivo {
  private viva = true;
  private oido: Reconocedor | null = null;

  constructor(private readonly alCambiar: (modo: 'habla' | 'escucha') => void) {}

  /** La respuesta ya confirmada, o null si no se entendió y hay que usar los botones. */
  async preguntar(nombre: string, item: string, municipio: string): Promise<Respuesta | null> {
    await this.decir(`${saludo()}, ¿hablo con ${nombre}? Le habla Lucía, asistente virtual de verificación de ayudas. ¿Tiene un minuto?`);
    if (interpretar(await this.escuchar()) === 'no') {
      await this.decir('Con gusto llamamos en otro momento. Que esté muy bien.');
      return null;
    }
    let pregunta = `Gracias. Nos informan que en ${municipio} ya entregaron: ${item}. ¿Usted recibió lo suyo?`;
    for (let intento = 0; intento < 2 && this.viva; intento++) {
      await this.decir(pregunta);
      const respuesta = interpretar(await this.escuchar());
      if (respuesta) {
        await this.decir(`Entonces registro ${CONFIRMA[respuesta]}. ¿Es correcto?`);
        if (interpretar(await this.escuchar()) === 'si') {
          return respuesta;
        }
      }
      pregunta = 'Disculpe, quiero anotarlo bien. ¿Lo recibió: sí, no, o recibió menos?';
    }
    await this.decir('No le pude entender. Por favor responda con los botones de la pantalla.');
    return null;
  }

  async despedir(respuesta: Respuesta): Promise<void> {
    await this.decir(respuesta === 'si' ? 'Me alegra. Muchas gracias por su tiempo. Que esté muy bien.'
      : 'Gracias por contarnos. Queda registrado para que una persona lo revise. Que esté muy bien.');
  }

  colgar(): void {
    this.viva = false;
    speechSynthesis.cancel();
    this.oido?.abort();
  }

  private decir(texto: string): Promise<void> {
    return new Promise((listo) => {
      if (!this.viva) {
        return listo();
      }
      this.alCambiar('habla');
      const frase = new SpeechSynthesisUtterance(texto);
      frase.lang = 'es-CO';
      const voces = speechSynthesis.getVoices();
      frase.voice = ['es-CO', 'es-US', 'es-419', 'es-MX', 'es']
        .map((lengua) => voces.find((v) => v.lang.replace('_', '-').startsWith(lengua))).find(Boolean) ?? null;
      // Algunos celulares nunca avisan que terminaron de hablar.
      const limite = setTimeout(listo, 3000 + texto.length * 100);
      frase.onend = frase.onerror = () => {
        clearTimeout(limite);
        listo();
      };
      speechSynthesis.speak(frase);
    });
  }

  /** Lo que dijo la persona; vacío si calló, si no hay permiso o si el navegador no sabe escuchar. */
  private escuchar(): Promise<string> {
    return new Promise((listo) => {
      const ventana = window as unknown as Record<string, (new () => Reconocedor) | undefined>;
      const Clase = ventana['SpeechRecognition'] ?? ventana['webkitSpeechRecognition'];
      if (!Clase || !this.viva) {
        return listo('');
      }
      this.alCambiar('escucha');
      let dicho = '';
      const oido = new Clase();
      const limite = setTimeout(() => oido.abort(), 10_000);
      oido.lang = 'es-CO';
      oido.onresult = ({ results }) => (dicho = results[0][0].transcript);
      oido.onend = () => {
        clearTimeout(limite);
        listo(dicho);
      };
      this.oido = oido;
      oido.start();
    });
  }
}

function saludo(): string {
  const hora = new Date().getHours();
  return hora < 12 ? 'Buenos días' : hora < 19 ? 'Buenas tardes' : 'Buenas noches';
}
