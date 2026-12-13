import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';

import { apiError, rol } from '../../core/api';
import { campos, hoy } from '../../core/formulario';
import { Gasto, Proveedor } from '../../core/gasto';
import { aPesos, pesos } from '../../core/pesos';
import { Pestana, Pestanas } from '../../shared/pestanas';
import { ReputacionProveedor } from './reputacion';
import { VozComunidad } from './voz-comunidad';
import { enVivo } from '../../core/vivo';

const ESTADOS = { aprobado: 'Aprobado', revision: 'En revisión', rechazado: 'Rechazado' };

@Component({
  selector: 'app-proveedores-page',
  imports: [DatePipe, Pestanas, RouterLink, ReputacionProveedor, VozComunidad],
  templateUrl: './proveedores-page.html',
  styles: `
    .tablero { margin-top: 0; }
    td:first-child { min-width: 18rem; }
    td:nth-child(3) { white-space: nowrap; }
    .enlaces { display: flex; flex-wrap: wrap; align-items: center; gap: 0 1rem; }
    .enlaces .link { margin: 0; padding: 0; min-height: 2rem; font-weight: 400; }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ProveedoresPage implements OnInit {
  private readonly gasto = inject(Gasto);
  private readonly ventana = viewChild.required<ElementRef<HTMLDialogElement>>('ventana');

  readonly rol = rol;
  readonly pesos = pesos;
  readonly hoy = hoy();
  readonly estados = ESTADOS;
  readonly proveedores = this.gasto.proveedores;
  readonly politica = this.gasto.politica;

  readonly vista = signal('inscritos');
  readonly pestanas = computed<Pestana[]>(() => [
    { id: 'inscritos', nombre: 'Inscritos', cuenta: this.proveedores().length },
    { id: 'inscribir', nombre: 'Inscribir' },
    { id: 'voz', nombre: 'La voz de la comunidad' },
  ]);
  /** En la demo todas son ficticias: se dice una vez y no en cada fila. */
  readonly simulados = computed(() => this.proveedores().every((p) => p.verificacion?.fuente === 'simulado'));

  readonly cargado = signal(false);
  readonly errorCarga = signal('');
  readonly enviando = signal(false);
  readonly error = signal('');
  readonly inscrito = signal<Proveedor | null>(null);
  readonly errorPolitica = signal('');
  /** El proveedor cuya curva de reputación se muestra. */
  readonly verReputacion = signal<Proveedor | null>(null);

  /** En vivo: cuando la API avisa un cambio en estas áreas, se vuelve a pedir en silencio. */
  private readonly enVivo = enVivo(['proveedores', 'alertas'], () => this.cargar());

  ngOnInit(): void {
    void this.cargar();
  }

  async cargar(): Promise<void> {
    try {
      await Promise.all([this.gasto.cargarProveedores(), this.gasto.cargarAlertas(), this.gasto.cargarPolitica()]);
      this.cargado.set(true);
      this.errorCarga.set('');
    } catch (err) {
      this.errorCarga.set(`No se pudieron leer los proveedores: ${apiError(err)}.`);
    }
  }

  motivos(p: Proveedor): string[] {
    return this.gasto.alertas().filter((a) => a.proveedorId === p.id && a.estado !== 'liberada').map((a) => a.evidencia);
  }

  async inscribir(evento: Event): Promise<void> {
    evento.preventDefault();
    const formulario = evento.currentTarget as HTMLFormElement;
    const datos = campos(evento);
    this.enviando.set(true);
    this.error.set('');
    this.inscrito.set(null);
    try {
      const nuevo = await this.gasto.enviar<Proveedor>('/proveedores', {
        ...datos,
        contratosPrevios: Number(datos['contratosPrevios']),
        beneficiarios: 'beneficiarios' in datos,
        antecedentes: 'antecedentes' in datos,
      });
      formulario.reset();
      await this.cargar();
      this.inscrito.set(nuevo);
    } catch (err) {
      this.error.set(`No se inscribió: ${apiError(err)}.`);
    } finally {
      this.enviando.set(false);
    }
  }

  abrir(): void {
    this.errorPolitica.set('');
    this.ventana().nativeElement.showModal();
  }

  async guardarPolitica(evento: Event): Promise<void> {
    evento.preventDefault();
    const datos = campos(evento);
    const maximoTardio = aPesos(datos['maximoTardio']);
    if (!maximoTardio) {
      this.errorPolitica.set('Escribe el monto en pesos enteros, por ejemplo 100.000.000.');
      return;
    }
    try {
      await this.gasto.enviar('/proveedores/politica', { fechaCorte: datos['fechaCorte'], maximoTardio });
      await this.cargar();
      this.ventana().nativeElement.close();
    } catch (err) {
      this.errorPolitica.set(`No se guardó: ${apiError(err)}.`);
    }
  }
}
