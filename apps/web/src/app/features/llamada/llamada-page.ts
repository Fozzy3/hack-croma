import { ActivatedRoute, Router } from '@angular/router';
import { ChangeDetectionStrategy, Component, OnDestroy, computed, inject, signal } from '@angular/core';
import type { Conversation } from '@elevenlabs/client';

import { Api, apiError } from '../../core/api';
import { abrirTour } from '../../core/guia';
import { yo } from '../../core/sesion';
import { Vivo, enVivo } from '../../core/vivo';
import { VerificacionPanel } from './verificacion-panel';
import { CotejoPanel } from './cotejo-panel';
import { DenunciaAsistida } from './denuncia-asistida';
import { Dicho, Pregunta, VozDispositivo } from './voz-dispositivo';

/** Sin lo esperado: el celular de quien contesta nunca sabe cuántos debían llegar. */
interface Entrante extends Pregunta {
  id: number;
  /** Id del agente de ElevenLabs, si está prendido; vacío = habla el propio celular. */
  agente: string;
}

/** Lo que se espera a ElevenLabs antes de seguir con la voz del celular. */
const ESPERA_VOZ = 8000;

/**
 * El celular de la demo: suena como una llamada y conversa el asistente de voz. El asistente
 * solo anota la respuesta; si el pago sigue o se frena lo decide el back.
 */
