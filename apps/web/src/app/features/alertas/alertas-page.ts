import { KeyValuePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';

import { apiError, rol } from '../../core/api';
import { Alerta, Gasto } from '../../core/gasto';
import { cortar } from '../../core/paginas';
import { Paginador } from '../../shared/paginador';
import { Pestana, Pestanas } from '../../shared/pestanas';
import { SeguirComo } from '../../shared/seguir-como';
import { ReportesCiudadanos } from '../veeduria/reportes-ciudadanos';
import { AlertaAbierta, MOTIVOS, TIPOS, exportarExpediente } from './alerta-abierta';
import { ProtegidoBanner } from './protegido-banner';
import { enVivo } from '../../core/vivo';

@Component({
  selector: 'app-alertas-page',
  imports: [AlertaAbierta, KeyValuePipe, Paginador, Pestanas, ReportesCiudadanos, ProtegidoBanner, RouterLink, SeguirComo],
  templateUrl: './alertas-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AlertasPage implements OnInit {
  private readonly gasto = inject(Gasto);

  readonly tipos = TIPOS;
  readonly motivos = MOTIVOS;
  readonly precision = this.gasto.precision;
  readonly rol = rol;
  /** El expediente para la Contraloría lo exportan el supervisor y el coordinador. */
  readonly puedeExportar = computed(() => rol() === 'supervisor' || rol() === 'coordinador');
  readonly exportando = signal<number | null>(null);
  readonly abiertas = computed(() => this.gasto.alertas().filter((a) => a.estado === 'abierta'));
  readonly resueltas = computed(() => this.gasto.alertas().filter((a) => a.estado !== 'abierta'));

  readonly vista = signal('abiertas');
  readonly pestanas = computed<Pestana[]>(() => [
    { id: 'abiertas', nombre: 'Por resolver', cuenta: this.abiertas().length },
    { id: 'resueltas', nombre: 'Resueltas', cuenta: this.resueltas().length },
    { id: 'precision', nombre: 'Precisión de las reglas' },
  ]);
  readonly porPagina = signal(10);
  readonly pagAbiertas = signal(1);
  readonly pagResueltas = signal(1);
  readonly hojaAbiertas = computed(() => cortar(this.abiertas(), this.pagAbiertas(), this.porPagina()));
  readonly hojaResueltas = computed(() => cortar(this.resueltas(), this.pagResueltas(), this.porPagina()));

  readonly cargado = signal(false);
  readonly errorCarga = signal('');

  /** En vivo: cuando la API avisa un cambio en estas áreas, se vuelve a pedir en silencio. */
  private readonly enVivo = enVivo(['alertas'], () => this.cargar());

  ngOnInit(): void {
    void this.cargar();
  }

  async cargar(): Promise<void> {
    try {
      await Promise.all([this.gasto.cargarAlertas(), this.gasto.cargarPrecision(), this.gasto.cargarFacturas()]);
      this.cargado.set(true);
      this.errorCarga.set('');
    } catch (err) {
      this.errorCarga.set(`No se pudieron leer las alertas: ${apiError(err)}.`);
    }
  }

  contratoDe(a: Alerta): number | undefined {
    return a.asignacionId ?? this.gasto.facturas().find((f) => f.id === a.facturaId)?.asignacionId;
  }

  /** 0,75 → «75 %»; sin decisiones todavía, «—». */
  porcentaje(valor: number | null): string {
    return valor === null ? '—' : `${Math.round(valor * 100)} %`;
  }

  async exportar(alerta: Alerta): Promise<void> {
    this.exportando.set(alerta.id);
    this.errorCarga.set('');
    try {
      await exportarExpediente(this.gasto, alerta.id);
    } catch (err) {
      this.errorCarga.set(`No se pudo exportar el expediente: ${apiError(err)}.`);
    } finally {
      this.exportando.set(null);
    }
  }
}
