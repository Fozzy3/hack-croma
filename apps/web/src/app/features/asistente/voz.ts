import { signal } from '@angular/core';
import type { Conversation } from '@elevenlabs/client';

import { AsistenteService, ConfigAsistente, falla } from './asistente.service';
import { plano } from './markdown';

export type Motor = 'elevenlabs' | 'navegador' | 'whisper';
export type EstadoVoz = 'apagada' | 'conectando' | 'escucha' | 'piensa' | 'habla';

export const NOMBRE_MOTOR: Record<Motor, string> = {
  elevenlabs: 'ElevenLabs',
  navegador: 'Voz del navegador',
  whisper: 'Whisper',
};

/** Chrome y Safari lo traen con prefijo y TypeScript no lo conoce: solo lo que se usa aquí. */
interface Reconocedor {
  lang: string;
  continuous: boolean;
  interimResults: boolean;
  onresult: ((evento: EventoOido) => void) | null;
  onerror: ((evento: { error: string }) => void) | null;
  onend: (() => void) | null;
  start(): void;
  abort(): void;
}
interface EventoOido {
  resultIndex: number;
  results: ArrayLike<{ isFinal: boolean; 0: { transcript: string } }>;
}

interface Grabacion {
  grabadora: MediaRecorder;
  trozos: Blob[];
  desde: number;
  conVoz: boolean;
}

/** Lo que se espera a ElevenLabs antes de seguir con la voz del navegador. */
const ESPERA_ELEVENLABS = 8000;
/** Volumen (RMS) que cuenta como voz; más alto mientras habla el asistente, por el eco. */
const UMBRAL = 0.035;
const UMBRAL_ENCIMA = 0.09;
/** Silencio que cierra una pregunta grabada. */
const SILENCIO = 1200;
const MAX_GRABACION = 30_000;
const MAX_AUDIO = 2 * 1024 * 1024;
/** Errores del reconocedor que significan «aquí no hay servicio»: sigue Whisper. */
const SIN_SERVICIO = ['service-not-allowed', 'network', 'language-not-supported'];

/**
 * El modo voz del asistente. Tres motores, del mejor al más básico: ElevenLabs (si la API lo
 * prende), el reconocimiento y la síntesis del navegador, o grabar y transcribir con Whisper.
 */
export class VozAsistente {
  readonly estado = signal<EstadoVoz>('apagada');
  readonly motor = signal<Motor | null>(null);
  /** Lo que se va entendiendo mientras la persona habla. */
  readonly parcial = signal('');
  readonly aviso = signal('');

  /** Cambia al detener: los avisos de una sesión vieja se ignoran. */
  private turno = 0;
  private sesion: Conversation | null = null;
  private silenciada = false;
  private flujo: MediaStream | null = null;
  private audio: AudioContext | null = null;
  private analizador: AnalyserNode | null = null;
  private muestras: Float32Array<ArrayBuffer> | null = null;
  private oido: Reconocedor | null = null;
  private grabacion: Grabacion | null = null;
  private reloj = 0;
  private ultimaVoz = 0;
  private encima = 0;
  /** Lo que el asistente dice en voz alta, para no tomar su eco como pregunta. */
  private dicho = '';
  private hastaEco = 0;

  constructor(private readonly asistente: AsistenteService) {}

  activa(): boolean {
    return this.estado() !== 'apagada';
  }

  /** Se llama desde un toque: el navegador solo deja abrir el audio así. */
  async iniciar(config: ConfigAsistente | null): Promise<void> {
    this.detener();
    const turno = this.turno;
    this.aviso.set('');
    this.estado.set('conectando');
    this.audio = new AudioContext();
    void this.audio.resume();

    const agente = config?.voz.elevenlabs ? config.voz.agente : null;
    if (agente && (await this.conElevenLabs(agente, turno))) {
      return;
    }
    if (turno !== this.turno) {
      return;
    }
    const Clase = claseOido();
    if (!navigator.mediaDevices?.getUserMedia || (!Clase && typeof MediaRecorder === 'undefined')) {
      return this.fallar('Este navegador no puede usar el micrófono. Escribe la pregunta.');
    }
    try {
      await this.abrirMicrofono();
    } catch {
      return this.fallar('Sin permiso de micrófono. Puedes escribir la pregunta.');
    }
    if (turno !== this.turno) {
      return;
    }
    if (!('speechSynthesis' in window)) {
      this.aviso.set('Este navegador no puede hablar: las respuestas quedan escritas en el chat.');
    }
    if (Clase) {
      this.conNavegador(Clase, turno);
    } else {
      this.conWhisper(turno);
    }
  }

