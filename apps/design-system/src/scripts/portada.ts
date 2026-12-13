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

/** Cada botón muestra su respuesta. En el mapa, además, centra la zona. */
export function casos(): void {
  document.querySelectorAll<HTMLElement>('[data-casos]').forEach((c) => {
    const opciones = $('.opciones', c)!, lista = $('.casos', c)!, mapa = $('.mapa', c);
    const botones = [...opciones.querySelectorAll('button')], respuestas = [...lista.children];
    const elegir = (n: number) => {
      botones.forEach((b, i) => b.setAttribute('aria-pressed', String(i === n)));
      respuestas.forEach((r, i) => r.classList.toggle('activa', i === n));
      mapa?.setAttribute('style', `--x: ${botones[n].dataset.x}; --y: ${botones[n].dataset.y}`);
    };
    opciones.hidden = false;
    lista.classList.add('lista-casos');
    lista.setAttribute('role', 'status');
    botones.forEach((b, i) => b.addEventListener('click', () => elegir(i)));
    elegir(0);
  });
}

const huella = async (texto: string) => [...new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(texto)))]
  .map((n) => n.toString(16).padStart(2, '0')).join('');

/** Cambia el valor de la factura y vuelve a calcular las huellas de verdad: desde ahí ya no coinciden con las guardadas. */
export function cadena(): void {
  const c = $('[data-cadena]')!, opciones = $('.opciones', c)!;
  if (!crypto.subtle) return;   // sin HTTPS no hay con qué calcular: queda la muestra quieta
  const botones = [...opciones.querySelectorAll('button')], bloques = [...c.querySelectorAll('li')], fallo = $('.veredicto', c)!;
  opciones.hidden = false;
  botones.forEach((b) => b.addEventListener('click', async () => {
    botones.forEach((x) => x.setAttribute('aria-pressed', String(x === b)));
    let antes = '', rotos = 0;
    for (const [i, li] of bloques.entries()) {
      const valor = i === 1 ? Number(b.dataset.valor) : Number(li.dataset.valor);
      antes = await huella(`${antes}|${li.dataset.nombre}|${valor}`);
      const rota = antes !== li.dataset.huella;
      rotos += Number(rota);
      li.classList.toggle('rota', rota);
      $('[data-monto]', li)!.textContent = `$${valor.toLocaleString('es-CO')}`;
      $('code', li)!.textContent = antes.slice(0, 12);
    }
    fallo.classList.toggle('mal', rotos > 0);
    fallo.classList.toggle('bien', !rotos);
    $('[data-titulo]', fallo)!.textContent = rotos ? 'Te vieron' : 'La cadena cuadra';
    $('[data-nota]', fallo)!.textContent = rotos ? `La huella de la factura ya no es la que se guardó, y tampoco la del pago.` : 'Cada registro guarda la huella del anterior.';
  }));
}

/** Una petición recorre el diagrama: apenas llega a una pieza, sale hacia la siguiente. Primero la real, luego la demo. */
export function plano(): void {
  if (quieto) return;   // el diagrama completo y los pasos ya se leen sin animación
  const p = $('[data-plano]')!, boton = $<HTMLButtonElement>('[data-pausa]')!;
  const pasos = [...$('[data-pasos]')!.children], piezas = [...p.querySelectorAll<HTMLElement>('[data-hop]')];
  const rutas = ['r', 'd'].map((v) => ['entrada', 'h0', 'proxy', 'h1', 'puerta', `${v}1`, `${v}2`, `${v}3`, `${v}4`, 'registro']
    .map((hop) => piezas.find((x) => x.dataset.hop === hop)!));
  let visible = false, pausado = false, andando = false, vez = 0;
  const correr = async () => {
    if (andando) return;
    andando = true;
    for (; visible && !pausado; vez++) {
      piezas.forEach((x) => x.classList.remove('vivo'));
      await espera(60);
      for (const pieza of rutas[vez % 2]) {
        if (!visible || pausado) break;
        pieza.classList.add('vivo');
        const paso = pieza.dataset.paso;
        if (paso) pasos.forEach((li, i) => li.classList.toggle('ahora', i === Number(paso)));
        await espera(paso === '4' ? 1400 : paso ? 560 : 380);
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
