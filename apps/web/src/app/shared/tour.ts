import {
  ChangeDetectionStrategy, Component, DestroyRef, ElementRef, computed, effect, inject, signal, untracked, viewChild,
} from '@angular/core';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';

import { Api, apiError, rol } from '../core/api';
import { Gasto } from '../core/gasto';
import { abrirTour, ayuda, tour, tourPaso, tourPedido } from '../core/guia';
import { rutaDeSalida, yo } from '../core/sesion';
import { Cupo } from '../features/cupo/cupo.service';
import { esperarElemento, mostrar } from './resaltar';
import { Contexto, PASOS } from './tour-pasos';

/** Cada cuánto se mira si la persona ya hizo lo que pide el paso. */
const VIGILANCIA = 3000;

/**
 * Tour del flujo, solo en la demo. Tarjeta fija abajo a la izquierda del contenido: no tapa el
 * botón «Asistente» ni el aviso de llamada. Cada paso pone el rol, va a la pantalla y resalta.
 */
@Component({
  selector: 'app-tour',
  host: { '(document:keydown.escape)': 'alEscape()' },
  template: `
    @if (estado() === 'oferta' && !ayuda() && !oculto()) {
      <aside class="tour" role="dialog" aria-modal="false" aria-labelledby="tour-titulo" aria-describedby="tour-texto">
        <p class="tour__paso">Tour de la demo</p>
        <h2 #titulo id="tour-titulo" class="tour__titulo" tabindex="-1">¿Recorres el flujo completo?</h2>
        <p id="tour-texto" class="tour__texto">{{ pasos.length }} pasos: cupo, contratos, alertas, factura, llamada al beneficiario
          y pago. Puedes salir cuando quieras.</p>
        <div class="tour__botones">
          <button type="button" class="tour__principal" (click)="empezar()">Empezar el tour</button>
          <button type="button" class="ghost" (click)="salir()">Ahora no</button>
        </div>
      </aside>
    } @else if (estado() === 'abierto' && !ayuda()) {
      <aside class="tour" [hidden]="oculto()" role="dialog" aria-modal="false" aria-labelledby="tour-titulo" aria-describedby="tour-texto">
        <div class="tour__cabeza">
          <p class="tour__paso">{{ i() + 1 }} de {{ pasos.length }}</p>
          <button type="button" class="link" (click)="salir()">Salir</button>
        </div>
        <div aria-live="polite">
          <h2 #titulo id="tour-titulo" class="tour__titulo" tabindex="-1">{{ paso().titulo }}</h2>
          <p id="tour-texto" class="tour__texto">{{ paso().texto }}</p>
          @if (paso().descarga; as d) {
            <p class="tour__texto"><a [href]="d.href" download>{{ d.texto }}</a></p>
          }
          @if (mensaje(); as texto) {
            <p class="tour__nota">{{ texto }}</p>
          }
          @if (error(); as texto) {
            <p class="tour__nota mal">No se pudo: {{ texto }}.</p>
          }
        </div>
        <div class="tour__botones">
          @if (paso().hacer) {
            <button type="button" class="ghost" [disabled]="haciendo()" (click)="hacer()">{{ haciendo() ? 'Haciendo…' : 'Hazlo por mí' }}</button>
          }
          @if (ultimo()) {
            <button type="button" class="ghost" (click)="salirDeLaDemo()">Entrar con Google</button>
          }
          <span class="grow"></span>
          <button type="button" class="ghost" [disabled]="i() === 0" (click)="ir(i() - 1)">Anterior</button>
          <button type="button" class="tour__principal" (click)="siguiente()">{{ ultimo() ? 'Terminar' : 'Siguiente' }}</button>
        </div>
      </aside>
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Tour {
  private readonly router = inject(Router);
  private readonly titulo = viewChild<ElementRef<HTMLElement>>('titulo');
  private readonly ctx: Contexto = { api: inject(Api), gasto: inject(Gasto), cupo: inject(Cupo), factura: null };

  readonly pasos = PASOS;
  readonly estado = tour;
  readonly ayuda = ayuda;
  readonly i = computed(() => Math.max(0, PASOS.findIndex((p) => p.id === tourPaso())));
  readonly paso = computed(() => PASOS[this.i()]);
  readonly ultimo = computed(() => this.i() === PASOS.length - 1);
  readonly mensaje = signal('');
  readonly error = signal('');
  readonly haciendo = signal(false);
  /** En el celular del beneficiario la tarjeta estorba: se esconde y el tour sigue mirando. */
  readonly oculto = signal(this.router.url.startsWith('/llamada'));

  private vuelta = 0;
  private resaltado: HTMLElement | null = null;
  private reloj = 0;
  private antes: HTMLElement | null = null;

  constructor() {
    effect(() => {
      const estado = this.estado();
      const paso = this.paso();
      tourPedido();
      untracked(() => {
        if (estado === 'abierto' && !ayuda()) void this.aplicar(paso.id);
        else this.limpiar();
        if (estado === 'oferta') this.enfocar();
      });
    });
    const sub = this.router.events.pipe(filter((e) => e instanceof NavigationEnd))
      .subscribe((e) => this.oculto.set(e.urlAfterRedirects.startsWith('/llamada')));
    inject(DestroyRef).onDestroy(() => {
      sub.unsubscribe();
      this.limpiar();
    });
  }

  private limpiar(): void {
    this.vuelta++;
    clearTimeout(this.reloj);
    this.resaltado?.classList.remove('tour-foco');
    this.resaltado = null;
  }

  private async aplicar(id: string): Promise<void> {
    this.limpiar();
    const vuelta = this.vuelta;
    const vigente = () => vuelta === this.vuelta;
    const paso = PASOS.find((p) => p.id === id)!;
    this.mensaje.set('');
    this.error.set('');
    rol.set(paso.rol);
    await this.router.navigate([paso.ruta]);
    this.enfocar();
    await paso.preparar?.(this.ctx).catch(() => undefined);
    if (!vigente()) return;
    await this.resaltar(vigente);
    if (paso.listo) this.vigilar(vigente);
  }

  private async resaltar(vigente: () => boolean): Promise<void> {
    this.resaltado?.classList.remove('tour-foco');
    this.resaltado = null;
    const selector = this.paso().foco?.(this.ctx);
    const el = selector ? await esperarElemento(selector, vigente) : null;
    if (el && vigente()) {
      el.classList.add('tour-foco');
      this.resaltado = el;
      mostrar(el);
    }
  }

  /** Si la persona hace lo que pide el paso, el tour avanza solo. */
  private vigilar(vigente: () => boolean): void {
    this.reloj = window.setTimeout(async () => {
      if (!vigente()) return;
      const listo = !this.haciendo() && !document.hidden && (await this.paso().listo!(this.ctx).catch(() => false));
      if (!vigente()) return;
      if (!listo) {
        this.vigilar(vigente);
        return;
      }
      this.mensaje.set('Hecho. Sigue el próximo paso…');
      this.reloj = window.setTimeout(() => vigente() && this.siguiente(), 1500);
    }, VIGILANCIA);
  }

  /** Al abrir, el foco pasa a la tarjeta; entre pasos se queda en el botón que se tocó. */
  private enfocar(): void {
    setTimeout(() => {
      const titulo = this.titulo()?.nativeElement;
      if (titulo && !titulo.closest('.tour')?.contains(document.activeElement)) {
        if (!this.antes) this.antes = document.activeElement as HTMLElement | null;
        titulo.focus({ preventScroll: true });
      }
    });
  }

  async hacer(): Promise<void> {
    const paso = this.paso();
    const vuelta = this.vuelta;
    this.haciendo.set(true);
    this.mensaje.set('');
    this.error.set('');
    try {
      const texto = await paso.hacer!(this.ctx);
      if (vuelta !== this.vuelta) return;
      this.mensaje.set(texto);
    } catch (err) {
      if (vuelta === this.vuelta) this.error.set(apiError(err));
    } finally {
      this.haciendo.set(false);
    }
    // La pantalla muestra lo nuevo y el resaltado sigue a la factura que cambió.
    const { cupo, gasto } = this.ctx;
    await Promise.allSettled([cupo.cargar(), gasto.cargarProveedores(), gasto.cargarAlertas(), gasto.cargarFacturas(), gasto.cargarLlamadas()]);
    if (vuelta === this.vuelta) await this.resaltar(() => vuelta === this.vuelta);
  }

  ir(i: number): void {
    tourPaso.set(PASOS[i].id);
  }

  siguiente(): void {
    if (this.ultimo()) this.salir();
    else this.ir(this.i() + 1);
  }

  empezar(): void {
    abrirTour();
  }

  salir(): void {
    this.cerrar();
  }

  private cerrar(): void {
    tour.set('cerrado');
    this.limpiar();
    const antes = this.antes;
    this.antes = null;
    if (antes?.isConnected) antes.focus();
  }

  salirDeLaDemo(): void {
    location.assign(rutaDeSalida(yo()));
  }

  /** Esc sale, salvo que esté abierto un diálogo de la pantalla: ese se cierra primero. */
  alEscape(): void {
    if (this.estado() !== 'cerrado' && !ayuda() && !document.querySelector('dialog[open]')) this.cerrar();
  }
}
