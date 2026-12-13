import { Injectable, inject, signal } from '@angular/core';
import * as L from 'leaflet';

import { Api } from '../../core/api';
import { Conteo, aproximar, esUno, verConteo } from '../../core/conteo';

/** Lo que devuelve GET /veeduria/alertas. Sin datos de quien reporta: ni ID, ni teléfono, ni HMAC. */
export interface AlertaCiudadana {
  id: number;
  tipo: string;
  tipoNombre: string;
  municipio: string;
  departamento: string;
  lat: number | null;
  lon: number | null;
  /** Con k-anonimato: de 1 a 4 llega «<5». */
  reportes: Conteo;
  vecinos: Conteo;
  contratos: number;
  valor: number;
  principales: { fuente: 'plataforma' | 'secop'; id: string; objeto: string; proveedor: string; valor: number }[];
  muestras: string[];
  estado: string;
  abiertaEn: string;
  ultimoEn: string;
  verificado: false;
}

/** Lo que devuelve GET /veeduria/municipios: cuántos reportes por municipio, para el mapa. */
export interface MunicipioReportado {
  municipio: string;
  departamento: string;
  lat: number | null;
  lon: number | null;
  /** Con k-anonimato: de 1 a 4 llega «<5». */
  reportes: Conteo;
  vecinos: Conteo;
  tipos: Record<string, Conteo>;
  ultimo: string;
  verificado: false;
}

export const SIN_VERIFICAR = 'Reporte ciudadano, sin verificar';
const COLOR = '#c9a0ff';
const NUMERO = new Intl.NumberFormat('es-CO');
const TIPOS: Record<string, string> = {
  no_llego: 'No llegó', incompleto: 'Llegó incompleto', mala_calidad: 'Mala calidad', cobro_indebido: 'Cobro indebido', otro: 'Otro',
};

/** Reportes de la veeduría ciudadana. Si el módulo está apagado (404), queda vacío sin romper la página. */
@Injectable({ providedIn: 'root' })
export class Veeduria {
  private readonly api = inject(Api);

  readonly alertas = signal<AlertaCiudadana[]>([]);
  readonly municipios = signal<MunicipioReportado[]>([]);

  async cargarAlertas(): Promise<void> {
    this.alertas.set(await this.api.get<AlertaCiudadana[]>('/veeduria/alertas'));
  }

  async cargarMunicipios(): Promise<void> {
    this.municipios.set(await this.api.get<MunicipioReportado[]>('/veeduria/municipios'));
  }
}

/**
 * Capa del geovisor: un rombo morado por municipio con reportes ciudadanos, más grande con más reportes.
 * Va aparte de los círculos de contratos y con su propia leyenda, para que nadie la confunda con dinero.
 * Devuelve la capa para poder quitarla; si la API no responde o el mapa ya se cerró, no pinta nada.
 */
export async function capaReportesCiudadanos(mapa: L.Map, veeduria: Veeduria, abierto: () => boolean): Promise<L.LayerGroup | undefined> {
  try {
    await veeduria.cargarMunicipios();
  } catch {
    return undefined;
  }
  const lugares = veeduria.municipios().filter((m) => m.lat !== null && m.lon !== null);
  if (!lugares.length || !abierto()) {
    return undefined;
  }
  const capa = L.layerGroup();
  const tope = Math.max(1, ...lugares.map((m) => aproximar(m.reportes)));
  for (const m of lugares) {
    const lado = Math.round(14 + 22 * Math.sqrt(aproximar(m.reportes) / tope));
    const icono = L.divIcon({
      className: '',
      iconSize: [lado, lado],
      html: `<span style="display:grid;place-items:center;width:${lado}px;height:${lado}px;transform:rotate(45deg);`
        + `background:${COLOR}cc;border:2px dashed #fff;color:#0e0e0e;font:600 11px/1 sans-serif">`
        + `<span style="transform:rotate(-45deg)">${verConteo(m.reportes).replace('<', '&lt;')}</span></span>`,
    });
    L.marker([m.lat!, m.lon!], { icon: icono, keyboard: false, title: `${SIN_VERIFICAR}: ${m.municipio}` })
      .bindTooltip(() => ficha(m), { direction: 'top' })
      .addTo(capa);
  }
  capa.addTo(mapa);
  const leyenda = new L.Control({ position: 'bottomright' });
  leyenda.onAdd = () => {
    const caja = L.DomUtil.create('div');
    caja.style.cssText = 'background:#14171aee;color:#fff;padding:.4rem .6rem;border:1px solid #2b3137;font-size:12px;max-width:16rem';
    const ocultos = lugares.some((m) => typeof m.reportes !== 'number');
    caja.textContent = `◆ ${SIN_VERIFICAR}: ${ocultos ? 'al menos ' : ''}${NUMERO.format(lugares.reduce((s, m) => s + aproximar(m.reportes), 0))} en `
      + `${lugares.length} ${lugares.length === 1 ? 'municipio' : 'municipios'}. Abre una revisión, no es una acusación.`;
    return caja;
  };
  leyenda.addTo(mapa);
  return capa;
}

/** Con textContent: el texto viene de ciudadanos y nunca se interpreta como HTML. */
function ficha(m: MunicipioReportado): HTMLElement {
  const caja = document.createElement('div');
  const tipos = Object.entries(m.tipos).map(([t, n]) => `${TIPOS[t] ?? t}: ${verConteo(n)}`).join(' · ');
  for (const [etiqueta, texto] of [
    ['strong', `${m.municipio}, ${m.departamento}`],
    ['span', `${SIN_VERIFICAR}`],
    ['span', `${verConteo(m.reportes)} ${esUno(m.reportes) ? 'reporte' : 'reportes'} de ${verConteo(m.vecinos)} ${esUno(m.vecinos) ? 'persona' : 'personas'}`],
    ['span', 'Menos de 5 se muestra como «<5» para no señalar a nadie.'],
    ['span', tipos],
  ]) {
    const linea = document.createElement(etiqueta);
    linea.textContent = texto;
    linea.style.display = 'block';
    caja.append(linea);
  }
  return caja;
}
