/** FIORINO · Cambio de tema Notte / Carta, persistido en localStorage */
export function tema() {
  document.querySelectorAll<HTMLButtonElement>('[data-cambia-tema]').forEach((b) => {
    const aggiorna = () => {
      const notte = document.documentElement.dataset.tema === 'notte';
      b.textContent = notte ? 'Carta' : 'Notte';
      b.setAttribute('aria-label', notte ? 'Cambiar a tema claro' : 'Cambiar a tema oscuro');
    };
    aggiorna();
    b.addEventListener('click', () => {
      const prossimo = document.documentElement.dataset.tema === 'notte' ? 'carta' : 'notte';
      const applica = () => { document.documentElement.dataset.tema = prossimo; localStorage.setItem('fiorino-tema', prossimo); aggiorna(); };
      // Transición nativa de vista para el cambio de tema, si existe
      if ('startViewTransition' in document && !window.matchMedia('(prefers-reduced-motion: reduce)').matches) (document as any).startViewTransition(applica);
      else applica();
    });
  });
}
