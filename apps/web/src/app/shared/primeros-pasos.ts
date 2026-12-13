import {
  ChangeDetectionStrategy, Component, DestroyRef, ElementRef, computed, effect, inject, signal, untracked, viewChild,
} from '@angular/core';

import { ayuda, cerrarAyuda } from '../core/guia';
import { yo } from '../core/sesion';
import { esperarElemento, mostrar } from './resaltar';

interface Marca {
  selector: string;
  titulo: string;
  texto: () => string;
}

const MARCAS: Marca[] = [
  {
    selector: '[data-tour="menu"]',
    titulo: 'Las pantallas',
    texto: () => 'Van en el orden del gasto: comprar, entregar, pagar y rendir cuentas. «Inicio» dice qué hace cada una. '
      + 'El punto azul marca las que le tocan a tu rol.',
  },
  {
    selector: '[data-tour="rol"]',
    titulo: 'Actúas como',
    texto: () => 'Son los cargos que pide la ley: quien contrata no confirma que llegó ni gira. '
      + 'Cámbialo aquí para probar cada papel; la auditoría guarda quién hizo qué.',
  },
  {
    selector: '[data-tour="perfil"]',
    titulo: 'Lo que te toca',
    texto: () => 'Esta franja dice qué hace tu rol y te lleva a sus pantallas. Cambia cuando cambias de rol.',
  },
  {
    selector: '[data-tour="asistente"]',
    titulo: 'Asistente',
    texto: () => 'Pregúntale por el gasto, por chat o con la voz: cuánto cupo queda, qué está frenado, por qué.',
  },
  {
    selector: '[data-tour="aviso-llamada"]',
    titulo: 'Aviso de llamada',
    texto: () => 'Cuando el supervisor llama a los beneficiarios de una factura, sale un aviso arriba. '
      + '«Contestar aquí» abre el celular del beneficiario.',
  },
  {
    selector: '[data-tour="sesion"]',
    titulo: 'Tu sesión',
    texto: () => (yo()?.demo ? 'Estás en la demo: los datos son ficticios y se reinician solos. ' : '')
      + '«Ayuda» vuelve a mostrar esta guía y «Salir» cierra la sesión.',
  },
];

interface Caja {
  top: number;
  left: number;
  width: number;
  height: number;
}

/**
 * «Primeros pasos»: una marca a la vez sobre la interfaz, con el resto atenuado. El aviso de
 * llamada queda por encima del velo: si suena, se ve.
 */
