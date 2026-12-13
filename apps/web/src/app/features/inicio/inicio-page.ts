import { NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';

import { rol } from '../../core/api';
import { ETAPAS } from '../../core/modulos';
import { PERFILES } from '../../core/perfiles';
import { ElegirContrato, Hilo, MarcaPaso } from '../../shared/hilo';

/** Portada del tablero: cada pantalla con lo que hace, en el orden en que se gasta la ayuda. */
@Component({
  selector: 'app-inicio-page',
  imports: [ElegirContrato, MarcaPaso, NgTemplateOutlet, RouterLink],
  templateUrl: './inicio-page.html',
  styleUrl: './inicio-page.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class InicioPage {
  readonly proceso = ETAPAS.filter((e) => !e.aparte);
  readonly aparte = ETAPAS.filter((e) => e.aparte);
  readonly h = inject(Hilo);
  readonly nombre = (ruta: string) => ETAPAS.flatMap((e) => e.modulos).find((m) => m.ruta === ruta)?.nombre;
  readonly mias = computed(() => new Set(PERFILES[rol()].rutas.map((r) => r.ruta)));

  constructor() {
    void this.h.cargar();
  }
}
