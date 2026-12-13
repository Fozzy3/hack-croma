import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';

import { Api, apiError } from '../../core/api';
import { cortar } from '../../core/paginas';
import { millones, pesos } from '../../core/pesos';
import { Paginador } from '../../shared/paginador';
import { Pestana, Pestanas } from '../../shared/pestanas';
import { enlaceSecop } from '../contrafactual/contrafactual';
import { Observacion, nivelHhi, parte, ventana } from './observacion';

const DEPARTAMENTOS = [
  'Amazonas', 'Antioquia', 'Arauca', 'Atlántico', 'Bolívar', 'Boyacá', 'Caldas', 'Caquetá', 'Casanare', 'Cauca', 'Cesar',
  'Chocó', 'Córdoba', 'Cundinamarca', 'Distrito Capital de Bogotá', 'Guainía', 'Guaviare', 'Huila', 'La Guajira',
  'Magdalena', 'Meta', 'Nariño', 'Norte de Santander', 'Putumayo', 'Quindío', 'Risaralda',
  'San Andrés, Providencia y Santa Catalina', 'Santander', 'Sucre', 'Tolima', 'Valle del Cauca', 'Vaupés', 'Vichada',
];

/**
 * Modo observación SECOP: señales sobre todos los contratos del warehouse que la plataforma no bloquea, frente al
 * control preventivo, que sí frena lo que pasa por ella. El cálculo vive en el back (GET /analisis/observacion). Son
 * entidades y contratos reales: cada fila es una señal para revisar, nunca una acusación.
 */
@Component({
  selector: 'app-observacion-page',
  imports: [DatePipe, Paginador, Pestanas],
  templateUrl: './observacion-page.html',
  styleUrl: './observacion-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ObservacionPage implements OnInit {
  private readonly api = inject(Api);

  /** Sugerencias; el back quita tildes y pasa a mayúsculas, como están en el warehouse. */
  readonly departamentos = DEPARTAMENTOS;
  readonly departamento = signal('');
  readonly datos = signal<Observacion | null>(null);
  readonly cargando = signal(false);
  readonly error = signal('');

  readonly vista = signal('frac');
  readonly pestanas = computed<Pestana[]>(() => [
    { id: 'frac', nombre: 'Compras repetidas' },
    { id: 'ent', nombre: 'Entidades concentradas' },
    { id: 'mun', nombre: 'Municipios concentrados' },
    { id: 'metodo', nombre: 'Método' },
  ]);
  readonly porPagina = signal(10);
  readonly pagFrac = signal(1);
  readonly pagEnt = signal(1);
  readonly pagMun = signal(1);
  readonly hojaFrac = computed(() => cortar(this.datos()?.fraccionamiento ?? [], this.pagFrac(), this.porPagina()));
  readonly hojaEnt = computed(() => cortar(this.datos()?.concentracion_entidad ?? [], this.pagEnt(), this.porPagina()));
  readonly hojaMun = computed(() => cortar(this.datos()?.concentracion_municipio ?? [], this.pagMun(), this.porPagina()));

  readonly pesos = pesos;
  readonly millones = millones;
  readonly parte = parte;
  readonly nivel = nivelHhi;
  readonly ventana = ventana;
  readonly enlace = enlaceSecop;

  ngOnInit(): void {
    void this.cargar();
  }

  async cargar(evento?: Event): Promise<void> {
    evento?.preventDefault();
    this.cargando.set(true);
    this.error.set('');
    const params: Record<string, string | number> = { limit: 20 };
    if (this.departamento().trim()) {
      params['departamento'] = this.departamento().trim();
    }
    try {
      this.datos.set(await this.api.get<Observacion>('/analisis/observacion', params));
    } catch (err) {
      this.datos.set(null);
      this.error.set(`No se pudo leer: ${apiError(err)}.`);
    } finally {
      this.cargando.set(false);
    }
  }
}
