/** Los números de un paginador; `null` es el corte. Con más de siete páginas siempre ocupa siete lugares. */
export function paginasVisibles(actual: number, total: number): (number | null)[] {
  const tramo = (desde: number, hasta: number) => Array.from({ length: hasta - desde + 1 }, (_, i) => desde + i);
  if (total <= 7) {
    return tramo(1, total);
  }
  if (actual <= 4) {
    return [...tramo(1, 5), null, total];
  }
  if (actual >= total - 3) {
    return [1, null, ...tramo(total - 4, total)];
  }
  return [1, null, actual - 1, actual, actual + 1, null, total];
}

/** Las filas de una página. Si la lista se acortó y la página ya no existe, da la última. */
export function cortar<T>(lista: T[], pedida: number, porPagina: number) {
  const paginas = Math.max(1, Math.ceil(lista.length / porPagina));
  const pagina = Math.min(Math.max(1, pedida), paginas);
  const inicio = (pagina - 1) * porPagina;
  const filas = lista.slice(inicio, inicio + porPagina);
  return { pagina, paginas, desde: filas.length ? inicio + 1 : 0, hasta: inicio + filas.length, filas };
}
