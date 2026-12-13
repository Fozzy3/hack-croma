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

export function apertura(crear = crearHumo): void {
  const caja = $('[data-humo="apertura"]')!;
  const img = $<HTMLImageElement>('img', caja)!;
  const asoma = img.getAnimations()[0];
  // Si la obra ya se ve, el humo solo llega a los bordes: no se tapa lo que ya se mostró.
  const tarde = img.complete && Number(asoma?.currentTime ?? 9999) > 500;
  const movil = innerWidth <= 900;
  const humo = crear(caja, { foco: movil ? [0.5, 0.36, 0.42] : [0.47, 0.34, 0.44], dura: 1.9, despejado: tarde });
  if (humo) img.decode().catch(() => {}).then(() => humo.despejar());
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
  new IntersectionObserver((es) => b.classList.toggle('arriba', es.at(-1)!.intersectionRatio > 0.96), { threshold: [0.9, 0.96, 1] }).observe($('.apertura')!);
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
  const elegir = (n: number, foco = false) => enlaces.forEach((a, i) => {
    const si = i === n;
    a.setAttribute('aria-selected', String(si));
    a.tabIndex = si ? 0 : -1;
    paneles[i].classList.toggle('activa', si);
    if (si && foco) a.focus({ preventScroll: true });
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

interface Caso { tope: number; pide: number; mal: boolean; titulo: string; nota: string }
export function cupo(): void {
  const c = $('[data-cupo]')!;
  const casos: Caso[] = JSON.parse(c.dataset.cupo!);
  const opciones = $('.opciones', c)!;
  const botones = [...opciones.querySelectorAll('button')];
  opciones.hidden = false;
  botones.forEach((b, i) => b.addEventListener('click', () => {
    const caso = casos[i];
    botones.forEach((x) => x.setAttribute('aria-pressed', String(x === b)));
    c.classList.toggle('malo', caso.mal);
    c.classList.toggle('pide', caso.pide > 0);
    c.style.setProperty('--tope', String(caso.tope));
    $('[data-tope]', c)!.textContent = `$${caso.tope} M`;
    $('[data-titulo]', c)!.textContent = caso.titulo;
    $('[data-nota]', c)!.textContent = caso.nota;
  }));
}

/** El diagrama se recorre una vez, al verse. Quieto se entiende igual. */
export function plano(): void {
  const p = $('[data-plano]')!;
  if (innerWidth <= 760) $<HTMLDetailsElement>('[data-ficha]')!.open = false;
  if (!quieto) alVer(p, '0px 0px -40% 0px').then(() => p.classList.add('corre'));
}
