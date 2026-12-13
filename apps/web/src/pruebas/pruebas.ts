import { HttpBackend, HttpErrorResponse, HttpRequest, HttpResponse, provideHttpClient, withInterceptors } from '@angular/common/http';
import { Component, Provider, Type, provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import axe from 'axe-core';
import { defer } from 'rxjs';

import { rol } from '../app/core/api';
import { ayuda, tour } from '../app/core/guia';
import { modo, sesionInterceptor, yo } from '../app/core/sesion';

/** Lo que salió hacia la API: con esto se comprueba qué se pidió, con qué cargo y con qué cuerpo. */
export interface Pedido {
  metodo: string;
  ruta: string;
  params: Record<string, string>;
  cuerpo: unknown;
  rol: string | null;
  token: string | null;
  conSesion: boolean;
}

class Falla {
  constructor(readonly status: number, readonly cuerpo: unknown) {}
}

/** Una respuesta de error de la API: `falla(409, { regla: 'C1', … })`. Con 0, la API no respondió. */
export const falla = (status: number, cuerpo: unknown = { error: `error ${status}` }): Falla => new Falla(status, cuerpo);

/** `'GET /cuadre'` → el dato, una `falla`, una promesa de cualquiera de los dos o una función que los calcula. Lo que no esté responde 404. */
export type Rutas = Record<string, unknown>;

/** Una API de mentira detrás del HttpClient de verdad: `Api`, sus encabezados y el interceptor corren como en el app. */
export class ApiFalsa {
  readonly pedidos: Pedido[] = [];

  constructor(public rutas: Rutas) {}

  readonly handle = (p: HttpRequest<unknown>) => {
    const pedido: Pedido = {
      metodo: p.method,
      ruta: p.url.replace('http://localhost:8080', ''),
      params: Object.fromEntries(p.params.keys().map((k) => [k, p.params.get(k)!])),
      cuerpo: p.body,
      rol: p.headers.get('X-Rol'),
      token: p.headers.get('X-Api-Token'),
      conSesion: p.withCredentials,
    };
    this.pedidos.push(pedido);
    const llave = `${pedido.metodo} ${pedido.ruta}`;
    const respuesta = llave in this.rutas ? this.rutas[llave] : falla(404, { error: `sin respuesta preparada para ${llave}` });
    const valor: unknown = typeof respuesta === 'function' ? respuesta(pedido) : respuesta;
    return defer(async () => {
      const listo = await valor;   // con una promesa, la prueba decide cuándo contesta la API
      if (listo instanceof Falla) throw new HttpErrorResponse({ status: listo.status, error: listo.cuerpo, url: p.url });
      return new HttpResponse({ body: listo instanceof Blob ? listo : structuredClone(listo), status: 200, url: p.url });
    });
  };

  /** Los cuerpos enviados a una ruta, en orden. */
  enviados(ruta: string): Pedido[] {
    return this.pedidos.filter((p) => p.metodo === 'POST' && p.ruta === ruta);
  }
}

@Component({ template: '' })
class Otra {}

/** Los signals del app son globales: cada prueba arranca como una visita nueva. */
beforeEach(() => {
  localStorage.clear();
  sessionStorage.clear();
  rol.set('coordinador');
  yo.set(null);
  modo.set(null);
  ayuda.set(false);
  tour.set('cerrado');
});

afterEach(() => {
  // Antes de devolver el navegador: al destruirse, las pantallas sueltan la voz y el micrófono.
  TestBed.resetTestingModule();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

export function preparar(rutas: Rutas = {}, providers: Provider[] = []): ApiFalsa {
  const api = new ApiFalsa(rutas);
  TestBed.configureTestingModule({
    providers: [
      provideZonelessChangeDetection(),
      provideRouter([{ path: '**', component: Otra }]),
      provideHttpClient(withInterceptors([sesionInterceptor])),
      { provide: HttpBackend, useValue: api },
      ...providers,
    ],
  });
  return api;
}

/** Una respuesta que llega cuando la prueba quiera: para lo que pasa si la API contesta tarde o en desorden. */
export function demorada<T>(): { promesa: Promise<T>; llegar: (valor: T) => void } {
  let llegar!: (valor: T) => void;
  return { promesa: new Promise<T>((listo) => (llegar = listo)), llegar: (v) => llegar(v) };
}

/** Deja terminar las respuestas encadenadas y vuelve a dibujar. */
export async function asentar(f: ComponentFixture<unknown>): Promise<void> {
  for (let i = 0; i < 5; i++) {
    await new Promise((listo) => setTimeout(listo));
    // Con un pedido sin contestar nunca queda estable: se espera un momento y ya.
    await Promise.race([f.whenStable(), new Promise((listo) => setTimeout(listo, 20))]);
  }
}

export interface Montaje<T> {
  f: ComponentFixture<T>;
  el: HTMLElement;
  api: ApiFalsa;
}

export async function montar<T>(
  componente: Type<T>,
  { rutas = {}, entradas = {}, cargo = 'coordinador' }: { rutas?: Rutas; entradas?: Record<string, unknown>; cargo?: string } = {},
): Promise<Montaje<T>> {
  const api = preparar(rutas);
  rol.set(cargo);
  const f = TestBed.createComponent(componente);
  for (const [nombre, valor] of Object.entries(entradas)) f.componentRef.setInput(nombre, valor);
  await asentar(f);
  return { f, el: f.nativeElement as HTMLElement, api };
}

/** El texto como se lee: sin saltos ni los espacios duros de Intl. */
export const texto = (nodo: Element | null | undefined): string => (nodo?.textContent ?? '').replace(/\s+/g, ' ').trim();

/** Un botón o enlace por su nombre accesible. Falla si no está: así una prueba nunca pasa por tocar lo que no existe. */
export function boton(el: ParentNode, nombre: string | RegExp): HTMLButtonElement {
  const hallado = buscarBoton(el, nombre);
  if (!hallado) throw new Error(`no está el botón «${nombre}». Hay: ${[...el.querySelectorAll('button, a')].map(rotulo).join(' | ')}`);
  return hallado;
}

export function buscarBoton(el: ParentNode, nombre: string | RegExp): HTMLButtonElement | undefined {
  return [...el.querySelectorAll<HTMLButtonElement>('button, a')]
    .find((b) => (typeof nombre === 'string' ? rotulo(b) === nombre : nombre.test(rotulo(b))));
}

const rotulo = (b: Element): string => b.getAttribute('aria-label') ?? texto(b);

export async function tocar(m: { f: ComponentFixture<unknown>; el: ParentNode }, nombre: string | RegExp): Promise<void> {
  boton(m.el, nombre).click();
  await asentar(m.f);
}

/** Escribe en los campos de un formulario por su `name`, con los mismos eventos que una persona. */
export async function llenar(m: { f: ComponentFixture<unknown>; el: ParentNode }, campos: Record<string, string>): Promise<void> {
  for (const [nombre, valor] of Object.entries(campos)) {
    const campo = m.el.querySelector<HTMLInputElement>(`[name="${nombre}"]`);
    if (!campo) throw new Error(`no está el campo «${nombre}»`);
    campo.value = valor;
    if (campo.value !== valor) throw new Error(`«${nombre}» no acepta «${valor}»`);
    campo.dispatchEvent(new Event('input', { bubbles: true }));
    campo.dispatchEvent(new Event('change', { bubbles: true }));
  }
  await asentar(m.f);
}

/** Fallas de WCAG 2.1 A y AA. El contraste no se puede medir en jsdom: eso se mira en el navegador. */
export async function accesibilidad(el: Element): Promise<string[]> {
  const { violations } = await axe.run(el, {
    runOnly: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'],
    rules: { 'color-contrast': { enabled: false } },
  });
  return violations.flatMap((v) => v.nodes.map((n) => `${v.id}: ${n.html.slice(0, 160)}`));
}
