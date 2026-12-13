/** Lo que devuelve GET /entregas/qr/{asignacionId} (pide X-Rol): lleva el token, no se publica. */
export interface EnlacesQr {
  asignacionId: number;
  web: string;
  telegram: string | null;
}

/** Lo que un SVG limpio de QR (rectángulos y un trazo) no trae: scripts, manejadores `on…` (con espacios antes del =), enlaces y objetos embebidos. */
const PELIGROSO = /<\s*(?:script|foreignObject|iframe|object|embed|use|image|a)\b|\bon\w+\s*=|href\s*=|javascript:|data:text\/html/i;

function escapar(texto: string): string {
  return texto.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
}

/**
 * La hoja para pegar en la orden de entrega o en la cartelera de la junta: el QR y cómo responder. No dice el
 * proveedor ni el valor: solo qué se debía entregar y dónde. El SVG lo dibuja la API; si no parece un SVG limpio, no
 * se incrusta.
 */
export function hojaQr(svg: string, enlaces: EnlacesQr, que: string): string {
  const limpio = svg.trimStart().startsWith('<svg') && !PELIGROSO.test(svg) ? svg : '';
  return `<!doctype html><html lang="es"><head><meta charset="utf-8"><title>¿Llegó la ayuda?</title>
<style>body{font:16px/1.5 system-ui,sans-serif;max-width:40rem;margin:2rem auto;padding:0 1rem;color:#111}
h1{font-size:1.8rem;margin:0 0 .5rem}svg{width:16rem;height:16rem;display:block;margin:1rem 0}
.pie{font-size:.85rem;color:#444}</style></head><body>
<h1>¿Llegó la ayuda?</h1>
<p><strong>${escapar(que)}</strong></p>
<p>Escanea el código con la cámara del celular y cuéntanos si llegó, si no llegó o si llegó incompleto.
No pedimos nombre, teléfono ni cédula.</p>
${limpio}
<p class="pie">O abre: ${escapar(enlaces.web)}</p>
${enlaces.telegram ? `<p class="pie">Por Telegram: ${escapar(enlaces.telegram)}</p>` : ''}
<p class="pie">Si varias personas dicen que no llegó, un supervisor lo mira antes de que se le pague al proveedor.
La foto que mandes se guarda sin ubicación GPS ni datos del celular.</p>
</body></html>`;
}
