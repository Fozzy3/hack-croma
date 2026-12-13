import { RouterLink } from '@angular/router';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';

import { apiError } from '../../core/api';
import { Gasto } from '../../core/gasto';
import { hilo, sigue } from '../../core/hilo';
import { cortar } from '../../core/paginas';
import { pesos } from '../../core/pesos';
import { enVivo } from '../../core/vivo';
import { Paginador } from '../../shared/paginador';
import { Pestana, Pestanas } from '../../shared/pestanas';
import { Cupo } from '../cupo/cupo.service';
import { CotejoPanel } from '../llamada/cotejo-panel';
import { VerificacionPanel } from '../llamada/verificacion-panel';
import { porQueBloqueada, verificada } from './textos';

/** Todas las facturas, de un vistazo. Lo que se hace con cada una pasa en su contrato. */
@Component({
  selector: 'app-facturas-page',
  imports: [CotejoPanel, Paginador, Pestanas, RouterLink, VerificacionPanel],
  templateUrl: './facturas-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FacturasPage implements OnInit {
  private readonly gasto = inject(Gasto);
  private readonly cupo = inject(Cupo);

  readonly vista = signal('facturas');
  readonly pestanas: Pestana[] = [
    { id: 'facturas', nombre: 'Facturas' },
    { id: 'respuestas', nombre: 'Respuestas de las familias' },
    { id: 'sorteo', nombre: 'A quién se llama' },
  ];
  readonly pesos = pesos;
  readonly porQueBloqueada = porQueBloqueada;
  readonly verificada = verificada;

  readonly cargado = signal(false);
  readonly error = signal('');
  readonly facturas = computed(() => this.gasto.facturas().map((f) => {
    const contrato = this.cupo.asignaciones().find((a) => a.id === f.asignacionId);
    return { f, contrato, paso: contrato && sigue(hilo(contrato, f, this.gasto.alertas())) };
  }));
  readonly pagina = signal(1);
  readonly porPagina = signal(10);
  readonly hoja = computed(() => cortar(this.facturas(), this.pagina(), this.porPagina()));

  /** En vivo: cuando la API avisa un cambio en estas áreas, se vuelve a pedir en silencio. */
  private readonly enVivo = enVivo(['facturas', 'llamadas', 'cupo', 'alertas'], () => this.cargar());

  ngOnInit(): void {
    void this.cargar();
  }

  async cargar(): Promise<void> {
    try {
      await Promise.all([this.gasto.cargarFacturas(), this.gasto.cargarAlertas(), this.cupo.cargar()]);
      this.cargado.set(true);
      this.error.set('');
    } catch (err) {
      this.error.set(`No se pudieron leer las facturas: ${apiError(err)}.`);
    }
  }
}
