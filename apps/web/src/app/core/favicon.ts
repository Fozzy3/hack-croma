/**
 * Favicon animado: las tres barras del arco suben una tras otra hasta su tope, como un rubro que se llena, y una
 * marca lapislázuli avisa cuando llegan. En llamada, un punto late en la esquina. Chrome no anima favicons SVG, así
 * que se dibuja en un canvas y se cambia el enlace del ícono. Con «reducir movimiento» queda el cuadro final, quieto.
 * La misma lógica vive en apps/design-system/src/scripts/favicon.ts para la portada y las páginas legales.
 */
type Estado = 'normal' | 'llamada';

const TAM = 64;
const CICLO = 3200;
const BARRAS = [
  { x: 8, tope: 15, retraso: 0 },
  { x: 12, tope: 12, retraso: 260 },
  { x: 16, tope: 17, retraso: 520 },
];
const PISO = 21;

let estado: Estado = 'normal';
let reloj = 0;
let ultimo = '';

const suave = (t: number) => 1 - Math.pow(1 - Math.min(Math.max(t, 0), 1), 3);

function dibujar(ctx: CanvasRenderingContext2D, ms: number, quieto: boolean): void {
  ctx.clearRect(0, 0, TAM, TAM);
  ctx.fillStyle = '#0e0e0e';
  ctx.beginPath();
  ctx.roundRect(0, 0, TAM, TAM, 12);
  ctx.fill();

  ctx.save();
  ctx.translate(8, 8);
  ctx.scale(2, 2);
  ctx.lineCap = 'round';
  ctx.lineWidth = 1.9;
  ctx.strokeStyle = '#f5f5f2';
  ctx.beginPath();
  ctx.moveTo(4, 21);
  ctx.lineTo(4, 11);
  ctx.arc(12, 11, 8, Math.PI, 0);
  ctx.lineTo(20, 21);
  ctx.stroke();

  const t = ms % CICLO;
  // Al final del ciclo las barras bajan juntas, para volver a llenarse.
  const baja = quieto ? 0 : suave((t - (CICLO - 520)) / 520);
  for (const b of BARRAS) {
    const sube = quieto ? 1 : suave((t - b.retraso) / 900);
    const alto = (PISO - b.tope) * sube * (1 - baja);
    if (alto > 0.2) {
      ctx.beginPath();
      ctx.moveTo(b.x, PISO);
      ctx.lineTo(b.x, PISO - alto);
      ctx.stroke();
    }
    if (sube >= 0.98 && baja < 0.3) {
      ctx.fillStyle = '#8db4d9';
      ctx.beginPath();
      ctx.arc(b.x, b.tope - 1.6, 1.05, 0, Math.PI * 2);
      ctx.fill();
    }
  }
  ctx.restore();

  if (estado === 'llamada') {
    const pulso = quieto ? 1 : 0.75 + 0.25 * Math.sin((ms / 260) % (Math.PI * 2));
    ctx.fillStyle = '#8db4d9';
    ctx.beginPath();
    ctx.arc(TAM - 12, 12, 9 * pulso, 0, Math.PI * 2);
    ctx.fill();
    ctx.strokeStyle = '#0e0e0e';
    ctx.lineWidth = 2.5;
    ctx.stroke();
  }
}

function enlace(): HTMLLinkElement {
  let link = document.querySelector<HTMLLinkElement>('link[rel="icon"]');
  if (!link) {
    link = document.createElement('link');
    link.rel = 'icon';
    document.head.append(link);
  }
  return link;
}

export function iniciarFavicon(): void {
  if (reloj || typeof document === 'undefined') return;
  const lienzo = document.createElement('canvas');
  lienzo.width = lienzo.height = TAM;
  const ctx = lienzo.getContext('2d');
  if (!ctx || !('roundRect' in ctx)) return;
  const link = enlace();
  const quieto = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const t0 = performance.now();
  const paso = () => {
    dibujar(ctx, performance.now() - t0, quieto);
    const url = lienzo.toDataURL('image/png');
    if (url !== ultimo) {
      link.type = 'image/png';
      link.href = url;
      ultimo = url;
    }
  };
  paso();
  // setInterval y no requestAnimationFrame: el favicon se ve justo cuando la pestaña está en segundo plano.
  reloj = window.setInterval(paso, quieto ? 1000 : 90);
}

/** En llamada, el favicon lleva un punto que late para notarla desde otra pestaña. */
export function faviconEnLlamada(enLlamada: boolean): void {
  estado = enLlamada ? 'llamada' : 'normal';
}
