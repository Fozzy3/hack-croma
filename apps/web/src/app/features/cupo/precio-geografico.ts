import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';

import { Api, apiError } from '../../core/api';
import { campos } from '../../core/formulario';
import { aPesos, pesos } from '../../core/pesos';

/** Respuesta de GET /precios/ajustado. Sin `fuente` no hubo precio base. */
export interface PrecioAjustado {
  item: string;
  unidad: string;
  factor: {
    municipio: string; departamento: string; factor: number; hub: string; kmHub: number;
    capital: string; kmCapital: number; accesoDificil: boolean; tramo: string; razon: string;
  };
  fuente: string | null;
  aviso?: string;
  itemReferencia?: string;
  base?: number;
  ajustada?: number;
  umbral?: number;
  umbralPlano?: number;
  precio?: number;
  desviacionPct?: number;
  sobreprecio?: boolean;
  sobreprecioPlano?: boolean;
}

const FACTOR = new Intl.NumberFormat('es-CO', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

/**
 * El mismo ítem al mismo precio en dos municipios: la banda de sobreprecio se ajusta por la geografía
 * (distancia al centro logístico y a la capital, y acceso difícil). La regla de asignación usa esta misma banda.
 */
@Component({
  selector: 'app-precio-geografico',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <form class="campos" (submit)="comparar($event)">
      <div class="par igual">
        <label>Ítem <input name="item" required value="Tanque de agua 1000 litros" autocomplete="off"></label>
        <label>Unidad <input name="unidad" required value="unidad" autocomplete="off"></label>
      </div>
      <div class="par igual">
        <label>Precio cotizado <input name="precio" required inputmode="numeric" value="1.600.000" autocomplete="off"></label>
        <label>Precio base <small class="muted">(si la Tienda Virtual no lo tiene)</small>
          <input name="base" inputmode="numeric" value="1.000.000" autocomplete="off"></label>
      </div>
      <div class="par igual">
        <label>Municipio A <input name="a" required value="Cali, Valle del Cauca" autocomplete="off"></label>
        <label>Municipio B <input name="b" required value="Bojayá, Chocó" autocomplete="off"></label>
      </div>
      <button type="submit" [disabled]="cargando()">{{ cargando() ? 'Comparando…' : 'Comparar' }}</button>
    </form>
    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }
    @if (resultados().length) {
      <div class="lado">
        @for (r of resultados(); track $index) {
          <article [class.malo]="r.sobreprecio" [class.bueno]="r.sobreprecio === false">
            <h3>{{ r.factor.municipio }} <small class="muted">{{ r.factor.departamento }}</small></h3>
            <p class="factor">×{{ fmt(r.factor.factor) }} <small class="muted">{{ r.factor.tramo }}</small></p>
            <p class="small">{{ r.factor.razon }}.</p>
            @if (r.fuente) {
              <dl>
                <div><dt>Precio base</dt><dd>{{ pesos(r.base!) }} <small class="muted">{{ r.fuente }}</small></dd></div>
                <div><dt>Banda ajustada</dt><dd>{{ pesos(r.ajustada!) }} · umbral {{ pesos(r.umbral!) }}</dd></div>
                <div><dt>Desviación</dt><dd>{{ r.desviacionPct! > 0 ? '+' : '' }}{{ r.desviacionPct }} % sobre la banda ajustada</dd></div>
              </dl>
              <p class="veredicto">{{ r.sobreprecio ? 'Sobreprecio: va a revisión' : 'Dentro de la banda: pasa' }}</p>
              @if (r.sobreprecioPlano && !r.sobreprecio) {
                <p class="muted small">Con la banda plana (umbral {{ pesos(r.umbralPlano!) }}) este proveedor quedaba marcado.</p>
              }
            } @else {
              <p class="muted small">{{ r.aviso }}</p>
            }
          </article>
        }
      </div>
    }
  `,
  styles: `
    :host { display: block; }
    .lado { display: grid; grid-template-columns: repeat(auto-fit, minmax(13rem, 1fr)); gap: .75rem; margin-top: .75rem; }
    article { border: 1px solid var(--line); border-radius: var(--r-card); padding: .75rem; }
    article.malo { border-color: var(--error); }
    article.bueno { border-color: var(--ok); }
    h3 { margin: 0; font-size: .9375rem; font-weight: 500; }
    .factor { font: 600 1.5rem/1.2 var(--mono); margin: .25rem 0; }
    dl { display: grid; gap: .35rem; margin: .5rem 0; }
    dt { font: 500 .6875rem/1.4 var(--mono); text-transform: uppercase; letter-spacing: .06em; color: var(--muted); }
    dd { margin: 0; overflow-wrap: anywhere; }
    .veredicto { font-weight: 600; margin: .25rem 0; }
    .malo .veredicto { color: var(--error); }
    .bueno .veredicto { color: var(--ok); }
  `,
})
export class PrecioGeografico {
  private readonly api = inject(Api);
  readonly pesos = pesos;
  readonly resultados = signal<PrecioAjustado[]>([]);
  readonly cargando = signal(false);
  readonly error = signal('');

  fmt(factor: number): string {
    return FACTOR.format(factor);
  }

  async comparar(evento: SubmitEvent): Promise<void> {
    evento.preventDefault();
    const d = campos(evento);
    const precio = aPesos(d['precio'] ?? '');
    const base = d['base']?.trim() ? aPesos(d['base']) : undefined;
    if (!precio || base === null) {
      this.error.set('El precio y la base van en pesos enteros, por ejemplo 1.600.000.');
      return;
    }
    this.error.set('');
    this.cargando.set(true);
    try {
      const params = (municipio: string) => ({
        item: d['item'], unidad: d['unidad'], municipio, precio, ...(base ? { base } : {}),
      });
      this.resultados.set(await Promise.all([d['a'], d['b']].map((m) =>
        this.api.get<PrecioAjustado>('/precios/ajustado', params(m)))));
    } catch (e) {
      this.resultados.set([]);
      this.error.set(apiError(e));
    } finally {
      this.cargando.set(false);
    }
  }
}
