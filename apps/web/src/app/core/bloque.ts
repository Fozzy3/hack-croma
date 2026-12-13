/** Los de core/pesos. Llegan de afuera para que la prueba corra en node sin compilar. */
interface Formatos {
  pesos: (valor: number) => string;
  porcentaje: (pb: number) => string;
}

/** Un bloque de la cadena en palabras. Lo sellado no cambia: el contenido exacto y las huellas van en el detalle del bloque. */
export function leerBloque(contenido: string, f: Formatos): { titulo: string; detalle: string; rol: string } {
  const [primera, ...partes] = contenido.split(' | ');
  const rol = partes.find((p) => p.startsWith('rol '))?.slice(4) ?? '';
  return {
    titulo: primera.charAt(0).toUpperCase() + primera.slice(1),
    detalle: partes.filter((p) => !p.startsWith('rol ') && !p.startsWith('estado ')).map((p) => legible(p, f)).join(' · '),
    rol,
  };
}

function legible(parte: string, f: Formatos): string {
  const texto = /^[a-z]+(_[a-z]+)+$/.test(parte) ? parte.replace(/_/g, ' ') : parte.replace(/^asignacion #/, 'asignación #').replace(' -> ', ' → ');
  if (texto.startsWith('puntos ')) {
    return texto.replace('puntos', 'porcentaje').replace(/\d+/g, (n) => f.porcentaje(Number(n)));
  }
  return /^(valor|total|máximo)( tardío)? \d/.test(texto) ? texto.replace(/\d+/g, (n) => f.pesos(Number(n))) : texto;
}

/** Los movimientos de un contrato: los que lo nombran a él o a una de sus facturas. */
export function esDelContrato(contenido: string, contrato: number, facturas: number[]): boolean {
  const nombra = (que: string, id: number) => new RegExp(`${que} #${id}\\b`, 'i').test(contenido);
  return nombra('asignaci[oó]n', contrato) || facturas.some((id) => nombra('factura', id));
}
