/** Nombre, departamento, latitud y longitud. Sale de DIVIPOLA (datos.gov.co, gdxc-w37w). */
export type Municipio = [nombre: string, departamento: string, lat: number, lon: number];

export async function cargarMunicipios(): Promise<Municipio[]> {
  const respuesta = await fetch('municipios.json');
  if (!respuesta.ok) {
    throw new Error('no se pudo leer la lista de municipios');
  }
  return respuesta.json();
}

const limpiar = (texto: string): string =>
  texto.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().replace(/[^a-z]+/g, ' ').trim();

const departamentoDe = (texto: string): string => (limpiar(texto).includes('bogota') ? 'bogota' : limpiar(texto));

/** Busca por nombre y departamento. Sin una sola coincidencia devuelve undefined: mejor sin punto que en otro lugar. */
export function ubicador(municipios: Municipio[]): (municipio: string | null, departamento?: string | null) => Municipio | undefined {
  const indice = municipios.map((m) => ({ m, nombre: limpiar(m[0]), departamento: departamentoDe(m[1]) }));
  return (municipio, departamento) => {
    const [parte, resto] = (municipio ?? '').split(',');
    const nombre = limpiar(parte);
    const donde = departamentoDe(departamento || resto || '');
    if (!nombre) {
      return undefined;
    }
    const candidatos = donde ? indice.filter((i) => i.departamento === donde) : indice;
    const iguales = candidatos.filter((i) => i.nombre === nombre);
    // SECOP dice «Cúcuta» o «Cartagena»; DIVIPOLA, el nombre completo.
    const hallados = iguales.length || !donde ? iguales : candidatos.filter((i) => ` ${i.nombre} `.includes(` ${nombre} `));
    return hallados.length === 1 ? hallados[0].m : undefined;
  };
}
