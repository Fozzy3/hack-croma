/** Lo que un navegador trae y jsdom no. Corre antes de cada archivo de pruebas; aquí no se importa nada del app. */
const nada = (): void => undefined;

// Node 26 trae su propio localStorage, vacío sin un archivo, y tapa el de jsdom.
const { jsdom } = globalThis as unknown as { jsdom: { window: Window } };
for (const nombre of ['localStorage', 'sessionStorage'] as const) {
  Object.defineProperty(globalThis, nombre, { configurable: true, writable: true, value: jsdom.window[nombre] });
}

globalThis.matchMedia ??= ((media: string) => ({ media, matches: false, addEventListener: nada, removeEventListener: nada })) as never;
globalThis.ResizeObserver ??= class { observe = nada; unobserve = nada; disconnect = nada; };
Element.prototype.scrollIntoView ??= nada;
Element.prototype.animate ??= (() => ({ cancel: nada })) as never;
// Los de Node no aceptan los Blob de jsdom.
URL.createObjectURL = () => 'blob:prueba';
URL.revokeObjectURL = nada;
// Sin canvas: el humo y la onda se quedan quietos, como en un equipo sin WebGL.
HTMLCanvasElement.prototype.getContext = (() => null) as never;

HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) { this.open = true; };
HTMLDialogElement.prototype.close ??= function (this: HTMLDialogElement) {
  if (!this.open) return;
  this.open = false;
  this.dispatchEvent(new Event('close'));
};

// axe recorre la pantalla entera: en las grandes, con la máquina ocupada, pasa de los 5 s de fábrica.
vi.setConfig({ testTimeout: 20_000 });
