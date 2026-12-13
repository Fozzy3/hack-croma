import { NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Api, rol } from '../../core/api';
import { pesos } from '../../core/pesos';
import { Gasto } from '../../core/gasto';
import { enEtapas, facturaQueManda, hilo, sigue } from '../../core/hilo';
import { ETAPAS } from '../../core/modulos';
import { PERFILES } from '../../core/perfiles';
import { enVivo } from '../../core/vivo';
import { MarcaPaso } from '../../shared/hilo';
import { Cupo } from '../cupo/cupo.service';
import { ElegirContrato } from './elegir-contrato';

/** La métrica de éxito que propone el reto (GET /metricas/reto). */
interface MetricaReto {
  porcentaje: number | null;
  conSoportes: number;
  facturado: number;
  pagado: number;
  pagadoConSoportes: number;
  calculadoEn: string;
}

/** La portada: cada pantalla en el orden en que se gasta la ayuda, y en qué va el contrato que se sigue. */
@Component({
  selector: 'app-inicio-page',
  imports: [ElegirContrato, MarcaPaso, NgTemplateOutlet, RouterLink],
  templateUrl: './inicio-page.html',
  styleUrl: './inicio-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class InicioPage {
  private readonly api = inject(Api);
  readonly pesos = pesos;
  readonly metrica = signal<MetricaReto | null>(null);
  private readonly cupo = inject(Cupo);
  private readonly gasto = inject(Gasto);

  readonly proceso = ETAPAS.filter((e) => !e.aparte);
  readonly aparte = ETAPAS.filter((e) => e.aparte);
  readonly mias = computed(() => new Set(PERFILES[rol()].rutas));

  readonly asignaciones = this.cupo.asignaciones;
  readonly contratos = computed(() => this.asignaciones()
    .map((c) => ({ c, pasos: hilo(c, facturaQueManda(c.id, this.gasto.facturas()), this.gasto.alertas()) })));
  readonly elegido = signal<number | null>(null);
  /** El elegido; si no, el primero al que todavía le falta algo. */
  readonly contrato = computed(() => this.contratos().find((x) => x.c.id === this.elegido())
    ?? this.contratos().find((x) => sigue(x.pasos)?.rol) ?? this.contratos().at(0));
  readonly etapas = computed(() => {
    const x = this.contrato();
    return x && enEtapas(x.pasos);
  });

  /** El estado es una ayuda: si la API no responde, quedan las etapas con su número. */
  constructor() {
    const cargar = () => Promise.allSettled([this.cupo.cargar(), this.gasto.cargarFacturas(), this.gasto.cargarAlertas(),
      this.api.get<MetricaReto>('/metricas/reto').then((m) => this.metrica.set(m))]);
    void cargar();
    enVivo(['cupo', 'facturas', 'alertas'], cargar);
  }
}
