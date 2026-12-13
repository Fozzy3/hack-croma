import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { apiError } from '../../core/api';
import { Gasto } from '../../core/gasto';
import { facturaQueManda, hilo, sigue } from '../../core/hilo';
import { cortar } from '../../core/paginas';
import { PERFILES } from '../../core/perfiles';
import { pesos } from '../../core/pesos';
import { enVivo } from '../../core/vivo';
import { Paginador } from '../../shared/paginador';
import { Pestana, Pestanas } from '../../shared/pestanas';
import { Cupo } from '../cupo/cupo.service';

/** Cada contrato con su avance y lo que le falta. Todo lo demás pasa al abrirlo. */
@Component({
  selector: 'app-contratos-page',
  imports: [Paginador, Pestanas, RouterLink],
  templateUrl: './contratos-page.html',
  styleUrl: './contratos-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ContratosPage implements OnInit {
  private readonly cupo = inject(Cupo);
  private readonly gasto = inject(Gasto);

  readonly pesos = pesos;
  readonly cargo = (rol: string): string => PERFILES[rol].nombre;
  readonly cargado = signal(false);
  readonly error = signal('');

  private readonly contratos = computed(() => this.cupo.asignaciones().map((c) => {
    const pasos = hilo(c, facturaQueManda(c.id, this.gasto.facturas()), this.gasto.alertas());
    const paso = sigue(pasos);
    return { c, pasos, paso, grupo: !paso ? 'pagados' : paso.rol ? 'curso' : 'detenidos' };
  }));
  private readonly cuenta = (grupo: string) => this.contratos().filter((x) => x.grupo === grupo).length;

  readonly vista = signal('curso');
  readonly pestanas = computed<Pestana[]>(() => [
    { id: 'curso', nombre: 'En curso', cuenta: this.cuenta('curso') },
    { id: 'pagados', nombre: 'Pagados', cuenta: this.cuenta('pagados') },
    { id: 'detenidos', nombre: 'Bloqueados', cuenta: this.cuenta('detenidos') },
  ]);
  readonly delGrupo = computed(() => this.contratos().filter((x) => x.grupo === this.vista()));
  readonly pagina = signal(1);
  readonly porPagina = signal(10);
  readonly hoja = computed(() => cortar(this.delGrupo(), this.pagina(), this.porPagina()));

  private readonly enVivo = enVivo(['cupo', 'facturas', 'alertas'], () => this.cargar());

  ngOnInit(): void {
    void this.cargar();
  }

  async cargar(): Promise<void> {
    try {
      await Promise.all([this.cupo.cargar(), this.gasto.cargarFacturas(), this.gasto.cargarAlertas()]);
      this.cargado.set(true);
      this.error.set('');
    } catch (err) {
      this.error.set(`No se pudieron leer los contratos: ${apiError(err)}.`);
    }
  }
}
