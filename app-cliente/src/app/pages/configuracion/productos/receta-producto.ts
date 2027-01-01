import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { forkJoin, of } from 'rxjs';

import { aNumero } from '../../../core/formato';
import {
  CategoriaInsumo,
  Insumo,
  InventarioApi,
  LineaRecetaDatos,
  MAXIMO_LINEAS_RECETA,
  PATRON_RECETA,
  abreviatura,
} from '../../../core/inventario.api';

interface LineaEditable {
  insumoId: number;
  cantidad: string;
}

/** Lo que hay que guardar de la receta junto con el producto. */
export interface RecetaPorGuardar {
  lineas: LineaRecetaDatos[];
  descuentaInventario: boolean;
}

const CANTIDAD_MALA = 'un número mayor a 0 (hasta 5 enteros y 3 decimales)';

/** La mitad derecha de la ventana del producto: qué insumos gasta, cuánto cuesta y qué margen deja. */
@Component({
  selector: 'app-receta-producto',
  imports: [RouterLink],
  templateUrl: './receta-producto.html',
  styleUrl: './receta-producto.css',
})
export class RecetaProducto {
  private readonly api = inject(InventarioApi);

  /** Los precios de venta escritos (más de uno si cambia según el día), para calcular el margen. */
  readonly precios = input<number[]>([]);

  protected readonly abreviatura = abreviatura;

  protected readonly estado = signal<'CARGANDO' | 'LISTA' | 'ERROR'>('CARGANDO');
  protected readonly mensajeCarga = signal('');
  protected readonly descontar = signal(true);
  readonly lineas = signal<LineaEditable[]>([]);
  protected readonly insumos = signal<Insumo[]>([]);
  private readonly categorias = signal<CategoriaInsumo[]>([]);
  private readonly costos = signal<ReadonlyMap<number, number>>(new Map());
  private readonly mermas = signal<ReadonlyMap<number, number>>(new Map());

  /** La fila de abajo, para agregar un insumo. */
  protected readonly nuevoInsumo = signal<number | null>(null);
  protected readonly nuevaCantidad = signal('');
  protected readonly error = signal('');

  private productoId: number | null = null;
  /** Lo que había al abrir, para no guardar si no se tocó nada. */
  private original = '';
  private pedido = 0;

  /** Se llama cada vez que se abre la ventana. null = producto nuevo. */
  abrir(productoId: number | null): void {
    this.productoId = productoId;
    this.lineas.set([]);
    this.descontar.set(true);
    this.limpiarFila();
    this.cargar();
  }

  protected cargar(): void {
    const este = ++this.pedido;
    this.estado.set('CARGANDO');
    forkJoin({
      insumos: this.api.insumos(),
      categorias: this.api.categorias(),
      costos: this.api.costos(),
      receta: this.productoId === null ? of(null) : this.api.receta(this.productoId),
    }).subscribe({
      next: ({ insumos, categorias, costos, receta }) => {
        // Si mientras tanto se abrió otro producto, esta respuesta ya no corresponde.
        if (este !== this.pedido) {
          return;
        }
        this.insumos.set(insumos);
        this.categorias.set(categorias);
        this.costos.set(new Map(costos.map((c) => [c.insumoId, c.costoReal])));
        this.mermas.set(new Map(costos.map((c) => [c.insumoId, c.mermaPct])));
        const lineas = receta?.lineas.map((l) => ({ insumoId: l.insumoId, cantidad: String(l.cantidad) })) ?? [];
        this.lineas.set(lineas);
        this.descontar.set(receta?.descuentaInventario ?? true);
        this.original = this.huella(this.datos(lineas));
        this.estado.set('LISTA');
      },
      error: (e: HttpErrorResponse) => {
        if (este === this.pedido) {
          this.mensajeCarga.set(e.error?.mensaje ?? 'No se pudo cargar la receta.');
          this.estado.set('ERROR');
        }
      },
    });
  }

  /**
   * Lo que hay que guardar: null = hay algo mal (ya se muestra el mensaje); undefined = la receta no cambió (o no se
   * pudo cargar, y entonces no se toca).
   */
  paraGuardar(): RecetaPorGuardar | null | undefined {
    if (this.estado() !== 'LISTA') {
      return undefined;
    }
    // Si quedó un insumo elegido abajo sin tocar "Agregar", también cuenta.
    if ((this.nuevoInsumo() !== null || this.nuevaCantidad().trim() !== '') && !this.agregar()) {
      return null;
    }
    const mala = this.lineas().find((l) => !this.cantidadValida(l.cantidad));
    if (mala) {
      this.error.set(`Revisa la cantidad de ${this.insumo(mala.insumoId)?.nombre ?? 'un insumo'}: ${CANTIDAD_MALA}.`);
      return null;
    }
    const datos = this.datos(this.lineas());
    return this.huella(datos) === this.original ? undefined : datos;
  }

  // ------------------------------------------------------------------ cuentas

  private cantidadValida(texto: string): boolean {
    return PATRON_RECETA.test(texto.trim()) && aNumero(texto.trim()) > 0;
  }

  protected insumo(id: number): Insumo | undefined {
    return this.insumos().find((i) => i.id === id);
  }

