/** Comportamiento de la portada. Todo es mejora: sin este archivo la página se lee y se usa igual. */
import { crearHumo } from './humo';

const quieto = matchMedia('(prefers-reduced-motion: reduce)').matches;
const $ = <T extends HTMLElement>(s: string, en: ParentNode = document) => en.querySelector<T>(s);

/** Avisa una vez, cuando el elemento entra en pantalla */
const alVer = (el: Element, margen: string) => new Promise<void>((listo) => {
  const io = new IntersectionObserver((es) => { if (es.some((e) => e.isIntersecting)) { io.disconnect(); listo(); } }, { rootMargin: margen });
  io.observe(el);
});
const espera = (ms: number) => new Promise((r) => setTimeout(r, ms));

/** El humo de La Gioconda se pide aparte, con la pintura del tamaño de la pantalla. Sin WebGL queda la imagen. */
export async function apertura(): Promise<void> {
  const caja = $('[data-gioconda]')!;
  const { grande, chica, ancho, alto } = JSON.parse(caja.dataset.gioconda!);
  const { avviaBannerGL } = await import('./banner-gl');
  avviaBannerGL(caja, 'sfumato', { src: innerWidth <= 900 ? chica : grande, ancho, alto });
  caja.classList.toggle('sin-gl', !$('canvas', caja));
}

export function escena(crear = crearHumo): void {
  const seccion = $('[data-escena]')!;
  const caja = $('[data-humo="manos"]', seccion)!;
  const camino = $('.camino', seccion)!;
  // Con movimiento reducido, o si ya la pasaron de largo, se queda en el cuadro final.
  if (quieto || seccion.getBoundingClientRect().top < 0) return;
  seccion.classList.add('espera');

  const cuadro = alVer(caja, '300px 0px').then(() => crear(caja, { foco: [0.505, 0.47, 0.55], dura: 1.8 }));
  const visto = alVer(caja, '0px 0px -22% 0px');
  Promise.all([cuadro, visto]).then(([humo]) => humo?.despejar());
  const llegada = alVer(camino, '0px 0px -30% 0px').then(() => { seccion.classList.replace('espera', 'corre'); return espera(2200); });
  seccion.classList.add('callada');
  Promise.all([cuadro, llegada, visto.then(() => espera(900))]).then(([humo]) => { humo?.enrojecer(); seccion.classList.remove('callada'); });
}

export function barra(): void {
  const b = $('[data-barra]')!;
  // Transparente mientras la pintura esté debajo; negra en cuanto llega lo demás.
  new IntersectionObserver((es) => b.classList.toggle('arriba', es.at(-1)!.isIntersecting), { rootMargin: '-72px 0px 0px 0px' }).observe($('.apertura')!);
  const menu = $<HTMLDetailsElement>('[data-menu]')!;
  menu.addEventListener('click', (e) => { if ((e.target as Element).closest('a')) menu.open = false; });
  addEventListener('keydown', (e) => { if (e.key === 'Escape' && menu.open) { menu.open = false; $('summary', menu)!.focus(); } });
}

/** Sin JS, la lista son enlaces a cada muestra. Con JS son pestañas (flechas, Inicio y Fin). */
export function pestanas(): void {
  const caja = $('[data-pestanas]')!;
  const lista = $('.lista', caja)!;
  const enlaces = [...lista.querySelectorAll('a')];
  const paneles = enlaces.map((a) => document.getElementById(a.hash.slice(1))!);
  let espera = 0;
  const elegir = (n: number, foco = false) => enlaces.forEach((a, i) => {
    const si = i === n;
    a.setAttribute('aria-selected', String(si));
    a.tabIndex = si ? 0 : -1;
    paneles[i].classList.toggle('activa', si);
    if (si && foco) a.focus({ preventScroll: true });
    if (si && lista.scrollWidth > lista.clientWidth) lista.scrollTo({ left: a.offsetLeft - (lista.clientWidth - a.offsetWidth) / 2, behavior: quieto ? 'auto' : 'smooth' });
  });
  lista.setAttribute('role', 'tablist');
  lista.setAttribute('aria-labelledby', 'que-hace-t');
  lista.setAttribute('aria-orientation', 'vertical');
  enlaces.forEach((a, i) => {
    a.setAttribute('role', 'tab');
    a.setAttribute('aria-controls', paneles[i].id);
    paneles[i].setAttribute('role', 'tabpanel');
    paneles[i].setAttribute('aria-labelledby', a.id);
    a.addEventListener('click', (e) => { e.preventDefault(); elegir(i); });
    // Con el cursor quieto un momento basta; de paso hacia la pantalla no cambia nada.
    a.addEventListener('pointerenter', (e) => { if (e.pointerType === 'mouse') espera = window.setTimeout(() => elegir(i), 140); });
    a.addEventListener('pointerleave', () => clearTimeout(espera));
  });
  lista.addEventListener('keydown', (e) => {
    const i = enlaces.indexOf(document.activeElement as HTMLAnchorElement), n = enlaces.length;
    const a = { ArrowDown: i + 1, ArrowRight: i + 1, ArrowUp: i - 1, ArrowLeft: i - 1, Home: 0, End: n - 1, ' ': i }[e.key];
    if (a === undefined) return;
    e.preventDefault();
    elegir((a + n) % n, true);
  });
  caja.dataset.listas = '';
  elegir(Math.max(0, enlaces.findIndex((a) => a.hash === location.hash)));
}

