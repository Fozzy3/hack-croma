import { Respuesta, cantidadDicha, interpretar } from '../../core/respuesta';

/** Chrome y Safari lo traen con prefijo y TypeScript no lo conoce: solo lo que se usa aquí. */
interface Reconocedor {
  lang: string;
  onresult: (evento: { results: { transcript: string }[][] }) => void;
  onend: () => void;
  start(): void;
  abort(): void;
}

/** Lo que se pregunta: un hecho, no un sí o un no. Lo esperado no viene: el celular nunca lo sabe. */
export interface Pregunta {
  item: string;
  municipio: string;
  /** «¿Cuántas unidades de «Agua» llegaron a su hogar? ¿Y de qué marca eran?» */
  pregunta: string;
  unidad: string;
  /** marca, color, tamaño, presentación… o null: solo se pregunta la cantidad. */
  atributoTipo: string | null;
}

/** Lo que dijo, ya confirmado. `cantidad` null = no sabe. */
export interface Dicho {
  respuesta?: Respuesta;
  cantidad?: number;
  atributo?: string;
}

/** La conversación con la voz y el oído del propio celular: sin costo, sin cuenta y con guion fijo. */
export class VozDispositivo {
  viva = true;
  private oido: Reconocedor | null = null;

  constructor(private readonly alCambiar: (modo: 'habla' | 'escucha') => void) {}

  /**
   * Lo que dijo, ya confirmado, o null si no se entendió y hay que usar los botones. Pregunta cuántos llegaron
   * (y el atributo, si la factura lo trae) sin decir cuántos se esperan: eso lo compara el sistema.
   */
  async preguntar(nombre: string, p: Pregunta): Promise<Dicho | null> {
    if (!('speechSynthesis' in window)) return null;   // no sabe hablar: se contesta en la pantalla
    await this.decir(`${saludo()}, ¿hablo con ${nombre}? Le habla Lucía, asistente virtual de verificación de ayudas. ¿Tiene un minuto?`);
    if (interpretar(await this.escuchar()) === 'no') {
      await this.decir('Con gusto llamamos en otro momento. Que esté muy bien.');
      return null;
    }
    const pregunta = p.pregunta.replace(/ ¿Y de qué .*$/, '').replace(/[«»]/g, '');
    let dicho = `Gracias. Estamos verificando una entrega de ayudas en ${p.municipio}. ${pregunta}`;
    for (let intento = 0; intento < 2 && this.viva; intento++) {
      await this.decir(dicho);
      const frase = await this.escuchar();
      if (interpretar(frase) === 'no_sabe') {
        await this.decir('Entonces registro que no sabe cuántos llegaron. ¿Es correcto?');
        if (interpretar(await this.escuchar()) === 'si') return { respuesta: 'no_sabe' };
      } else {
        const cantidad = cantidadDicha(frase);
        if (cantidad !== null) {
          const atributo = p.atributoTipo && cantidad > 0 ? await this.atributo(p.atributoTipo) : '';
          const de = atributo ? `, de ${p.atributoTipo} ${atributo}` : '';
          await this.decir(`Entonces registro ${cantidad === 0 ? 'que no le llegó nada' : `${cantidad} ${p.unidad}${de}`}. ¿Es correcto?`);
          if (interpretar(await this.escuchar()) === 'si') return { cantidad, ...(atributo ? { atributo } : {}) };
        }
      }
      dicho = `Disculpe, quiero anotarlo bien. ${pregunta} Puede decirme el número, o que no sabe.`;
    }
    await this.decir('No le pude entender. Por favor responda en la pantalla.');
    return null;
  }

  private async atributo(tipo: string): Promise<string> {
    await this.decir(`¿Y de qué ${tipo} eran?`);
    const dicho = (await this.escuchar()).trim();
    return interpretar(dicho) === 'no_sabe' ? '' : dicho.slice(0, 100);
  }

  /** Igual para todos: no le dice si cuadró con la factura. */
  async despedir(): Promise<void> {
    await this.decir('Gracias por contarnos. Queda registrado. Que esté muy bien.');
  }

  colgar(): void {
    this.viva = false;
    this.callar();
  }

  /** Corta lo que dice o escucha ahora; la conversación sigue. */
  callar(): void {
    if ('speechSynthesis' in window) speechSynthesis.cancel();
    this.oido?.abort();
  }

  decir(texto: string): Promise<void> {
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
  escuchar(): Promise<string> {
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
