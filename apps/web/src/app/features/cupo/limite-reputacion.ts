import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Api } from '../../core/api';
import { Gasto } from '../../core/gasto';
import { pesos } from '../../core/pesos';
import { Reputacion } from '../proveedores/reputacion';

/**
 * Al elegir el proveedor en el formulario de asignación, muestra si la comunidad le bajó el cupo máximo
 * (regla P3) y si el contrato que se está escribiendo cabe. Sin recorte no muestra nada.
 */
@Component({
  selector: 'app-limite-reputacion',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (datos(); as r) {
      @if (r.maximo !== null) {
        <p class="notice" [class.bad]="excede()" role="status">
          <strong>Reputación {{ r.puntaje }}/100.</strong>
          @if (r.base !== null) {
            Cupo máximo: <s>{{ pesos(r.base) }}</s>&ngsp;
            <strong>{{ pesos(r.maximo) }}</strong>.
          } @else {
            No recibe contratos hasta que el supervisor lo rehabilite.
          }
          @if (excede()) {
            Este contrato lo pasa en {{ pesos((valor() ?? 0) - r.maximo) }}.
          }
          <a routerLink="/proveedores">Ver la curva</a>
        </p>
      }
    }
  `,
})
export class LimiteReputacion {
  private readonly api = inject(Api);
  private readonly gasto = inject(Gasto);

  readonly proveedorId = input<string | number | undefined>(undefined);
  readonly valor = input<number | null>(null);

  readonly pesos = pesos;
  readonly datos = signal<Reputacion | null>(null);
  readonly excede = computed(() => {
    const r = this.datos();
    const v = this.valor();
    return !!r && r.maximo !== null && v !== null && v > r.maximo;
  });

  constructor() {
    effect((alCambiar) => {
      const id = Number(this.proveedorId());
      const nit = this.gasto.proveedores().find((p) => p.id === id)?.nit;
      this.datos.set(null);
      if (nit) {
        let vigente = true;
        alCambiar(() => (vigente = false));
        // Si falla, no se muestra: el back igual aplica la regla al asignar.
        this.api.get<Reputacion>(`/proveedores/${encodeURIComponent(nit)}/reputacion`)
          .then((r) => vigente && this.datos.set(r)).catch(() => undefined);
      }
    });
  }
}