  protected unidad(id: number | null): string {
    const insumo = id === null ? undefined : this.insumo(id);
    return insumo ? abreviatura(insumo.unidad) : '';
  }

  protected costoUnitario(id: number): number | null {
    return this.costos().get(id) ?? null;
  }

  protected merma(id: number): number {
    return this.mermas().get(id) ?? 0;
  }

  protected costoLinea(l: LineaEditable): number | null {
    const unitario = this.costoUnitario(l.insumoId);
    return unitario === null || !this.cantidadValida(l.cantidad) ? null : unitario * aNumero(l.cantidad.trim());
  }

  /** null si no hay insumos o a alguno le falta el precio o la cantidad. */
  protected readonly costo = computed(() => {
    const costos = this.lineas().map((l) => this.costoLinea(l));
    return costos.length === 0 || costos.includes(null) ? null : costos.reduce<number>((s, c) => s + (c as number), 0);
  });

  /** El margen más bajo y el más alto entre los precios. */
  protected readonly margen = computed(() => {
    const costo = this.costo();
    const margenes = costo === null ? [] : this.precios().map((p) => ((p - costo) / p) * 100);
    return margenes.length === 0 ? null : { menor: Math.min(...margenes), mayor: Math.max(...margenes) };
  });

  protected textoMargen(m: { menor: number; mayor: number }): string {
    const menor = m.menor.toFixed(1);
    const mayor = m.mayor.toFixed(1);
    return menor === mayor ? `${menor} %` : `${menor} – ${mayor} %`;
  }

  protected readonly sinPrecio = computed(() =>
    this.lineas()
      .filter((l) => this.costoUnitario(l.insumoId) === null)
      .map((l) => this.insumo(l.insumoId)?.nombre ?? '')
      .join(', '),
  );

  /** Los precios muy chicos (por gramo o mililitro) llevan más decimales. */
  protected soles(monto: number, unitario = false): string {
    return `S/ ${monto.toFixed(unitario && monto > 0 && monto < 0.1 ? 4 : 2)}`;
  }

  // ------------------------------------------------------------------ cambios

  /** Lo que se puede agregar: los insumos activos que todavía no están, agrupados por su categoría. */
  protected readonly grupos = computed(() => {
    const usados = new Set(this.lineas().map((l) => l.insumoId));
    const libres = this.insumos().filter((i) => i.activo && !usados.has(i.id));
    if (this.categorias().length === 0) {
      return libres.length > 0 ? [{ nombre: '', insumos: libres }] : [];
    }
    return [
      ...this.categorias().map((c) => ({ nombre: c.nombre, insumos: libres.filter((i) => i.categoriaId === c.id) })),
      { nombre: 'Sin categoría', insumos: libres.filter((i) => i.categoriaId === null) },
    ].filter((g) => g.insumos.length > 0);
  });

  protected textoOpcion(i: Insumo): string {
    const costo = this.costoUnitario(i.id);
    const unidad = abreviatura(i.unidad);
    return costo === null ? `${i.nombre} (${unidad})` : `${i.nombre} (${this.soles(costo, true)} / ${unidad})`;
  }

  protected cambiarDescontar(valor: boolean): void {
    this.descontar.set(valor);
  }

  protected elegirNuevo(valor: string): void {
    this.nuevoInsumo.set(valor === '' ? null : Number(valor));
    this.error.set('');
  }

  protected escribirNueva(texto: string): void {
    this.nuevaCantidad.set(texto);
    this.error.set('');
  }

  protected escribirCantidad(insumoId: number, texto: string): void {
    this.lineas.update((lista) => lista.map((l) => (l.insumoId === insumoId ? { ...l, cantidad: texto } : l)));
    this.error.set('');
  }

  protected quitar(insumoId: number): void {
    this.lineas.update((lista) => lista.filter((l) => l.insumoId !== insumoId));
    this.error.set('');
  }

  protected agregar(): boolean {
    const id = this.nuevoInsumo();
    const cantidad = this.nuevaCantidad().trim();
    if (id === null) {
      this.error.set('Elige el insumo que quieres agregar.');
      return false;
    }
    if (!this.cantidadValida(cantidad)) {
      this.error.set(`Escribe cuánto gasta una unidad del producto: ${CANTIDAD_MALA}.`);
      return false;
    }
    if (this.lineas().length >= MAXIMO_LINEAS_RECETA) {
      this.error.set(`Una receta puede tener hasta ${MAXIMO_LINEAS_RECETA} insumos.`);
      return false;
    }
    this.lineas.update((lista) => [...lista, { insumoId: id, cantidad }]);
    this.limpiarFila();
    return true;
  }

  private limpiarFila(): void {
    this.nuevoInsumo.set(null);
    this.nuevaCantidad.set('');
    this.error.set('');
  }

  private datos(lineas: LineaEditable[]): RecetaPorGuardar {
    return {
      lineas: lineas.map((l) => ({ insumoId: l.insumoId, cantidad: aNumero(l.cantidad.trim()) })),
      descuentaInventario: this.descontar(),
    };
  }

  private huella(datos: RecetaPorGuardar): string {
    return JSON.stringify(datos);
  }
}