  /** Corta la voz del asistente. True si estaba hablando. */
  callar(): boolean {
    if (this.estado() !== 'habla') {
      return false;
    }
    if (this.sesion) {
      // ElevenLabs no tiene «callar»: se baja el volumen hasta su siguiente turno.
      this.sesion.setVolume({ volume: 0 });
      this.sesion.sendUserActivity();
      this.silenciada = true;
    } else if ('speechSynthesis' in window) {
      speechSynthesis.cancel();
    }
    this.estado.set('escucha');
    this.escuchar();
    return true;
  }

  /** Nivel de 0 a 1 para la onda. */
  nivel(): number {
    if (this.sesion) {
      return Math.min(1, Math.max(this.sesion.getInputVolume(), this.sesion.getOutputVolume()) * 1.4);
    }
    return Math.min(1, this.rms() * 7);
  }

  /** Suelta el micrófono y termina lo que esté abierto. */
  detener(): void {
    this.turno++;
    clearInterval(this.reloj);
    const sesion = this.sesion;
    this.sesion = null;
    this.silenciada = false;
    void sesion?.endSession().catch(() => undefined);
    if (this.oido) {
      this.oido.onend = this.oido.onresult = this.oido.onerror = null;
      this.oido.abort();
      this.oido = null;
    }
    if ('speechSynthesis' in window) {
      speechSynthesis.cancel();
    }
    const grabadora = this.grabacion?.grabadora;
    this.grabacion = null;
    if (grabadora && grabadora.state !== 'inactive') {
      grabadora.stop();
    }
    this.flujo?.getTracks().forEach((pista) => pista.stop());
    this.flujo = null;
    void this.audio?.close().catch(() => undefined);
    this.audio = this.analizador = this.muestras = null;
    this.estado.set('apagada');
    this.motor.set(null);
    this.parcial.set('');
  }

  private fallar(aviso: string): void {
    this.detener();
    this.aviso.set(aviso);
  }

  // ─── ElevenLabs ────────────────────────────────────────────────────────

  /** False si no conectó a tiempo: sigue el navegador. */
  private async conElevenLabs(agente: string, turno: number): Promise<boolean> {
    const vigente = (): boolean => turno === this.turno;
    let abandonada = false;
    try {
      const { Conversation } = await import('@elevenlabs/client');
      const inicio = Conversation.startSession({
        agentId: agente,
        connectionType: 'webrtc',
        clientTools: {
          consultar_asistente: async ({ pregunta }: { pregunta?: string }) => this.consultarPorVoz(String(pregunta ?? ''), turno),
        },
        onMessage: ({ message, role }) => {
          if (vigente() && message.trim()) {
            this.asistente.agregar(role === 'user' ? 'persona' : 'asistente', message.trim(), true);
          }
        },
        onModeChange: ({ mode }) => {
          if (!vigente() || !this.sesion) {
            return;
          }
          if (mode === 'speaking') {
            this.estado.set('habla');
          } else {
            if (this.silenciada) {
              this.sesion.setVolume({ volume: 1 });
              this.silenciada = false;
            }
            this.estado.set('escucha');
          }
        },
        onDisconnect: () => {
          if (vigente() && this.sesion) {
            this.sesion = null;
            this.fallar('La sesión de voz terminó.');
          }
        },
      });
      // Si conecta tarde o ya cerraron el panel, se cierra para no gastar minutos.
      inicio.then((sesion) => (abandonada || !vigente()) && void sesion.endSession(), () => undefined);
      const sesion = await Promise.race([inicio, new Promise<null>((listo) => setTimeout(listo, ESPERA_ELEVENLABS, null))]);
      if (sesion && vigente()) {
        this.sesion = sesion;
        this.motor.set('elevenlabs');
        this.estado.set('escucha');
        return true;
      }
    } catch {
      // Sin minutos, sin red o agente mal configurado: sigue la voz del navegador.
    }
    abandonada = true;
    if (vigente()) {
      this.aviso.set('ElevenLabs no respondió; sigue la voz del navegador.');
    }
    return false;
  }

  /** La herramienta de cliente `consultar_asistente`: el agente pone la voz, el núcleo los datos. */
  private async consultarPorVoz(pregunta: string, turno: number): Promise<string> {
    if (turno === this.turno) {
      this.estado.set('piensa');
    }
    try {
      return (await this.asistente.consultar(pregunta, 'voz')).respuesta;
    } catch (err) {
      return `No pude consultar los datos: ${falla(err)}.`;
    }
  }

  // ─── navegador ─────────────────────────────────────────────────────────