@Component({
  selector: 'app-llamada-page',
  imports: [VerificacionPanel, CotejoPanel, DenunciaAsistida],
  templateUrl: './llamada-page.html',
  styleUrl: './llamada-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LlamadaPage implements OnDestroy {
  private readonly api = inject(Api);
  private readonly router = inject(Router);

  /**
   * Desde el aviso del app («Contestar aquí») se llega con `?contestar=<id>`: el toque ya pasó,
   * así que se contesta directo, sin la pantalla de «Esperar llamada».
   */
  constructor() {
    const id = Number(inject(ActivatedRoute).snapshot.queryParamMap.get('contestar'));
    if (id) void this.contestarDirecto(id);
  }

  readonly demo = computed(() => !!yo()?.demo);
  readonly fase = signal<'inicio' | 'esperando' | 'sonando' | 'hablando'>('inicio');
  readonly llamada = signal<Entrante | null>(null);
  readonly voz = signal<'no' | 'conectando' | 'escucha' | 'habla'>('no');
  readonly aviso = signal('');
  readonly guardando = signal(false);
  /** La última llamada contestada aquí: si no llegó lo facturado, se ofrece la denuncia asistida. */
  readonly contestada = signal<number | null>(null);

  private nombre = '';
  private respondida = false;
  private sesion: Conversation | null = null;
  private dispositivo: VozDispositivo | null = null;
  private audio: AudioContext | null = null;
  private reloj = 0;
  private readonly vivo = inject(Vivo);
  /** La llamada entra apenas la API lo avisa por /vivo; la consulta periódica queda de respaldo. */
  private readonly enVivo = enVivo(['llamadas'], () => this.buscar(false));

  ngOnDestroy(): void {
    this.fase.set('inicio');
    clearTimeout(this.reloj);
    void this.sesion?.endSession();
    this.dispositivo?.colgar();
    void this.audio?.close();
  }

  private async contestarDirecto(id: number): Promise<void> {
    this.nombre = 'Marta';
    this.audio ??= new AudioContext();
    void this.audio.resume();
    try {
      const entrante = await this.api.get<Entrante | null>('/llamadas/entrante');
      if (entrante && entrante.id === id) {
        this.llamada.set(entrante);
        await this.contestar();
        return;
      }
      this.aviso.set('Esa llamada ya no está sonando.');
    } catch (err) {
      this.aviso.set(`Sin conexión con el sistema: ${apiError(err)}.`);
    }
  }

  /** Nadie llama solo: lleva a donde se lanza la llamada. En la demo, al paso del tour. */
  aLlamar(): void {
    if (this.demo()) abrirTour('llamar');
    else void this.router.navigate(['/facturas']);
  }

  /** El navegador solo deja sonar y usar el micrófono después de un toque. */
  async esperar(evento: Event): Promise<void> {
    evento.preventDefault();
    this.nombre = String(new FormData(evento.currentTarget as HTMLFormElement).get('nombre')).trim();
    this.aviso.set('');
    this.contestada.set(null);
    this.audio ??= new AudioContext();
    void this.audio.resume();
    void navigator.wakeLock?.request('screen').catch(() => undefined);
    try {
      const microfono = await navigator.mediaDevices.getUserMedia({ audio: true });
      microfono.getTracks().forEach((pista) => pista.stop());
    } catch {
      this.aviso.set('Sin permiso de micrófono, la llamada se contesta con botones.');
    }
    this.fase.set('esperando');
    void this.buscar();
  }

  private async buscar(seguir = true): Promise<void> {
    if (this.fase() !== 'esperando') {
      return;
    }
    try {
      const entrante = await this.api.get<Entrante | null>('/llamadas/entrante');
      if (entrante && this.fase() === 'esperando') {
        this.llamada.set(entrante);
        this.fase.set('sonando');
        this.timbrar();
        return;
      }
    } catch (err) {
      this.aviso.set(`Sin conexión con el sistema: ${apiError(err)}. Sigue intentando.`);
    }
    if (seguir) {
      // Cada 2 s solo si /vivo no está conectado; si lo está, una vez por minuto por si acaso.
      this.reloj = window.setTimeout(() => void this.buscar(), this.vivo.estado() === 'en-vivo' ? 60_000 : 2000);
    }
  }

  /** Dos tonos de un segundo cada tres, como un teléfono. */
  private timbrar(): void {
    if (this.fase() !== 'sonando' || !this.audio) {
      return;
    }
    const volumen = this.audio.createGain();
    volumen.gain.value = 0.15;
    volumen.connect(this.audio.destination);
    for (const tono of [440, 480]) {
      const oscilador = this.audio.createOscillator();
      oscilador.frequency.value = tono;
      oscilador.connect(volumen);
      oscilador.start();
      oscilador.stop(this.audio.currentTime + 1);
    }
    navigator.vibrate?.(1000);
    this.reloj = window.setTimeout(() => this.timbrar(), 3000);
  }

  async contestar(): Promise<void> {
    const llamada = this.llamada()!;
    clearTimeout(this.reloj);
    navigator.vibrate?.(0);
    this.respondida = false;
    this.aviso.set('');
    this.fase.set('hablando');
    this.voz.set('conectando');
    if (!llamada.agente || !(await this.conElevenLabs(llamada))) {
      await this.conDispositivo(llamada);
    }
  }

  /** False si no respondió a tiempo: la llamada sigue con la voz del celular. */
  private async conElevenLabs(llamada: Entrante): Promise<boolean> {
    let vigente = true;
    let conectada = 0;
    try {
      const { Conversation } = await import('@elevenlabs/client');
      const inicio = Conversation.startSession({
        agentId: llamada.agente,
        connectionType: 'webrtc',
        dynamicVariables: {
          nombre: this.nombre, item: llamada.item, municipio: llamada.municipio, unidad: llamada.unidad,
          atributo: llamada.atributoTipo ?? 'ninguno',
        },
        clientTools: {
          // La cantidad manda: el back la compara con la factura. `respuesta` queda para «no_sabe».
          registrar_respuesta: async ({ respuesta, cantidad, atributo }: { respuesta?: string; cantidad?: number | string; atributo?: string }) =>
            (await this.guardar({
              ...(respuesta ? { respuesta: respuesta as Dicho['respuesta'] } : {}),
              ...(cantidad !== undefined && cantidad !== '' && !Number.isNaN(Number(cantidad)) ? { cantidad: Number(cantidad) } : {}),
              ...(atributo ? { atributo } : {}),
            })) ? 'Quedó registrada.' : `No se guardó: ${this.aviso()}`,
        },
        onModeChange: ({ mode }) => vigente && this.voz.set(mode === 'speaking' ? 'habla' : 'escucha'),
        onDisconnect: ({ reason }) => {
          if (!vigente || !this.sesion) {
            return;
          }
          this.sesion = null;
          // Se cayó, o cortó apenas conectó, como al agotarse los minutos: sigue el celular.
          const caida = reason === 'error' || Date.now() - conectada < 5000;
          void (caida && !this.respondida ? this.conDispositivo(llamada) : this.terminar());
        },
      });
      // Si conecta tarde, se cierra para no gastar minutos ni hablar encima.
      inicio.then((sesion) => !vigente && void sesion.endSession(), () => undefined);
      const sesion = await Promise.race([inicio, new Promise<null>((listo) => setTimeout(listo, ESPERA_VOZ, null))]);
      if (sesion && this.fase() === 'hablando') {
        this.sesion = sesion;
        conectada = Date.now();
        return true;
      }
    } catch {
      // Sin minutos, sin red o agente mal configurado: sigue la voz del celular.
    }
    vigente = false;
    return false;
  }

  private async conDispositivo(llamada: Entrante): Promise<void> {
    if (this.fase() !== 'hablando') {
      return;
    }
    const voz = new VozDispositivo((modo) => this.voz.set(modo));
    this.dispositivo = voz;
    const dicho = await voz.preguntar(this.nombre, llamada);
    if (this.dispositivo !== voz) {
      return;   // colgó o contestó con los botones
    }
    if (dicho && (await this.guardar(dicho))) {
      await voz.despedir();
      this.terminar();
    } else {
      this.voz.set('no');
    }
  }

  /** Con los botones: «No sé» o «No llegó nada». */
  async responder(dicho: Dicho): Promise<void> {
    if (await this.guardar(dicho)) {
      this.colgar();
    }
  }

  /** Con el formulario: cuántos llegaron y, si se pregunta, el atributo. */
  reportar(evento: Event): Promise<void> {
    evento.preventDefault();
    const datos = new FormData(evento.currentTarget as HTMLFormElement);
    const atributo = String(datos.get('atributo') ?? '').trim();
    return this.responder({ cantidad: Number(datos.get('cantidad')), ...(atributo ? { atributo } : {}) });
  }

  private async guardar(dicho: Dicho): Promise<boolean> {
    this.guardando.set(true);
    try {
      await this.api.post(`/llamadas/${this.llamada()?.id}/respuesta`, dicho);
      this.respondida = true;
      this.contestada.set(this.llamada()?.id ?? null);
      return true;
    } catch (err) {
      this.aviso.set(`${apiError(err)}.`);
      return false;
    } finally {
      this.guardando.set(false);
    }
  }

  colgar(): void {
    const sesion = this.sesion;
    this.terminar();
    void sesion?.endSession();
  }

  /** Sin respuesta la llamada sigue pendiente: vuelve a sonar al tocar «Esperar llamada». */
  private terminar(): void {
    if (this.fase() !== 'hablando' && this.fase() !== 'sonando') {
      return;
    }
    clearTimeout(this.reloj);
    navigator.vibrate?.(0);
    this.sesion = null;
    this.dispositivo?.colgar();
    this.dispositivo = null;
    this.voz.set('no');
    this.fase.set('inicio');
    this.aviso.set(this.respondida ? 'Gracias. Tu respuesta quedó registrada.' : 'La llamada terminó sin respuesta y sigue pendiente.');
    this.respondida = false;
  }
}
