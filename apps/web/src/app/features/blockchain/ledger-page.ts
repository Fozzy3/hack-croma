import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, OnInit, inject, signal, viewChild } from '@angular/core';

import { API_BASE, apiError, rol } from '../../core/api';
import { Block, Ledger, Sello, Verification } from './ledger.service';
import { enVivo } from '../../core/vivo';

type Estado = 'idle' | 'check' | 'ok' | 'bad';

@Component({
  selector: 'app-ledger-page',
  imports: [DatePipe],
  templateUrl: './ledger-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LedgerPage implements OnInit {
  private readonly ledger = inject(Ledger);
  private readonly contrato = viewChild.required<ElementRef<HTMLDialogElement>>('contrato');

  readonly bloques = signal<Block[]>([]);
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
      this.bloques.set(await this.ledger.chain());
      this.error.set('');
      await this.verificar();
      void this.cargarSello();
    } catch (err) {
      this.error.set(`No se pudo leer la cadena: ${apiError(err)}`);
      this.estado.set('bad');
    }
  }

  /** Un bloque nuevo (aviso de /vivo): la lista y la verificación, sin pasar por «verificando» ni tocar los errores. */
  async refrescar(): Promise<void> {
    const [bloques, resultado] = await Promise.all([this.ledger.chain(), this.ledger.verify()]);
    this.bloques.set(bloques);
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
      : 'verificado — el hash cuadra con su contenido';
  }

  abrirContrato(bloque: Block): void {
    this.seleccionado.set(bloque);
    this.contrato().nativeElement.showModal();
  }
}