/** Una petición recorre el diagrama: apenas llega a una pieza, sale hacia la siguiente. Primero la real, luego la demo. */
export function plano(): void {
  const p = $('[data-plano]')!, caja = $<HTMLButtonElement>('[data-nube]', p)!, rotulo = $('[data-rotulo]', caja)!;
  const boton = $<HTMLButtonElement>('[data-pausa]')!;
  const pasos = [...$('[data-pasos]')!.children], piezas = [...p.querySelectorAll<HTMLElement>('[data-hop]')];
  // [salto, paso que explica]. Cada salto puede tener varias piezas: las del dibujo ancho y las del angosto.
  const ABIERTO: [string, number?][] = [['entrada', 0], ['h0'], ['proxy', 0], ['h1'], ['puerta', 1], ['r1'], ['fuente'], ['lee'], ['r2', 2], ['r3'], ['r4', 3], ['r5'], ['registro', 4]];
  const CERRADO: [string, number?][] = [['entrada', 0], ['h0'], ['nube', 1], ['fuente'], ['lee', 2], ['', 3], ['', 4]];
  let abierto = false, vuelta = 0, visible = false, pausado = false, andando = false;

  const pintar = () => {
    p.classList.toggle('cerrado', !abierto);
    caja.setAttribute('aria-expanded', String(abierto));
    rotulo.textContent = abierto ? 'Cerrar' : 'Ver la infraestructura';
    piezas.forEach((x) => x.classList.remove('vivo'));
  };
  caja.disabled = rotulo.hidden = false;
  caja.addEventListener('click', () => { abierto = !abierto; vuelta++; pintar(); });
  pintar();
  if (quieto) return;   // el diagrama completo y los pasos ya se leen sin animación

  const correr = async () => {
    if (andando) return;
    andando = true;
    while (visible && !pausado) {
      const esta = vuelta;
      piezas.forEach((x) => x.classList.remove('vivo'));
      await espera(60);
      for (const [hop, paso] of abierto ? ABIERTO : CERRADO) {
        if (!visible || pausado || esta !== vuelta) break;
        piezas.forEach((x) => x.dataset.hop === hop && x.classList.add('vivo'));
        if (paso !== undefined) pasos.forEach((li, i) => li.classList.toggle('ahora', i === paso));
        await espera(paso === 4 ? 1400 : paso === undefined ? 380 : abierto ? 560 : 900);
      }
    }
    andando = false;
  };
  p.classList.add('anima');
  boton.hidden = false;
  boton.addEventListener('click', () => {
    pausado = !pausado;
    boton.textContent = pausado ? 'Seguir' : 'Pausar';
    void correr();
  });
  new IntersectionObserver((es) => { visible = es.at(-1)!.isIntersecting; void correr(); }, { threshold: 0.35 }).observe(p);
}

/**
 * El estilo visual está detrás del humo. Con el cursor encima se va revelando despacio, pieza por pieza, y al salir se queda como va;
 * con el clic se revela lo que falta. Sin humo se ve de una vez.
 */
export async function velo(crear = crearHumo): Promise<void> {
  const v = $('[data-velo]')!, cuadro = $('.cuadro', v)!, enlace = $('.guia a', v)!, boton = $<HTMLButtonElement>('button', v)!;
  const piezas = [...v.querySelectorAll<HTMLElement>('[data-desde]')];
  await alVer(v, '300px 0px');
  let pedido = false;
  const humo = crear(cuadro, {
    foco: [0.5, 0.42, 1.3], dura: 2.6,
    alAvanzar: (limpio) => {
      piezas.forEach((p) => p.classList.toggle('visto', limpio >= Number(p.dataset.desde)));
      if (limpio < 1 || boton.hidden) return;
      enlace.inert = false;
      if (document.activeElement === boton) enlace.focus({ preventScroll: true });
      boton.hidden = true;
      v.classList.remove('cubierto');
    },
  });
  if (!humo) return;
  v.classList.add('cubierto');
  enlace.inert = true;
  boton.hidden = false;
  const revelar = () => { pedido = true; humo.despejar(); };
  // En pantallas táctiles no hay cursor que pase por encima: ahí manda el toque.
  cuadro.addEventListener('pointerenter', (e) => { if (e.pointerType === 'mouse' && !pedido) humo.despejar(6); });
  cuadro.addEventListener('pointerleave', () => { if (!pedido) humo.detener(); });
  cuadro.addEventListener('click', revelar);
  boton.addEventListener('click', revelar);
}
