/** FIORINO · Cambio de tema Notte / Carta, persistido en localStorage */
export function tema() {
  document.querySelectorAll<HTMLButtonElement>('[data-cambia-tema]').forEach((b) => {
    const aggiorna = () => {
      const carta = document.documentElement.dataset.tema === 'carta';
      b.textContent = carta ? 'Notte' : 'Carta';
      b.setAttribute('aria-label', carta ? 'Cambiar a tema oscuro' : 'Cambiar a tema claro');
    };
    aggiorna();
    b.addEventListener('click', () => {
      const prossimo = document.documentElement.dataset.tema === 'carta' ? 'notte' : 'carta';
      const applica = () => { document.documentElement.dataset.tema = prossimo; localStorage.setItem('fiorino-tema', prossimo); aggiorna(); };
      // Transición nativa de vista para el cambio de tema, si existe
      if ('startViewTransition' in document && !window.matchMedia('(prefers-reduced-motion: reduce)').matches) (document as any).startViewTransition(applica);
      else applica();
    });
  });
}
