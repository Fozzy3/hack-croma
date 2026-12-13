/**
 * El hogar se identifica con HMAC-SHA256(sal compartida, cédula normalizada) en hex, y se calcula
 * AQUÍ, en el navegador: la cédula nunca sale del equipo de quien entrega. Igual que
 * `Seudonimo.java` del back. La sal la escribe la persona que opera; no va en el bundle ni se guarda.
 *
 * Ojo: es seudonimización, no anonimización (ver docs/beneficiarios.md).
 */

/** Solo dígitos y sin ceros a la izquierda: «CC 1.020.304.050» y «1020304050» dan lo mismo. `null` si no parece una cédula. */
export function normalizar(cedula: string): string | null {
  const digitos = cedula.replace(/[^0-9]/g, '').replace(/^0+(?=.)/, '');
  return digitos.length >= 3 && digitos.length <= 15 ? digitos : null;
}

/** Necesita un contexto seguro (https o localhost): fuera de él `crypto.subtle` no existe. */
export async function seudonimo(sal: string, cedula: string): Promise<string> {
  const numero = normalizar(cedula);
  if (!numero) {
    throw new Error('la cédula no tiene un número válido');
  }
  if (!sal) {
    throw new Error('falta la sal compartida');
  }
  if (!globalThis.crypto?.subtle) {
    throw new Error('este navegador no puede calcular el seudónimo aquí (hace falta https)');
  }
  const texto = new TextEncoder();
  const llave = await crypto.subtle.importKey('raw', texto.encode(sal), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
  const firma = new Uint8Array(await crypto.subtle.sign('HMAC', llave, texto.encode(numero)));
  return Array.from(firma, (b) => b.toString(16).padStart(2, '0')).join('');
}
