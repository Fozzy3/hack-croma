import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';

import { Api, apiError } from '../../core/api';
import { millones, pesos } from '../../core/pesos';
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
