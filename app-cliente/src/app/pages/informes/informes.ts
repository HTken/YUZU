import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';

import { normalizar } from '../../core/formato';
import { InformeVentas, InformesApi, csvVentas, descargarCsv, dinero } from '../../core/informes.api';
import { CATEGORIAS, Categoria, REPORTES } from './catalogo';
import { FiltroPeriodo } from './filtro-periodo';
import { PeriodoElegido } from './periodo-elegido';

/**
 * Informes (solo el administrador): las cifras del periodo y el catálogo de informes por categorías, con buscador.
 * Los días son días de Lima.
 */
@Component({
  selector: 'app-informes',
  imports: [RouterLink, FiltroPeriodo],
  templateUrl: './informes.html',
  styleUrl: './informes-panel.css',
})
export class Informes {
  private readonly api = inject(InformesApi);
  protected readonly periodo = inject(PeriodoElegido);

  protected readonly dinero = dinero;
  protected readonly categorias = CATEGORIAS.map((c) => ({
    ...c,
    cantidad: REPORTES.filter((r) => r.categoria === c.id).length,
  }));
  protected readonly total = REPORTES.length;

  protected readonly categoria = signal<Categoria | 'todos'>('todos');
  protected readonly busqueda = signal('');

  protected readonly secciones = computed(() => {
    const texto = normalizar(this.busqueda());
    const categoria = this.categoria();
    return CATEGORIAS.filter((c) => categoria === 'todos' || c.id === categoria)
      .map((c) => ({
        ...c,
        reportes: REPORTES.filter(
          (r) => r.categoria === c.id && (!texto || normalizar(`${r.titulo} ${r.detalle} ${r.claves}`).includes(texto)),
        ),
      }))
      .filter((c) => c.reportes.length > 0);
  });

  /** "Insumos" y "Caja y equipo" van lado a lado; si solo queda una de las dos, ocupa todo el ancho. */
  protected readonly unaSolaAngosta = computed(
    () => this.secciones().filter((s) => s.id === 'insumos' || s.id === 'caja').length === 1,
  );

  protected readonly ventas = signal<InformeVentas | null>(null);
  protected readonly cargando = signal(false);
  protected readonly error = signal('');
  /** Para ignorar la respuesta de una consulta vieja si mientras tanto se pidió otro periodo. */
  private secuencia = 0;

  constructor() {
    this.periodo.refrescar();
    effect(() => {
      this.periodo.rango();
      this.periodo.todas();
      untracked(() => this.cargar());
    });
  }

  protected cargar(): void {
    const mia = ++this.secuencia;
    const { desde, hasta } = this.periodo.rango();
    this.cargando.set(true);
    this.error.set('');
    this.api.ventas(desde, hasta, this.periodo.todas()).subscribe({
      next: (informe) => {
        if (mia !== this.secuencia) {
          return;
        }
        this.ventas.set(informe);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        if (mia !== this.secuencia) {
          return;
        }
        // Si falló, no se dejan a la vista los números de otro periodo.
        this.ventas.set(null);
        this.cargando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo cargar el resumen. Revisa tu conexión e inténtalo de nuevo.');
      },
    });
  }

  /** El resumen de ventas del periodo (por día, forma de pago y producto) en un archivo. */
  protected exportar(): void {
    const v = this.ventas();
    if (v) {
      const prefijo = this.periodo.todas() ? 'ventas_todas_las_sucursales' : 'ventas';
      descargarCsv(`${prefijo}_${v.desde}_a_${v.hasta}.csv`, csvVentas(v));
    }
  }
}
