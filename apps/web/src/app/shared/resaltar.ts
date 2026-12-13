/** Las pantallas cargan solas y tarde: se busca el elemento unos segundos antes de rendirse. */
export async function esperarElemento(selector: string, vigente: () => boolean, intentos = 25): Promise<HTMLElement | null> {
  for (let i = 0; i < intentos && vigente(); i++) {
    const el = document.querySelector<HTMLElement>(selector);
    if (el && el.getClientRects().length) return el;
    await new Promise((listo) => setTimeout(listo, 200));
  }
  return null;
}

export const quieto = (): boolean => matchMedia('(prefers-reduced-motion: reduce)').matches;

/** Si no se ve completo, lo lleva al centro de la pantalla, sin animar si la persona pidió menos movimiento. */
export function mostrar(el: HTMLElement): void {
  const r = el.getBoundingClientRect();
  if (r.top >= 0 && r.bottom <= innerHeight) return;
  el.scrollIntoView({ behavior: quieto() ? 'auto' : 'smooth', block: 'center', inline: 'nearest' });
}
