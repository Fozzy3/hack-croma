/** Voz y oído de mentira: lo que el app dice queda en `dicho` y las frases de la persona salen en orden. */
export function vozFalsa(frases: string[] = []) {
  const dicho: string[] = [];
  const oidos: Oido[] = [];

  class Frase {
    lang = '';
    voice = null;
    onend: (() => void) | null = null;
    onerror: (() => void) | null = null;
    constructor(readonly text: string) {}
  }

  class Oido {
    lang = '';
    onresult: ((e: unknown) => void) | null = null;
    onend: (() => void) | null = null;
    onerror: ((e: { error: string }) => void) | null = null;
    abortado = false;
    constructor() {
      oidos.push(this);
    }
    start(): void {
      if (frases.length) queueMicrotask(() => { this.oir(frases.shift()!); this.onend?.(); });
    }
    abort(): void {
      this.abortado = true;
      this.onend?.();
    }
    oir(texto: string, isFinal = true): void {
      this.onresult?.({ resultIndex: 0, results: [Object.assign([{ transcript: texto }], { isFinal })] });
    }
  }

  const sintesis = {
    /** False: la frase queda sonando hasta que alguien la corte. */
    termina: true,
    cancel: vi.fn(),
    getVoices: () => [{ lang: 'es-CO', name: 'Voz' }],
    addEventListener: () => undefined,
    speak(f: Frase) {
      dicho.push(f.text);
      if (this.termina) queueMicrotask(() => f.onend?.());
    },
  };
  vi.stubGlobal('speechSynthesis', sintesis);
  vi.stubGlobal('SpeechSynthesisUtterance', Frase);
  vi.stubGlobal('SpeechRecognition', Oido);
  return { dicho, oidos, sintesis };
}

/** Un micrófono que se puede negar; `pistas` deja ver si se soltó. */
export function microfono(permitido = true) {
  const pista = { stop: vi.fn() };
  const getUserMedia = vi.fn(() => (permitido ? Promise.resolve({ getTracks: () => [pista] }) : Promise.reject(new Error('negado'))));
  vi.stubGlobal('navigator', Object.assign(Object.create(navigator), { mediaDevices: { getUserMedia } }));
  return { pista, getUserMedia };
}
