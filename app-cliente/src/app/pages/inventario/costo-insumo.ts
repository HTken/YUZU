import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, input, output, signal } from '@angular/core';

import { COMPROBANTES } from '../../core/compras';
import { PATRON_MONTO, aNumero, soles } from '../../core/formato';
import {
  CostoDatos,
  FichaCosto,
  InventarioApi,
  Unidad,
  abreviatura,
  cantidadTexto,
  cantidadValida,
} from '../../core/inventario.api';

const PATRON_MERMA = /^\d{1,2}([.,]\d{1,2})?$/;

/** La mitad derecha de la ficha del insumo: cómo se compra, cuánto cuesta de verdad y en qué platos se usa. */
@Component({
  selector: 'app-costo-insumo',
  templateUrl: './costo-insumo.html',
  styleUrl: './costo-insumo.css',
})
export class CostoInsumo {
  private readonly api = inject(InventarioApi);

  readonly unidad = input<Unidad>('KG');
  /** Cuánto hay, para saber cuánta plata está parada en ese insumo. */
  readonly stock = input(0);
  readonly cargado = output<FichaCosto | null>();

  protected readonly soles = soles;
  protected readonly abreviatura = abreviatura;
  protected readonly cantidadTexto = cantidadTexto;

  protected readonly estado = signal<'CARGANDO' | 'LISTA' | 'ERROR'>('LISTA');
  protected readonly mensajeCarga = signal('');
  protected readonly ficha = signal<FichaCosto | null>(null);

  protected readonly presentacion = signal('');
  protected readonly cantidad = signal('');
  protected readonly total = signal('');
  protected readonly merma = signal('');
  protected readonly error = signal('');

  private insumoId: number | null = null;
  private pedido = 0;

  /** Se llama cada vez que se abre la ventana. null = insumo nuevo. */
  abrir(insumoId: number | null): void {
    this.insumoId = insumoId;
    this.ficha.set(null);
    this.presentacion.set('');
    this.cantidad.set('');
    this.total.set('');
    this.merma.set('');
    this.error.set('');
    this.cargar();
  }

  protected cargar(): void {
    const este = ++this.pedido;
    if (this.insumoId === null) {
      this.estado.set('LISTA');
      this.cargado.emit(null);
      return;
    }
    this.estado.set('CARGANDO');
    this.api.fichaCosto(this.insumoId).subscribe({
      next: (ficha) => {
        if (este !== this.pedido) {
          return;
        }
        this.ficha.set(ficha);
        this.presentacion.set(ficha.presentacion ?? '');
        this.cantidad.set(ficha.cantidad === null ? '' : String(ficha.cantidad));
        this.total.set(ficha.total === null ? '' : ficha.total.toFixed(2));
        this.merma.set(ficha.mermaPct > 0 ? String(ficha.mermaPct) : '');
        this.estado.set('LISTA');
        this.cargado.emit(ficha);
      },
      error: (e: HttpErrorResponse) => {
        if (este === this.pedido) {
          this.mensajeCarga.set(e.error?.mensaje ?? 'No se pudo cargar el costo.');
          this.estado.set('ERROR');
        }
      },
    });
  }

  // ------------------------------------------------------------------ cuentas (con lo que se va escribiendo)

  protected readonly unitario = computed(() => {
    const cantidad = positivo(this.cantidad());
    const total = positivo(this.total());
    return cantidad === null || total === null ? null : total / cantidad;
  });

  protected readonly real = computed(() => {
    const unitario = this.unitario();
    const merma = this.merma().trim() === '' ? 0 : aNumero(this.merma().trim());
    return unitario === null || !(merma >= 0 && merma <= 90) ? null : unitario / (1 - merma / 100);
  });

  protected readonly valorEnStock = computed(() => {
    const unitario = this.unitario();
    return unitario === null ? null : unitario * this.stock();
  });

  /** Si lo que se ve todavía es el precio de una compra (nadie lo cambió). */
  protected readonly esDeCompra = computed(() => {
    const f = this.ficha();
    return (
      f?.origen === 'COMPRA' &&
      aNumero(this.cantidad().trim()) === f.cantidad &&
      aNumero(this.total().trim()) === f.total
    );
  });

  /** Precios por gramo o mililitro: con más decimales. */
  protected precio(monto: number | null): string {
    if (monto === null) {
      return '—';
    }
    return monto > 0 && monto < 0.1 ? `S/ ${monto.toFixed(4)}` : soles(monto);
  }

  protected textoUltimaCompra(): string {
    const c = this.ficha()?.ultimaCompra;
    if (!c) {
      return 'Sin compras registradas';
    }
    const [anio, mes, dia] = c.fecha.split('-').map(Number);
    const fecha = new Date(anio, mes - 1, dia).toLocaleDateString('es-PE', {
      day: 'numeric',
      month: 'short',
      year: 'numeric',
    });
    const comprobante = COMPROBANTES.find((x) => x.valor === c.tipoComprobante)?.etiqueta ?? '';
    return [fecha, `${comprobante} ${c.numeroComprobante ?? ''}`.trim(), c.proveedor].filter(Boolean).join(' · ');
  }

  // ------------------------------------------------------------------ guardar

  /**
   * Lo que hay que guardar (sin el proveedor, que va en la otra columna): null = hay algo mal (ya se muestra el
   * mensaje); undefined = no se pudo cargar, y entonces no se toca.
   */
  paraGuardar(): Omit<CostoDatos, 'proveedorId'> | null | undefined {
    if (this.estado() !== 'LISTA') {
      return undefined;
    }
    const cantidad = this.cantidad().trim();
    const total = this.total().trim();
    const merma = this.merma().trim();

    if ((cantidad === '') !== (total === '')) {
      return this.mal('Para saber el costo escribe las dos cosas: cuánto trae y cuánto te costó.');
    }
    if (cantidad !== '' && (!cantidadValida(cantidad, this.unidad()) || positivo(cantidad) === null)) {
      return this.mal(
        this.unidad() === 'UNIDAD'
          ? 'En «Trae» escribe un número entero mayor a 0.'
          : 'En «Trae» escribe un número mayor a 0, con hasta 3 decimales.',
      );
    }
    if (total !== '' && (!PATRON_MONTO.test(total) || positivo(total) === null)) {
      return this.mal('En «Me costó» escribe un monto mayor a 0, con hasta 2 decimales.');
    }
    if (merma !== '' && (!PATRON_MERMA.test(merma) || aNumero(merma) > 90)) {
      return this.mal('La merma va en %, de 0 a 90.');
    }
    return {
      presentacion: this.presentacion().trim() || null,
      cantidad: cantidad === '' ? null : aNumero(cantidad),
      total: total === '' ? null : aNumero(total),
      mermaPct: merma === '' ? 0 : aNumero(merma),
    };
  }

  private mal(mensaje: string): null {
    this.error.set(mensaje);
    return null;
  }

  protected escribir(campo: 'presentacion' | 'cantidad' | 'total' | 'merma', texto: string): void {
    this[campo].set(texto);
    this.error.set('');
  }
}

function positivo(texto: string): number | null {
  const numero = texto.trim() === '' ? NaN : aNumero(texto.trim());
  return numero > 0 ? numero : null;
}