@Component({
  selector: 'app-primeros-pasos',
  host: { '(document:keydown.escape)': 'alEscape()' },
  template: `
    @if (abierta()) {
      @if (hueco(); as h) {
        <div class="guia-hueco" aria-hidden="true"
             [style.top.px]="h.top" [style.left.px]="h.left" [style.width.px]="h.width" [style.height.px]="h.height"></div>
      } @else {
        <div class="guia-velo" aria-hidden="true"></div>
      }
      <section #tarjeta class="guia" role="dialog" aria-modal="false" aria-labelledby="guia-titulo" aria-describedby="guia-texto"
               [style.top.px]="sitio().top" [style.left.px]="sitio().left">
        <p class="guia__progreso">Primeros pasos · {{ i() + 1 }} de {{ marcas.length }}</p>
        <div class="guia__barra" role="progressbar" aria-label="Progreso" [attr.aria-valuenow]="i() + 1"
             aria-valuemin="1" [attr.aria-valuemax]="marcas.length"><span [style.width.%]="(i() + 1) / marcas.length * 100"></span></div>
        <div aria-live="polite">
          <h2 #titulo id="guia-titulo" tabindex="-1">{{ marca().titulo }}</h2>
          <p id="guia-texto">{{ marca().texto() }}</p>
          @if (falta()) {
            <p class="guia__nota">Ahora no está sonando nada.</p>
          }
        </div>
        <div class="row guia__botones">
          <button type="button" class="link" (click)="saltar()">Saltar</button>
          @if (i() > 0) {
            <button type="button" class="ghost" (click)="ir(i() - 1)">Anterior</button>
          }
          <button type="button" (click)="siguiente()">{{ i() === marcas.length - 1 ? 'Terminar' : 'Siguiente' }}</button>
        </div>
      </section>
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PrimerosPasos {
  private readonly tarjeta = viewChild<ElementRef<HTMLElement>>('tarjeta');
  private readonly titulo = viewChild<ElementRef<HTMLElement>>('titulo');

  readonly abierta = ayuda;
  readonly marcas = MARCAS;
  readonly i = signal(0);
  readonly marca = computed(() => MARCAS[this.i()]);
  readonly hueco = signal<Caja | null>(null);
  readonly sitio = signal({ top: 0, left: 0 });
  /** La marca no está en pantalla (el aviso de llamada solo sale cuando suena). */
  readonly falta = signal(false);

  private elemento: HTMLElement | null = null;
  private vuelta = 0;
  private antes: HTMLElement | null = null;

  constructor() {
    effect(() => {
      const abierta = this.abierta();
      const i = this.i();
      untracked(() => {
        if (abierta) void this.marcar(i);
        else this.vuelta++;
      });
    });
    const recolocar = () => this.abierta() && this.colocar();
    addEventListener('resize', recolocar);
    addEventListener('scroll', recolocar, true);
    inject(DestroyRef).onDestroy(() => {
      removeEventListener('resize', recolocar);
      removeEventListener('scroll', recolocar, true);
    });
  }

  private async marcar(i: number): Promise<void> {
    const vuelta = ++this.vuelta;
    if (i === 0 && !this.antes) {
      this.antes = document.activeElement as HTMLElement | null;
    }
    this.elemento = null;
    this.hueco.set(null);
    this.falta.set(false);
    const el = await esperarElemento(MARCAS[i].selector, () => vuelta === this.vuelta, 5);
    if (vuelta !== this.vuelta) return;
    // Al abrir, el foco pasa a la tarjeta; después se queda en el botón que se tocó.
    if (!this.tarjeta()?.nativeElement.contains(document.activeElement)) {
      this.titulo()?.nativeElement.focus({ preventScroll: true });
    }
    this.falta.set(!el);
    if (el) {
      this.elemento = el;
      mostrar(el);
    }
    this.colocar();
    // El desplazamiento suave termina después: se vuelve a medir.
    setTimeout(() => vuelta === this.vuelta && this.colocar(), 450);
  }

  /** La tarjeta va al lado de la marca, donde quepa; sin marca, al centro. */
  private colocar(): void {
    const r = this.elemento?.getBoundingClientRect();
    const m = 8;
    this.hueco.set(r ? { top: r.top - m, left: r.left - m, width: r.width + 2 * m, height: r.height + 2 * m } : null);
    const card = this.tarjeta()?.nativeElement;
    const w = card?.offsetWidth ?? 320;
    const h = card?.offsetHeight ?? 200;
    const g = 20;
    let left: number;
    let top: number;
    if (!r) {
      left = (innerWidth - w) / 2;
      top = (innerHeight - h) / 2;
    } else if (r.right + g + w <= innerWidth) {
      left = r.right + g;
      top = r.top;
    } else if (r.left - g - w >= 0) {
      left = r.left - g - w;
      top = r.top;
    } else {
      left = r.left;
      top = r.bottom + g + h <= innerHeight ? r.bottom + g : r.top - g - h;
    }
    this.sitio.set({
      left: Math.max(g / 2, Math.min(left, innerWidth - w - g / 2)),
      top: Math.max(g / 2, Math.min(top, innerHeight - h - g / 2)),
    });
  }

  ir(i: number): void {
    this.i.set(i);
  }

  siguiente(): void {
    if (this.i() < MARCAS.length - 1) this.ir(this.i() + 1);
    else this.saltar();
  }

  /** Esc salta la guía, salvo que esté abierto un diálogo de la pantalla. */
  alEscape(): void {
    if (this.abierta() && !document.querySelector('dialog[open]')) this.saltar();
  }

  saltar(): void {
    const antes = this.antes;
    this.antes = null;
    this.i.set(0);
    cerrarAyuda();
    antes?.focus?.();
  }
}
