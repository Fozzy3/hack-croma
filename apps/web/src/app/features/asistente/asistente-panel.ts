import {
  ChangeDetectionStrategy, Component, ElementRef, OnDestroy, afterRenderEffect, computed, inject, signal, viewChild,
} from '@angular/core';

import { rol } from '../../core/api';
import { AsistenteService, MOTIVOS } from './asistente.service';
import { Onda } from './onda';
import { EstadoVoz, NOMBRE_MOTOR, VozAsistente } from './voz';

const SUGERENCIAS = [
  '¿Cuánto cupo le queda a agua?',
  '¿Qué alertas siguen abiertas?',
  '¿Qué facturas están retenidas y por qué?',
];

const ESTADOS: Record<EstadoVoz, string> = {
  apagada: '',
  conectando: 'Conectando…',
  escucha: 'Te escucho',
  piensa: 'Consultando…',
  habla: 'Respondiendo',
};

/** Botón fijo y cajón lateral con el chat y el modo voz del asistente. */
@Component({
  selector: 'app-asistente',
  imports: [Onda],
  templateUrl: './asistente-panel.html',
  styleUrl: './asistente-panel.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AsistentePanel implements OnDestroy {
  readonly asistente = inject(AsistenteService);
  readonly voz = new VozAsistente(this.asistente);

  readonly rol = rol;
  readonly motivos = MOTIVOS;
  readonly sugerencias = SUGERENCIAS;
  readonly abierto = signal(false);
  readonly borrador = signal('');

  /** Sin config (la API no respondió) se deja intentar igual; con `ia: false`, no. */
  readonly sinIa = computed(() => this.asistente.config()?.ia === false);
  readonly puedeEscribir = computed(() => !this.sinIa() && !this.asistente.escribiendo());
  /** Espera a saber si hay ElevenLabs para no arrancar con el motor equivocado. */
  readonly puedeHablar = computed(() =>
    !this.sinIa() && !!navigator.mediaDevices?.getUserMedia && (!!this.asistente.config() || !!this.asistente.errorConfig()));
  readonly motor = computed(() => {
    const motor = this.voz.motor();
    return motor ? NOMBRE_MOTOR[motor] : '';
  });
  readonly textoEstado = computed(() => ESTADOS[this.voz.estado()]);
  readonly nivel = (): number => this.voz.nivel();

  private readonly cajon = viewChild.required<ElementRef<HTMLDialogElement>>('cajon');
  private readonly chat = viewChild.required<ElementRef<HTMLElement>>('chat');
  private callada = false;

  constructor() {
    // El chat baja solo con cada mensaje nuevo.
    afterRenderEffect(() => {
      this.asistente.mensajes();
      this.asistente.escribiendo();
      this.voz.parcial();
      const chat = this.chat().nativeElement;
      chat.scrollTop = chat.scrollHeight;
    });
  }

  ngOnDestroy(): void {
    this.voz.detener();
  }

  abrir(): void {
    this.cajon().nativeElement.showModal();
    this.abierto.set(true);
    void this.asistente.cargarConfig();
  }

  cerrar(): void {
    this.cajon().nativeElement.close();
  }

  /** Al cerrarse por cualquier vía (botón, Esc o fondo) se apaga la voz y se suelta el micrófono. */
  alCerrar(): void {
    this.voz.detener();
    this.abierto.set(false);
  }

  /** Esc primero calla al asistente; solo si no estaba hablando cierra el cajón. */
  alEscape(evento: Event): void {
    if (this.voz.callar()) {
      this.callada = true;
      evento.preventDefault();
      evento.stopPropagation();
    }
  }

  alCancelar(evento: Event): void {
    if (this.callada) {
      evento.preventDefault();
    }
    this.callada = false;
  }

  /** Un clic en el fondo oscuro (fuera del cajón) lo cierra. */
  alClic(evento: MouseEvent): void {
    if (evento.target === this.cajon().nativeElement) {
      this.cerrar();
    }
  }

  async enviar(evento?: Event, texto = this.borrador()): Promise<void> {
    evento?.preventDefault();
    const pregunta = texto.trim();
    if (!pregunta || !this.puedeEscribir()) {
      return;
    }
    this.borrador.set('');
    await this.asistente.preguntar(pregunta, 'web');
  }

  /** Enter envía; Shift+Enter hace salto de línea. */
  alEnter(evento: Event): void {
    const tecla = evento as KeyboardEvent;
    if (!tecla.shiftKey && !tecla.isComposing) {
      void this.enviar(evento);
    }
  }

  /** Sin esperas antes de iniciar: el navegador solo abre el audio dentro del toque. */
  hablar(): void {
    void this.voz.iniciar(this.asistente.config());
  }

  terminarVoz(): void {
    this.voz.detener();
  }

  nueva(): void {
    this.voz.detener();
    this.asistente.nueva();
    this.borrador.set('');
  }
}
