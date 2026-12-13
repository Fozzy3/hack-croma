import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';

import { Api, apiError } from '../../core/api';
import { millones, pesos } from '../../core/pesos';
import { Contrafactual, ancho, enlaceSecop, fraccion } from './contrafactual';

const SISMO = '2026-08-10';

function hoy(): string {
  // Fecha local en Colombia, en AAAA-MM-DD (en-CA da ese formato).
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Bogota' }).format(new Date());
}

/**
 * Máquina del tiempo del sismo: los controles de la plataforma corridos sobre los contratos reales de SECOP II.
 * Todo el cálculo vive en el back (GET /analisis/contrafactual); aquí solo se muestra. Los contratos son reales:
 * se dice que habrían quedado retenidos para revisión, nunca que sean sospechosos.
 */
@Component({
  selector: 'app-contrafactual-page',
  templateUrl: './contrafactual-page.html',
  styleUrl: './contrafactual-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ContrafactualPage implements OnInit {
  private readonly api = inject(Api);

  readonly desde = SISMO;
  readonly hasta = hoy();
  readonly corte = signal(this.hasta);
  readonly datos = signal<Contrafactual | null>(null);
  readonly cargando = signal(false);
  readonly error = signal('');

  readonly pesos = pesos;
  readonly millones = millones;
  readonly fraccion = fraccion;
  readonly ancho = ancho;
  readonly enlace = enlaceSecop;

  /** Nombre corto de cada causa, para la tabla. */
  readonly nombres = computed(() => new Map((this.datos()?.por_causa ?? []).map((c) => [c.causa, c.nombre])));
  readonly maximo = computed(() => Math.max(0, ...(this.datos()?.por_causa ?? []).map((c) => c.valor)));
  readonly causas = computed(() => [...(this.datos()?.por_causa ?? [])].sort((a, b) => b.valor - a.valor));

  ngOnInit(): void {
    void this.cargar();
  }

  async cargar(evento?: Event): Promise<void> {
    evento?.preventDefault();
    this.cargando.set(true);
    this.error.set('');
    try {
      this.datos.set(await this.api.get<Contrafactual>('/analisis/contrafactual', { corte: this.corte() }));
    } catch (err) {
      this.datos.set(null);
      this.error.set(`No se pudo calcular: ${apiError(err)}.`);
    } finally {
      this.cargando.set(false);
    }
  }

  elegir(valor: string): void {
    this.corte.set(valor || this.hasta);
  }
}
