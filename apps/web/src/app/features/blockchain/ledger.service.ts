import { Injectable, inject } from '@angular/core';

import { Api } from '../../core/api';

/** Un bloque tal cual lo devuelve el back. */
export interface Block {
  id: number;
  content: string;
  createdAt: string;
  prevHash: string;
  hash: string;
}

export interface Verification {
  valid: boolean;
  blocks: number;
  brokenAt: number | null;
}

/** Un sello de tiempo RFC 3161 de la cabeza de la cadena, verificado al leerlo. */
export interface Sello {
  id: number;
  bloqueId: number | null;
  hashCadena: string;
  huellaEstado: string;
  mensaje: string;
  hashSellado: string;
  tsaUrl: string;
  serial: string;
  selladoEn: string;
  creadoEn: string;
  verificacion: {
    estado: 'verificado' | 'sin_verificar_firma' | 'invalido';
    hashCoincide: boolean;
    firmaValida: boolean | null;
    cadenaConfiable: boolean | null;
    firmante: string | null;
    detalle: string;
  };
}

@Injectable({ providedIn: 'root' })
export class Ledger {
  private readonly api = inject(Api);

  chain(): Promise<Block[]> {
    return this.api.get<Block[]>('/ledger');
  }

  verify(): Promise<Verification> {
    return this.api.get<Verification>('/ledger/verify');
  }

  sellos(): Promise<Sello[]> {
    return this.api.get<Sello[]>('/cadena/sellos');
  }

  sellar(): Promise<Sello> {
    return this.api.post<Sello>('/cadena/sellos', {});
  }
}
