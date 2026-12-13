import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

import { rol } from '../core/api';
import { PERFILES } from '../core/perfiles';
import { datosReales } from '../core/sesion';

/**
 * La acción es de otro cargo: en la demo se cambia aquí, sin ir al menú. Con datos reales el cargo es del correo y no se
 * cambia: solo se dice a quién le toca. Con el cargo correcto no se muestra.
 */
@Component({
  selector: 'app-seguir-como',
  template: `@if (cargo() !== actual()) {
    @if (datosReales()) { <p class="muted">Lo hace el {{ nombre() }}, con su correo.</p> }
    @else { <button type="button" (click)="actual.set(cargo())">Seguir como {{ nombre() }}</button> }
  }`,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SeguirComo {
  readonly cargo = input.required<string>();
  readonly actual = rol;
  readonly datosReales = datosReales;
  readonly nombre = computed(() => PERFILES[this.cargo()].nombre.toLowerCase());
}
