/**
 * Sfumato del resto de la página, con mucha menos fuerza que el del hero.
 *  - [data-sfuma]   → el bloque emerge de un desenfoque leve al entrar en pantalla (CSS)
 *  - .arco img      → la pintura se reconstruye desde humo: turbulencia que se asienta y desenfoque que se aclara
 * Nada corre con movimiento reducido.
 */
const NS = 'http://www.w3.org/2000/svg';

export function avviaSfumatoPagina(radice: ParentNode = document): void {
  if (matchMedia('(prefers-reduced-motion: reduce)').matches) return;
  document.documentElement.classList.add('sfuma-pronto');

  const svg = document.createElementNS(NS, 'svg');
  svg.setAttribute('aria-hidden', 'true');
  svg.setAttribute('width', '0');
  svg.setAttribute('height', '0');
  svg.style.position = 'absolute';
  document.body.append(svg);

  const immagini = [...radice.querySelectorAll<HTMLImageElement>('main .arco img')].filter((img) => !img.closest('.eroe'));

  const ricostruisci = (img: HTMLImageElement, n: number) => {
    const id = `sfuma-${n}`;
    const filtro = document.createElementNS(NS, 'filter');
    filtro.id = id;
    filtro.setAttribute('x', '-10%');
    filtro.setAttribute('y', '-10%');
    filtro.setAttribute('width', '120%');
    filtro.setAttribute('height', '120%');
    const turb = document.createElementNS(NS, 'feTurbulence');
    turb.setAttribute('type', 'fractalNoise');
    turb.setAttribute('numOctaves', '3');
    turb.setAttribute('seed', String(n * 7 + 3));
    const disp = document.createElementNS(NS, 'feDisplacementMap');
    disp.setAttribute('in', 'SourceGraphic');
    disp.setAttribute('xChannelSelector', 'R');
    disp.setAttribute('yChannelSelector', 'G');
    filtro.append(turb, disp);
    svg.append(filtro);

    const durata = 1900;
    const t0 = performance.now();
    const passo = (t: number) => {
      const x = Math.min((t - t0) / durata, 1);
      const resta = 1 - x * x * (3 - 2 * x);
      turb.setAttribute('baseFrequency', String(0.008 + 0.004 * Math.sin(t / 900)));
      disp.setAttribute('scale', (28 * resta).toFixed(2));
      img.style.filter = `url(#${id}) blur(${(7 * resta).toFixed(2)}px) grayscale(${resta.toFixed(3)})`;
      img.style.opacity = String(Math.min(1, x * 1.6));
      if (x < 1) requestAnimationFrame(passo);
      else { img.style.filter = ''; img.style.opacity = ''; filtro.remove(); img.classList.add('sfumata'); }
    };
    requestAnimationFrame(passo);
  };

  const io = new IntersectionObserver((voci) => voci.forEach((v) => {
    if (!v.isIntersecting) return;
    io.unobserve(v.target);
    if (v.target instanceof HTMLImageElement) {
      const img = v.target;
      const n = immagini.indexOf(img);
      if (img.complete) ricostruisci(img, n);
      else img.addEventListener('load', () => ricostruisci(img, n), { once: true });
    } else v.target.classList.add('dentro');
  }), { rootMargin: '0px 0px -12% 0px' });

  immagini.forEach((img) => io.observe(img));
  radice.querySelectorAll('[data-sfuma]').forEach((el) => io.observe(el));
}
