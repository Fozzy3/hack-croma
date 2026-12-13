import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';

import { Api, apiError, rol } from '../../core/api';
import { hoy } from '../../core/formulario';
import { datosReales } from '../../core/sesion';
import { normalizar, seudonimo } from '../../core/seudonimo';
import { cortar } from '../../core/paginas';
import { Paginador } from '../../shared/paginador';
import { Pestana, Pestanas } from '../../shared/pestanas';
import { enVivo } from '../../core/vivo';
import { AlertaAyuda, Lote, Registro, TIPOS, Zona, lugar } from './beneficiarios';

interface Actor {
  id: number;
  nombre: string;
  tipo: string;
}

/**
 * Cada actor (Alcaldía, ONG, cooperante) registra lo que entregó. La cédula se escribe aquí, se
 * convierte en seudónimo en este navegador con la sal que escribe quien opera, y se borra del
 * formulario: a la API solo viaja el seudónimo. La sal vive en memoria mientras la página está abierta.
 */
@Component({
  selector: 'app-entregas-page',
  imports: [DatePipe, Paginador, Pestanas],
  templateUrl: './entregas-page.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    /* Dos por fila como máximo; si sobra uno, ocupa la fila entera. */
    .dos { display: grid; gap: .85rem; grid-template-columns: repeat(auto-fit, minmax(max(12rem, 40%), 1fr)); align-items: end; }
    .dos > :last-child:nth-child(odd) { grid-column: 1 / -1; }
    .registro { grid-template-columns: repeat(auto-fit, minmax(min(100%, 22rem), 1fr)); gap: 1rem 2rem; align-items: start; }
    .demo { flex-wrap: wrap; margin: 1rem 0 0; }
    .huella { font-family: var(--mono); font-size: var(--t-small); word-break: break-all; }
    td small { display: block; color: var(--muted); }
  `,
})
export class EntregasPage implements OnInit {
  private readonly api = inject(Api);

  readonly rol = rol;
  /** Con datos reales no hay demo sintética y las listas vacías lo dicen. */
  readonly datosReales = datosReales;
  readonly tipos = Object.entries(TIPOS);
  readonly lugar = lugar;
  readonly tipoNombre = (t: string): string => TIPOS[t] ?? t;
  readonly hoy = hoy();

  readonly actores = signal<Actor[]>([]);
  readonly zonas = signal<Zona[]>([]);
  readonly alertas = signal<AlertaAyuda[]>([]);
  readonly lotes = signal<Lote[]>([]);
  readonly entregas = signal<Registro[]>([]);
  readonly errorCarga = signal('');

  readonly sal = signal('');
  readonly zonaElegida = signal('');
  readonly otraZona = computed(() => this.zonaElegida() === 'otra');
  readonly cedulasValidas = signal(0);
  readonly cedulasMalas = signal(0);
  readonly enviando = signal(false);
  readonly error = signal('');
  readonly resultado = signal<Lote | null>(null);
  readonly demo = signal('');

  readonly puedeRegistrar = computed(() => this.rol() === 'ordenador' || this.rol() === 'coordinador');

  readonly vista = signal(this.puedeRegistrar() ? 'registrar' : 'entregas');
  readonly pestanas = computed<Pestana[]>(() => [
    { id: 'registrar', nombre: 'Registrar un lote' },
    { id: 'entregas', nombre: 'Últimas entregas' },
    { id: 'duplicadas', nombre: 'Ayuda duplicada', cuenta: this.alertas().length },
    { id: 'lotes', nombre: 'Lotes sellados', cuenta: this.lotes().length },
  ]);
  readonly porPagina = signal(10);
  readonly pagEntregas = signal(1);
  readonly pagLotes = signal(1);
  readonly hojaEntregas = computed(() => cortar(this.entregas(), this.pagEntregas(), this.porPagina()));
  readonly hojaLotes = computed(() => cortar(this.lotes(), this.pagLotes(), this.porPagina()));

  /** En vivo: cuando la API avisa un cambio en estas áreas, se vuelve a pedir en silencio. */
  private readonly enVivo = enVivo(['beneficiarios', 'cupo'], () => this.cargar());

  ngOnInit(): void {
    void this.cargar();
  }

  async cargar(): Promise<void> {
    try {
      const [actores, zonas, alertas, lotes, entregas] = await Promise.all([
        this.api.get<Actor[]>('/actores'),
        this.api.get<Zona[]>('/beneficiarios/zonas'),
        this.api.get<AlertaAyuda[]>('/beneficiarios/alertas'),
        this.api.get<Lote[]>('/beneficiarios/lotes'),
        this.api.get<Registro[]>('/beneficiarios/entregas', { limit: 50 }),
      ]);
      this.actores.set(actores);
      this.zonas.set(zonas);
      this.alertas.set(alertas);
      this.lotes.set(lotes);
      this.entregas.set(entregas);
      this.errorCarga.set('');
    } catch (err) {
      this.errorCarga.set(`No se pudieron leer las entregas: ${apiError(err)}.`);
    }
  }

  contar(texto: string): void {
    const lineas = texto.split('\n').map((l) => l.trim()).filter(Boolean);
    const validas = lineas.filter((l) => normalizar(l) !== null).length;
    this.cedulasValidas.set(validas);
    this.cedulasMalas.set(lineas.length - validas);
  }

  async registrar(evento: Event): Promise<void> {
    evento.preventDefault();
    const form = evento.currentTarget as HTMLFormElement;
    const valor = (nombre: string): string => ((form.elements.namedItem(nombre) as HTMLInputElement | null)?.value ?? '').trim();
    const cajaCedulas = form.elements.namedItem('cedulas') as HTMLTextAreaElement;
    this.error.set('');
    this.resultado.set(null);

    const zona = this.otraZona()
      ? { divipola: valor('divipola'), municipio: valor('municipio'), zona: valor('zona') }
      : this.zonas().find((z) => String(z.id) === this.zonaElegida());
    const lineas = cajaCedulas.value.split('\n').map((l) => l.trim()).filter(Boolean);
    if (!zona) {
      this.error.set('Elige la zona o escribe el municipio.');
      return;
    }
    if (!this.sal()) {
      this.error.set('Falta la sal compartida: pídela a quien coordina la emergencia.');
      return;
    }
    if (!lineas.length || lineas.some((l) => normalizar(l) === null)) {
      this.error.set('Escribe una cédula por línea, solo con números.');
      return;
    }
    this.enviando.set(true);
    try {
      const sal = this.sal();
      const seudonimos = await Promise.all(lineas.map((c) => seudonimo(sal, c)));
      // Desde aquí la cédula ya no se necesita: se borra antes de enviar.
      cajaCedulas.value = '';
      this.contar('');
      const lote = await this.api.post<Lote>('/beneficiarios/entregas', {
        actorId: Number(valor('actor')),
        entregas: seudonimos.map((beneficiario) => ({
          tipo: valor('tipo'), divipola: zona.divipola, municipio: zona.municipio, zona: zona.zona, fecha: valor('fecha'), beneficiario,
        })),
      });
      this.resultado.set(lote);
      await this.cargar();
    } catch (err) {
      this.error.set(err instanceof Error && !('status' in err) ? err.message : apiError(err));
    } finally {
      this.enviando.set(false);
    }
  }

  async cargarDemo(): Promise<void> {
    this.demo.set('');
    try {
      const r = await this.api.post<{ entregas: number; alertas: number; sal: string }>('/beneficiarios/demo', {});
      this.demo.set(`Demo sintética cargada: ${r.entregas} entregas y ${r.alertas} alertas. La sal de la demo es «${r.sal}».`);
      await this.cargar();
    } catch (err) {
      this.demo.set(apiError(err));
    }
  }
}