  private conNavegador(Clase: new () => Reconocedor, turno: number): void {
    const oido = new Clase();
    oido.lang = 'es-CO';
    oido.continuous = true;
    oido.interimResults = true;
    oido.onresult = ({ resultIndex, results }) => {
      let final = '';
      let interino = '';
      for (let i = resultIndex; i < results.length; i++) {
        if (results[i].isFinal) {
          final += results[i][0].transcript;
        } else {
          interino += results[i][0].transcript;
        }
      }
      this.oir(final.trim(), interino.trim(), turno);
    };
    oido.onerror = ({ error }) => {
      if (SIN_SERVICIO.includes(error) && typeof MediaRecorder !== 'undefined') {
        // Chromium sin servicio de Google (Linux): mejor grabar y transcribir.
        oido.onend = null;
        this.oido = null;
        this.conWhisper(turno);
      } else if (error === 'not-allowed') {
        this.fallar('El navegador no dio permiso para escuchar.');
      }
    };
    // En modo continuo igual se apaga tras un rato de silencio: se vuelve a prender.
    oido.onend = () => window.setTimeout(() => {
      if (turno === this.turno && this.oido === oido) {
        try {
          oido.start();
        } catch {
          // ya estaba prendido
        }
      }
    }, 250);
    this.oido = oido;
    this.motor.set('navegador');
    this.estado.set('escucha');
    oido.start();
  }

  private oir(final: string, interino: string, turno: number): void {
    const oido = `${final} ${interino}`.trim();
    if (turno !== this.turno || !oido || this.esEco(oido)) {
      return;
    }
    if (this.estado() === 'habla') {
      if (palabras(oido).length < 2) {
        return;   // un ruido no interrumpe
      }
      this.callar();
    }
    if (this.estado() !== 'escucha') {
      return;
    }
    this.parcial.set(oido);
    if (final) {
      this.parcial.set('');
      void this.responder(final, turno);
    }
  }

  /** Lo oído se parece demasiado a lo que el asistente acaba de decir. */
  private esEco(oido: string): boolean {
    if (this.estado() !== 'habla' && Date.now() > this.hastaEco) {
      return false;
    }
    const dichas = new Set(palabras(this.dicho));
    const oidas = palabras(oido);
    return oidas.filter((p) => dichas.has(p)).length >= oidas.length * 0.6;
  }

  // ─── Whisper ───────────────────────────────────────────────────────────

  private conWhisper(turno: number): void {
    this.motor.set('whisper');
    this.estado.set('escucha');
    this.escuchar();
    this.reloj = window.setInterval(() => this.vigilar(turno), 50);
  }

  /** Graba mientras escucha. Solo con Whisper; si ya graba, no hace nada. */
  private escuchar(): void {
    if (this.motor() !== 'whisper' || !this.flujo || this.grabacion) {
      return;
    }
    const tipo = ['audio/webm;codecs=opus', 'audio/ogg;codecs=opus', 'audio/webm', 'audio/ogg']
      .find((t) => MediaRecorder.isTypeSupported(t));
    const grabadora = new MediaRecorder(this.flujo, tipo ? { mimeType: tipo } : undefined);
    const grabacion: Grabacion = { grabadora, trozos: [], desde: Date.now(), conVoz: false };
    grabadora.ondataavailable = ({ data }) => data.size && grabacion.trozos.push(data);
    this.grabacion = grabacion;
    grabadora.start(250);
  }

  private soltarGrabacion(): Promise<Blob | null> {
    const grabacion = this.grabacion;
    this.grabacion = null;
    if (!grabacion || grabacion.grabadora.state === 'inactive') {
      return Promise.resolve(null);
    }
    return new Promise((listo) => {
      grabacion.grabadora.onstop = () =>
        // La API acepta el tipo sin parámetros (audio/webm, no audio/webm;codecs=opus).
        listo(new Blob(grabacion.trozos, { type: (grabacion.grabadora.mimeType || 'audio/webm').split(';')[0] }));
      grabacion.grabadora.stop();
    });
  }

  /** Detector de voz simple por volumen: decide cuándo empieza y termina la pregunta. */
  private vigilar(turno: number): void {
    if (turno !== this.turno) {
      return;
    }
    const nivel = this.rms();
    const ahora = Date.now();
    if (this.estado() === 'habla') {
      // La persona habla encima del asistente: se corta y se graba lo que dice.
      this.encima = nivel > UMBRAL_ENCIMA ? this.encima + 50 : 0;
      if (this.encima >= 250 && this.callar() && this.grabacion) {
        this.grabacion.conVoz = true;
        this.ultimaVoz = ahora;
      }
      return;
    }
    const grabacion = this.grabacion;
    if (this.estado() !== 'escucha' || !grabacion) {
      return;
    }
    if (nivel > UMBRAL) {
      grabacion.conVoz = true;
      this.ultimaVoz = ahora;
    }
    const dura = ahora - grabacion.desde;
    if (grabacion.conVoz && (ahora - this.ultimaVoz > SILENCIO || dura > MAX_GRABACION)) {
      void this.enviarGrabacion(turno);
    } else if (!grabacion.conVoz && dura > 15_000) {
      void this.soltarGrabacion();   // solo silencio: se descarta y se empieza otra
      this.escuchar();
    }
  }

