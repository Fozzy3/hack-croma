import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { ChangeDetectionStrategy, Component, ElementRef, OnInit, computed, inject, input, signal, viewChild } from '@angular/core';

import { API_BASE, apiError, rol } from '../../core/api';
import { esDelContrato, leerBloque } from '../../core/bloque';
import { Gasto } from '../../core/gasto';
import { cortar } from '../../core/paginas';
import { PERFILES } from '../../core/perfiles';
import { pesos, porcentaje } from '../../core/pesos';
import { Paginador } from '../../shared/paginador';
import { Pestana, Pestanas } from '../../shared/pestanas';
import { Cupo } from '../cupo/cupo.service';
import { Block, Ledger, Sello, Verification } from './ledger.service';
import { enVivo } from '../../core/vivo';

type Estado = 'idle' | 'check' | 'ok' | 'bad';

@Component({
  selector: 'app-ledger-page',
  imports: [DatePipe, Paginador, Pestanas, RouterLink],
  templateUrl: './ledger-page.html',
  styles: `
    .bloque { min-width: 0; width: 5rem; }
    .sellar { margin-top: 1rem; }
    @media (max-width: 560px) {
      thead { display: none; }
      tr { display: grid; grid-template-columns: 3.5rem minmax(0, 1fr) auto; }
      .motivos { grid-column: 2 / -1; padding-right: 0; padding-bottom: 0; }
      td:nth-child(n + 3) { padding-top: .15rem; color: var(--muted); font-size: var(--t-small); }
      td:nth-child(3) { grid-column: 2; }
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LedgerPage implements OnInit {
  private readonly ledger = inject(Ledger);
  private readonly contrato = viewChild.required<ElementRef<HTMLDialogElement>>('contrato');

  private readonly gasto = inject(Gasto);
  private readonly cupo = inject(Cupo);

  /** De la dirección: con `?contrato=` solo salen los movimientos de ese contrato. */
  readonly contratoId = input<string | undefined>(undefined, { alias: 'contrato' });
  readonly deContrato = computed(() => this.cupo.asignaciones().find((a) => a.id === Number(this.contratoId())));
  /** Del más nuevo al más viejo. */
  private readonly todos = signal<Block[]>([]);
  readonly bloques = computed(() => {
    const id = Number(this.contratoId());
    if (!id) return this.todos();
    const facturas = this.gasto.facturas().filter((f) => f.asignacionId === id).map((f) => f.id);
    return this.todos().filter((b) => esDelContrato(b.content, id, facturas));
  });
  readonly vista = signal('movimientos');
  readonly pestanas = computed<Pestana[]>(() => [
    { id: 'movimientos', nombre: 'Movimientos', cuenta: this.bloques().length },
    { id: 'testigo', nombre: 'Testigo externo' },
  ]);
  readonly pagina = signal(1);
  readonly porPagina = signal(10);
  readonly hoja = computed(() => cortar(this.bloques(), this.pagina(), this.porPagina()));
  readonly leer = (contenido: string) => leerBloque(contenido, { pesos, porcentaje });
  /** Los bloques de antes llevan roles que ya no existen: se muestran como quedaron sellados. */
  readonly cargo = (r: string): string => PERFILES[r]?.nombre ?? r;
  readonly verificacion = signal<Verification | null>(null);
  readonly seleccionado = signal<Block | null>(null);
  readonly estado = signal<Estado>('idle');
  readonly error = signal('');
  readonly sello = signal<Sello | null>(null);
  readonly sellando = signal(false);
  readonly errorSello = signal('');
  readonly rol = rol;
  readonly apiBase = API_BASE;

  /** En vivo: cuando la API avisa un cambio en estas áreas, se vuelve a pedir en silencio. */
  private readonly enVivo = enVivo('*', () => this.refrescar());

  ngOnInit(): void {
    void this.cargar();
  }

  async cargar(): Promise<void> {
    try {
      if (this.contratoId()) await Promise.all([this.gasto.cargarFacturas(), this.cupo.cargar()]);
      this.todos.set([...await this.ledger.chain()].reverse());
      this.error.set('');
      await this.verificar();
      void this.cargarSello();
    } catch (err) {
      this.verificacion.set(null);
      this.error.set(`No se pudo leer la cadena: ${apiError(err)}`);
      this.estado.set('bad');
    }
  }

  /** Un bloque nuevo (aviso de /vivo): la lista y la verificación, sin pasar por «verificando» ni tocar los errores. */
  async refrescar(): Promise<void> {
    if (this.contratoId()) await Promise.all([this.gasto.cargarFacturas(), this.cupo.cargar()]);
    const [bloques, resultado] = await Promise.all([this.ledger.chain(), this.ledger.verify()]);
    this.todos.set([...bloques].reverse());
    this.verificacion.set(resultado);
    this.estado.set(resultado.valid ? 'ok' : 'bad');
  }

  async verificar(): Promise<void> {
    this.estado.set('check');
    try {
      const resultado = await this.ledger.verify();
      this.verificacion.set(resultado);
      this.estado.set(resultado.valid ? 'ok' : 'bad');
    } catch (err) {
      this.verificacion.set(null);
      this.estado.set('bad');
      this.error.set(`No se pudo verificar: ${apiError(err)}`);
    }
  }

  async cargarSello(): Promise<void> {
    try {
      this.sello.set((await this.ledger.sellos())[0] ?? null);
    } catch {
      this.sello.set(null);
    }
  }

  /** Pide un sello ahora. Si la TSA no responde, la API no guarda nada y lo dice. */
  async sellar(): Promise<void> {
    this.sellando.set(true);
    this.errorSello.set('');
    try {
      this.sello.set(await this.ledger.sellar());
    } catch (err) {
      this.errorSello.set(apiError(err));
    } finally {
      this.sellando.set(false);
    }
  }

  etiquetaSello(s: Sello): string {
    switch (s.verificacion.estado) {
      case 'verificado':
        return s.verificacion.cadenaConfiable ? 'Verificado: firma y cadena de certificados' : 'Verificado: sella nuestro hash y la firma de la TSA cuadra';
      case 'sin_verificar_firma':
        return 'Sella nuestro hash; la firma no se pudo comprobar aquí';
      default:
        return 'No verifica: ' + s.verificacion.detalle;
    }
  }

  etiquetaVerificacion(): string {
    const resultado = this.verificacion();
    if (this.estado() === 'check') {
      return 'Verificando…';
    }
    if (!resultado) {
      return 'Verificar cadena';
    }
    return resultado.valid
      ? `Cadena verificada · ${resultado.blocks} ${resultado.blocks === 1 ? 'bloque' : 'bloques'}`
      : `Cadena adulterada en el bloque #${resultado.brokenAt}`;
  }

  /** Un bloque es sospechoso si es el roto o vino después del roto. */
  sospechoso(bloque: Block): boolean {
    const resultado = this.verificacion();
    return !!resultado && !resultado.valid && resultado.brokenAt !== null && bloque.id >= resultado.brokenAt;
  }

  estadoDelBloque(bloque: Block): string {
    const resultado = this.verificacion();
    if (!resultado) {
      return 'sin verificar';
    }
    return this.sospechoso(bloque)
      ? `cadena rota desde el bloque #${resultado.brokenAt}`
      : 'verificado';
  }

  abrirContrato(bloque: Block): void {
    this.seleccionado.set(bloque);
    this.contrato().nativeElement.showModal();
  }
}
