/** Lado máximo y tope de la API (Foto.java): 700 KB antes del base64. */
export const LADO = 1600;
export const MAXIMO = 700_000;

/** Cuántos bytes trae un data URL en base64. */
export function bytesDe(dataUrl: string): number {
  const b64 = dataUrl.slice(dataUrl.indexOf(',') + 1);
  return Math.floor((b64.length * 3) / 4) - (b64.endsWith('==') ? 2 : b64.endsWith('=') ? 1 : 0);
}

/** Medidas para que el lado mayor no pase de `lado`. */
export function medidas(ancho: number, alto: number, lado = LADO): [number, number] {
  const escala = Math.min(1, lado / Math.max(ancho, alto));
  return [Math.max(1, Math.round(ancho * escala)), Math.max(1, Math.round(alto * escala))];
}

/**
 * Achica la foto en el celular y la vuelve JPEG con un canvas: así pesa poco por datos móviles y, de paso, ya no
 * lleva EXIF. La API igual la re-codifica: esto es comodidad, no la garantía.
 */
export async function achicarFoto(archivo: File): Promise<string> {
  const imagen = await createImageBitmap(archivo);
  for (const [lado, calidad] of [[LADO, 0.85], [1200, 0.75], [900, 0.7]] as const) {
    const [ancho, alto] = medidas(imagen.width, imagen.height, lado);
    const lienzo = document.createElement('canvas');
    lienzo.width = ancho;
    lienzo.height = alto;
    lienzo.getContext('2d')!.drawImage(imagen, 0, 0, ancho, alto);
    const dataUrl = lienzo.toDataURL('image/jpeg', calidad);
    if (bytesDe(dataUrl) <= MAXIMO) {
      imagen.close();
      return dataUrl;
    }
  }
  imagen.close();
  throw new Error('la foto sigue pesando mucho');
}
