import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { normalizar } from '../../core/formato';
import { InformesApi, descargarCsv } from '../../core/informes.api';
import { rotuloRango } from '../../core/periodo';
import { REPORTES } from './catalogo';
import { FiltroPeriodo } from './filtro-periodo';
import { csvHoja } from './hoja';
import { PeriodoElegido } from './periodo-elegido';

/** Filas que se muestran de entrada en una tabla larga, y cuántas más con cada "Ver más". */
const FILAS = 50;
const FILAS_MAS = 200;
/** Desde cuántas filas aparece el buscador de la tabla. */
const FILAS_PARA_BUSCAR = 8;

/** Un informe (cualquiera del catálogo): sus cifras, sus tablas y su CSV, con el periodo elegido. */
@Component({
  selector: 'app-informe',
  imports: [RouterLink, FiltroPeriodo],
  templateUrl: './informe.html',
  styleUrl: './informe.css',
})
export class Informe {
  private readonly api = inject(InformesApi);
  protected readonly periodo = inject(PeriodoElegido);

  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('informe');
  protected readonly reporte = REPORTES.find((r) => r.id === this.id) ?? null;

  protected readonly opcion = signal(this.reporte?.opciones?.[0].valor ?? '');
  private readonly datos = signal<unknown>(null);
  /** El periodo de los datos que se ven (no el que se está pidiendo). */
  private readonly periodoDatos = signal('');
  protected readonly cargando = signal(false);
  protected readonly error = signal('');
  private secuencia = 0;

  protected readonly hoja = computed(() => {
    const datos = this.datos();
    return datos && this.reporte ? this.reporte.armar(datos, this.opcion()) : null;
  });

  private readonly busquedas = signal<Record<number, string>>({});
  private readonly limites = signal<Record<number, number>>({});

  /** Las tablas como se ven: filtradas por lo que se busca y sin pasar del límite. */
  protected readonly tablas = computed(() =>
    (this.hoja()?.tablas ?? []).map((t, i) => {
      const texto = normalizar(this.busquedas()[i] ?? '');
      const encontradas = texto
        ? t.filas.filter((f) => normalizar(f.celdas.map((c) => `${c.texto} ${c.detalle ?? ''}`).join(' ')).includes(texto))
        : t.filas;
      const limite = this.limites()[i] ?? FILAS;
      return {
        ...t,
        conBuscador: t.filas.length > FILAS_PARA_BUSCAR,
        total: t.filas.length,
        filas: encontradas.slice(0, limite),
        ocultas: Math.max(0, encontradas.length - limite),
      };
    }),
  );

  constructor() {
    if (!this.reporte) {
      void inject(Router).navigateByUrl('/informes');
      return;
    }
    this.periodo.refrescar();
    effect(() => {
      this.periodo.rango();
      this.periodo.todas();
      untracked(() => this.cargar());
    });
  }

  protected buscar(tabla: number, texto: string): void {
    this.busquedas.update((b) => ({ ...b, [tabla]: texto }));
  }

  protected verMas(tabla: number): void {
    this.limites.update((l) => ({ ...l, [tabla]: (l[tabla] ?? FILAS) + FILAS_MAS }));
  }

  protected cargar(): void {
    const mia = ++this.secuencia;
    const { desde, hasta } = this.periodo.rango();
    const todas = this.periodo.todas();
    this.cargando.set(true);
    this.error.set('');
    this.reporte!.pedir(this.api, desde, hasta, todas).subscribe({
      next: (datos) => {
        if (mia !== this.secuencia) {
          return;
        }
        this.datos.set(datos);
        this.periodoDatos.set(`${desde}_a_${hasta}${todas ? '_todas_las_sucursales' : ''}`);
        this.limites.set({});
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        if (mia !== this.secuencia) {
          return;
        }
        this.datos.set(null);
        this.cargando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo cargar el informe. Revisa tu conexión e inténtalo de nuevo.');
      },
    });
  }

  protected exportar(): void {
    const hoja = this.hoja();
    if (hoja && this.reporte) {
      const { desde, hasta } = this.periodo.rango();
      descargarCsv(`${this.reporte.id}_${this.periodoDatos()}.csv`, csvHoja(this.reporte.titulo, rotuloRango(desde, hasta), hoja));
    }
  }
}
