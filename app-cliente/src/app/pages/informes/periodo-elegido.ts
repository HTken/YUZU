import { Injectable, computed, signal } from '@angular/core';

import { PresetPeriodo, Rango, errorDeRango, hoyLima, rangoDe } from '../../core/periodo';

/**
 * El periodo (y de qué sucursales) que se está mirando en Informes. Lo comparten el panel y cada informe, así al entrar
 * a uno se mantiene lo elegido.
 */
@Injectable({ providedIn: 'root' })
export class PeriodoElegido {
  readonly preset = signal<PresetPeriodo>('SIETE');
  /** Lo que se está escribiendo en las fechas del periodo personalizado. */
  readonly desde = signal('');
  readonly hasta = signal('');
  /** El periodo aplicado: al cambiar, las pantallas vuelven a pedir sus datos. */
  readonly rango = signal<Rango>(rangoDe('SIETE', hoyLima()));
  /** Mejora 12: el dueño de varias sucursales puede ver esta sola o todas juntas. */
  readonly todas = signal(false);

  readonly error = computed(() =>
    this.preset() === 'PERSONALIZADO' ? errorDeRango(this.desde(), this.hasta()) : '',
  );

  /** Al volver a entrar a Informes, "Hoy" o "Últimos 7 días" se recalculan (puede haber cambiado el día). */
  refrescar(): void {
    const preset = this.preset();
    if (preset !== 'PERSONALIZADO') {
      this.aplicar(rangoDe(preset, hoyLima()));
    }
  }

  elegir(preset: PresetPeriodo): void {
    this.preset.set(preset);
    if (preset !== 'PERSONALIZADO') {
      this.aplicar(rangoDe(preset, hoyLima()));
    } else if (this.desde() === '' || this.hasta() === '') {
      // Las fechas escritas arrancan con el periodo que se estaba viendo, para ajustarlas desde ahí.
      this.desde.set(this.rango().desde);
      this.hasta.set(this.rango().hasta);
    }
  }

  aplicarPersonalizado(): void {
    if (this.preset() === 'PERSONALIZADO' && errorDeRango(this.desde(), this.hasta()) === '') {
      this.rango.set({ desde: this.desde(), hasta: this.hasta() });
    }
  }

  private aplicar(rango: Rango): void {
    this.desde.set(rango.desde);
    this.hasta.set(rango.hasta);
    const actual = this.rango();
    if (actual.desde !== rango.desde || actual.hasta !== rango.hasta) {
      this.rango.set(rango);
    }
  }
}