  private async enviarGrabacion(turno: number): Promise<void> {
    this.estado.set('piensa');
    this.parcial.set('Transcribiendo…');
    const audio = await this.soltarGrabacion();
    let texto = '';
    if (audio && audio.size > MAX_AUDIO) {
      this.aviso.set('La grabación quedó muy larga. Intenta una pregunta más corta.');
    } else if (audio) {
      try {
        texto = await this.asistente.transcribir(audio);
      } catch (err) {
        if (turno === this.turno) {
          this.aviso.set(`No se pudo transcribir: ${falla(err)}.`);
        }
      }
    }
    if (turno !== this.turno) {
      return;
    }
    this.parcial.set('');
    if (texto) {
      await this.responder(texto, turno);
    } else {
      this.estado.set('escucha');
      this.escuchar();
    }
  }

  // ─── común ─────────────────────────────────────────────────────────────

  private async responder(texto: string, turno: number): Promise<void> {
    this.estado.set('piensa');
    this.aviso.set('');
    const r = await this.asistente.preguntar(texto, 'voz');
    if (turno !== this.turno) {
      return;
    }
    if (r) {
      await this.decir(r.respuesta, turno);
    }
    if (turno === this.turno) {
      this.estado.set('escucha');
      this.escuchar();
    }
  }

  /** Lee la respuesta frase por frase: Chrome corta las frases largas a los 15 s. */
  private async decir(texto: string, turno: number): Promise<void> {
    if (!('speechSynthesis' in window)) {
      return;
    }
    this.dicho = plano(texto);
    this.estado.set('habla');
    const voz = await mejorVoz();
    for (const frase of this.dicho.split(/(?<=[.!?])\s+/)) {
      if (turno !== this.turno || this.estado() !== 'habla') {
        break;
      }
      await hablar(frase, voz);
    }
    this.hastaEco = Date.now() + 1500;
  }

  private async abrirMicrofono(): Promise<void> {
    this.flujo = await navigator.mediaDevices.getUserMedia({
      audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true },
    });
    if (this.audio) {
      const analizador = this.audio.createAnalyser();
      analizador.fftSize = 1024;
      this.audio.createMediaStreamSource(this.flujo).connect(analizador);
      this.analizador = analizador;
      this.muestras = new Float32Array(analizador.fftSize);
    }
  }

  private rms(): number {
    if (!this.analizador || !this.muestras) {
      return 0;
    }
    this.analizador.getFloatTimeDomainData(this.muestras);
    let suma = 0;
    for (const v of this.muestras) {
      suma += v * v;
    }
    return Math.sqrt(suma / this.muestras.length);
  }
}

function claseOido(): (new () => Reconocedor) | undefined {
  const ventana = window as unknown as Record<string, (new () => Reconocedor) | undefined>;
  return ventana['SpeechRecognition'] ?? ventana['webkitSpeechRecognition'];
}

function palabras(texto: string): string[] {
  return texto.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().match(/[a-z0-9]+/g) ?? [];
}

let vozElegida: SpeechSynthesisVoice | null | undefined;

/** La mejor voz en español: primero el acento, luego las voces «naturales» o de red. */
async function mejorVoz(): Promise<SpeechSynthesisVoice | null> {
  if (vozElegida !== undefined) {
    return vozElegida;
  }
  let voces = speechSynthesis.getVoices();
  if (!voces.length) {
    // Chrome las carga después de la primera llamada.
    await new Promise((listo) => {
      speechSynthesis.addEventListener('voiceschanged', listo, { once: true });
      setTimeout(listo, 1000);
    });
    voces = speechSynthesis.getVoices();
  }
  const calidad = (v: SpeechSynthesisVoice): number => (/natural|neural|premium|enhanced|online|google/i.test(v.name) ? 1 : 0);
  for (const lengua of ['es-co', 'es-mx', 'es-es', 'es-us', 'es-419', 'es']) {
    const candidatas = voces.filter((v) => v.lang.replace('_', '-').toLowerCase().startsWith(lengua));
    if (candidatas.length) {
      vozElegida = candidatas.sort((a, b) => calidad(b) - calidad(a))[0];
      return vozElegida;
    }
  }
  return null;
}

function hablar(frase: string, voz: SpeechSynthesisVoice | null): Promise<void> {
  return new Promise((listo) => {
    const dicho = new SpeechSynthesisUtterance(frase);
    dicho.lang = voz?.lang ?? 'es-CO';
    dicho.voice = voz;
    // Algunos navegadores nunca avisan que terminaron.
    const limite = setTimeout(listo, 4000 + frase.length * 90);
    dicho.onend = dicho.onerror = () => {
      clearTimeout(limite);
      listo();
    };
    speechSynthesis.speak(dicho);
  });
}
