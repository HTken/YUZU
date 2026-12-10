import { Component, ElementRef, computed, output, signal, viewChild } from '@angular/core';

import { PlatoParte } from '../../core/caja.api';
import { TotalesParte, totalesParte } from '../../core/division';
import { soles } from '../../core/formato';
import { ItemPedido, Pedido } from '../../core/pedidos.api';

/** Lo que eligió pagar una persona, con lo que cuesta. */
export interface SeleccionParte extends TotalesParte {
  items: PlatoParte[];
  /** "2 x Lomo saltado, 1 x Chicha": para recordar qué se está cobrando. */
  resumen: string;
}

/**
 * La ventana para elegir lo que paga una persona (cobrar por separado). Se elige cuántas unidades de cada plato; lo
 * elegido se cobra aparte, con su propio ticket, y el resto sigue en la mesa. Solo se pueden elegir platos ya enviados
 * a cocina. El cobro en sí lo hace la pantalla de la mesa, con la misma ventana de siempre.
 */
@Component({
  selector: 'app-cobro-separado',
  templateUrl: './cobro-separado.html',
  styleUrls: ['./pedido.css', './cobro-separado.css'],
})
export class CobroSeparado {
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');

  /** Se eligió lo que paga esta persona: la pantalla de la mesa abre el cobro. */
  readonly elegido = output<SeleccionParte>();

  protected readonly soles = soles;

  protected readonly pedido = signal<Pedido | null>(null);
  /** Unidades elegidas por id de plato. */
  protected readonly elegidas = signal<Map<number, number>>(new Map());

  /** Lo que se puede cobrar por separado: lo que ya se envió a cocina y no está anulado. */
  protected readonly cobrables = computed(() =>
    (this.pedido()?.items ?? []).filter((i) => i.estado !== 'ANULADO' && i.estado !== 'PENDIENTE'),
  );

  protected readonly hayPendientes = computed(() => (this.pedido()?.items ?? []).some((i) => i.estado === 'PENDIENTE'));

  /** Un descuento en soles a toda la cuenta no se puede repartir: hay que cambiarlo a porcentaje o quitarlo. */
  protected readonly descuentoEnSoles = computed(() => this.pedido()?.descuentoTipo === 'MONTO');

  protected readonly totales = computed(() => {
    const p = this.pedido();
    return p ? totalesParte(p, this.elegidas()) : { subtotal: 0, descuentos: 0, total: 0 };
  });

  protected readonly unidadesElegidas = computed(() => [...this.elegidas().values()].reduce((s, n) => s + n, 0));

  /** Se eligió toda la cuenta (lo no anulado): para eso está "Cobrar". */
  protected readonly esTodaLaCuenta = computed(() => {
    const items = (this.pedido()?.items ?? []).filter((i) => i.estado !== 'ANULADO');
    return items.length > 0 && items.every((i) => (this.elegidas().get(i.id) ?? 0) === i.cantidad);
  });

  protected readonly puedeSeguir = computed(
    () => this.unidadesElegidas() > 0 && !this.esTodaLaCuenta() && !this.descuentoEnSoles(),
  );

  abrir(pedido: Pedido): void {
    this.pedido.set(pedido);
    this.elegidas.set(new Map());
    this.dialogo().nativeElement.showModal();
  }

  protected cantidad(item: ItemPedido): number {
    return this.elegidas().get(item.id) ?? 0;
  }

  /** Suma o resta una unidad de ese plato a lo que paga esta persona. */
  protected cambiar(item: ItemPedido, cambio: number): void {
    const nueva = Math.min(item.cantidad, Math.max(0, this.cantidad(item) + cambio));
    this.poner(item, nueva);
  }

  /** Tocar el plato: si no estaba elegido, se eligen todas sus unidades; si lo estaba, se quita. */
  protected alternar(item: ItemPedido): void {
    this.poner(item, this.cantidad(item) > 0 ? 0 : item.cantidad);
  }

  protected cancelar(): void {
    this.dialogo().nativeElement.close();
  }

  protected seguir(): void {
    const p = this.pedido();
    if (!p || !this.puedeSeguir()) {
      return;
    }
    const items: PlatoParte[] = [];
    const nombres: string[] = [];
    for (const item of this.cobrables()) {
      const cantidad = this.cantidad(item);
      if (cantidad > 0) {
        items.push({ itemId: item.id, cantidad });
        nombres.push(`${cantidad} x ${item.nombre}`);
      }
    }
    this.dialogo().nativeElement.close();
    this.elegido.emit({ ...this.totales(), items, resumen: nombres.join(', ') });
  }

  private poner(item: ItemPedido, cantidad: number): void {
    this.elegidas.update((actual) => {
      const nuevo = new Map(actual);
      if (cantidad > 0) {
        nuevo.set(item.id, cantidad);
      } else {
        nuevo.delete(item.id);
      }
      return nuevo;
    });
  }
}
