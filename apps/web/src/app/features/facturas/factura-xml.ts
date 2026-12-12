/** Lo que trae una factura electrónica de la DIAN (UBL 2.1). Lo que falte queda vacío y se llena a mano. */
export interface FacturaLeida {
  nit: string;
  numero: string;
  cufe: string;
  fecha: string;
  cantidad: string;
  precioUnitario: string;
}

/** Acepta la factura sola o dentro de su contenedor (AttachedDocument). Null si no es una factura. */
export function leerFactura(texto: string): FacturaLeida | null {
  const raiz = new DOMParser().parseFromString(texto, 'application/xml').documentElement;
  if (raiz.localName === 'AttachedDocument') {
    const interna = [...raiz.getElementsByTagNameNS('*', 'Description')].find((d) => d.textContent?.includes('<Invoice'));
    return interna?.textContent ? leerFactura(interna.textContent.trim()) : null;
  }
  if (raiz.localName !== 'Invoice') {
    return null;
  }
  const propio = (nombre: string) => [...raiz.children].find((e) => e.localName === nombre)?.textContent?.trim() ?? '';
  const dentro = (padre: string, nombre: string) =>
    raiz.getElementsByTagNameNS('*', padre)[0]?.getElementsByTagNameNS('*', nombre)[0]?.textContent?.trim() ?? '';

  // Con varias líneas no hay una sola cantidad ni un solo precio: los escribe la persona.
  const unaLinea = raiz.getElementsByTagNameNS('*', 'InvoiceLine').length === 1;
  const cantidad = unaLinea ? Number(dentro('InvoiceLine', 'InvoicedQuantity')) : 0;
  const precio = Number(dentro('LegalMonetaryTotal', 'PayableAmount')) / cantidad;
  const entero = (n: number) => (Number.isSafeInteger(n) && n > 0 ? String(n) : '');
  return {
    nit: dentro('AccountingSupplierParty', 'CompanyID'),
    numero: propio('ID'),
    cufe: propio('UUID'),
    fecha: propio('IssueDate'),
    cantidad: entero(cantidad),
    precioUnitario: entero(precio),
  };
}
