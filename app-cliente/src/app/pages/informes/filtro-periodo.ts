import { Component, computed, inject } from '@angular/core';

import { AuthService } from '../../core/auth.service';
import { ANIO_MAXIMO, ANIO_MINIMO, MAXIMO_DIAS, PRESETS, rotuloRango } from '../../core/periodo';
import { PeriodoElegido } from './periodo-elegido';

/** Las píldoras de sucursal y periodo, arriba del panel y de cada informe. */
@Component({
  selector: 'app-filtro-periodo',
  templateUrl: './filtro-periodo.html',
  styleUrl: './filtro-periodo.css',
})
export class FiltroPeriodo {
  protected readonly periodo = inject(PeriodoElegido);
  protected readonly auth = inject(AuthService);
  protected readonly presets = PRESETS;
  protected readonly maximoDias = MAXIMO_DIAS;
  protected readonly fechaMinima = `${ANIO_MINIMO}-01-01`;
  protected readonly fechaMaxima = `${ANIO_MAXIMO}-12-31`;

  protected readonly rotulo = computed(() => rotuloRango(this.periodo.rango().desde, this.periodo.rango().hasta));
}
