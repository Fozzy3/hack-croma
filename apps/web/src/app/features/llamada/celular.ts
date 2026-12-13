import { ChangeDetectionStrategy, Component, OnDestroy, computed, effect, inject, input, output, signal } from '@angular/core';

import { faviconEnLlamada } from '../../core/favicon';
import type { Conversation } from '@elevenlabs/client';

import { Api, apiError, rol } from '../../core/api';
import { Ciudadania } from '../ciudadania/ciudadania';
import { Gasto } from '../../core/gasto';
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
 * El celular de la demo: se toca Llamar y conversa el asistente de voz. El asistente solo anota la respuesta;
 * si el pago sigue o se frena lo decide el back.
 */
@Component({
  selector: 'app-celular',
  templateUrl: './celular.html',
  styleUrl: './celular.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Celular implements OnDestroy {
  private readonly api = inject(Api);
  private readonly gasto = inject(Gasto);
  private readonly ciudadania = inject(Ciudadania);
  private conPase = false;

  readonly factura = input.required<number>();
  readonly item = input('');
  /** Al colgar: el id de la llamada, si alcanzaron a contestarla. */
  readonly colgada = output<number | null>();

  readonly fase = signal<'inicio' | 'hablando'>('inicio');
  private readonly favicon = effect(() => faviconEnLlamada(this.fase() === 'hablando'));
  readonly llamada = signal<Entrante | null>(null);
  readonly voz = signal<'no' | 'conectando' | 'escucha' | 'habla'>('no');
  readonly aviso = signal('');
  readonly guardando = signal(false);

  private readonly segundos = signal(0);
  private reloj = 0;
  readonly tiempo = computed(() => `${Math.floor(this.segundos() / 60)}:${String(this.segundos() % 60).padStart(2, '0')}`);
  /** Alto de cada barra de la onda. */
  readonly barras = [.3, .5, .42, .75, .6, 1, .7, .9, .55, .95, .65, .8, .45, .6, .35, .28];
  private readonly nombre = 'Marta';
  private respondida = false;
  private sesion: Conversation | null = null;
  private dispositivo: VozDispositivo | null = null;

  ngOnDestroy(): void {
    faviconEnLlamada(false);
    clearInterval(this.reloj);
    this.fase.set('inicio');
    void this.sesion?.endSession();
    this.dispositivo?.colgar();
  }

  /** Contesta si está sonando; si no, la lanza. */
  async llamar(): Promise<void> {
    const factura = this.factura();
    this.aviso.set('');
    this.llamada.set(null);
    this.respondida = false;
    this.fase.set('hablando');
    this.voz.set('conectando');
    clearInterval(this.reloj);
    this.segundos.set(0);
    this.reloj = window.setInterval(() => this.segundos.update((s) => s + 1), 1000);
    void navigator.wakeLock?.request('screen').catch(() => undefined);
    let falla = 'La llamada ya no está pendiente.';
    try {
      let entrante = await this.sonando(factura);
      if (!entrante && this.fase() === 'hablando') {
        rol.set('supervisor');   // la ronda la lanza el supervisor, y así queda en la auditoría
        await this.api.post(`/facturas/${factura}/llamadas`, {});
        entrante = await this.sonando(factura);
        void this.gasto.cargarLlamadas().catch(() => undefined);   // quien mira ve a las otras familias mientras habla
      }
      if (this.fase() !== 'hablando') return;   // colgó mientras conectaba
      if (entrante) {
        this.llamada.set(entrante);
        await this.contestar(entrante);
        return;
      }
    } catch (err) {
      falla = `No se pudo llamar: ${apiError(err)}.`;
    }
    clearInterval(this.reloj);
    this.voz.set('no');
    this.fase.set('inicio');
    this.aviso.set(falla);
  }

  private sonando(factura: number): Promise<Entrante | null> {
    return this.api.get<Entrante | null>('/llamadas/entrante', { factura });
  }

  private async contestar(llamada: Entrante): Promise<void> {
    try {
      // Antes de conectar: pedir el permiso no debe gastar la espera de la voz.
      const microfono = await navigator.mediaDevices.getUserMedia({ audio: true });
      microfono.getTracks().forEach((pista) => pista.stop());
    } catch {
      this.aviso.set('Sin micrófono: contesta en la pantalla.');
    }
    if (this.fase() !== 'hablando') return;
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
          void (caida && !this.respondida ? this.conDispositivo(llamada) : this.seguir());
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
      // Si no le llegó, sigue la conversación sobre qué puede hacer; si no, se despide igual para todos.
      if (this.conPase) await this.ciudadania.conversar(voz);
      else await voz.despedir();
      this.terminar();
    } else {
      this.voz.set('no');
    }
  }

  /** El agente ya colgó. Si no le llegó, las rutas las cuenta el celular, que es quien puede abrir el caso. */
  private async seguir(): Promise<void> {
    if (this.conPase && this.respondida) {
      const voz = this.dispositivo = new VozDispositivo((modo) => this.voz.set(modo));
      await this.ciudadania.conversar(voz);
      if (this.dispositivo !== voz) return;   // colgó mientras hablaban
    }
    this.terminar();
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
      const r = await this.api.post<{ pase?: string } | null>(`/llamadas/${this.llamada()?.id}/respuesta`, dicho);
      this.respondida = true;
      this.conPase = !!r?.pase;
      if (r?.pase) this.ciudadania.iniciar({ factura: this.factura(), pase: r.pase, hechos: this.hechos(dicho) });
      return true;
    } catch (err) {
      this.aviso.set(`${apiError(err)}.`);
      return false;
    } finally {
      this.guardando.set(false);
    }
  }

  /** Lo que contó en la llamada, para el borrador. Lo puede cambiar antes de abrir el caso. */
  private hechos(dicho: Dicho): string {
    const { item, unidad } = this.llamada()!;
    return dicho.cantidad ? `En la llamada de verificación dije que me llegaron ${dicho.cantidad} ${unidad} de «${item}», menos de lo que me correspondía.`
      : `En la llamada de verificación dije que no me llegó «${item}».`;
  }

  colgar(): void {
    const sesion = this.sesion;
    this.terminar();
    void sesion?.endSession();
  }

  /** Sin respuesta la llamada sigue pendiente: se retoma con «Llamar». */
  private terminar(): void {
    if (this.fase() !== 'hablando') {
      return;
    }
    clearInterval(this.reloj);
    this.sesion = null;
    this.dispositivo?.colgar();
    this.dispositivo = null;
    this.voz.set('no');
    this.fase.set('inicio');
    this.aviso.set(this.respondida ? 'Respuesta registrada.' : 'Quedó sin respuesta.');
    const contestada = this.respondida ? (this.llamada()?.id ?? null) : null;
    this.respondida = false;
    this.colgada.emit(contestada);
  }
}
