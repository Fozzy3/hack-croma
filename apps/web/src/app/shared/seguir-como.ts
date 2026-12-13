import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

import { rol } from '../core/api';
import { PERFILES } from '../core/perfiles';

/** La acción es de otro cargo: se cambia aquí, sin ir al menú. Con el cargo correcto no se muestra. */
@Component({
  selector: 'app-seguir-como',
  template: `@if (cargo() !== actual()) { <button type="button" (click)="actual.set(cargo())">Seguir como {{ nombre() }}</button> }`,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SeguirComo {
  readonly cargo = input.required<string>();
  readonly actual = rol;
  readonly nombre = computed(() => PERFILES[this.cargo()].nombre.toLowerCase());
}
