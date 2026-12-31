import { Component, ElementRef, computed, output, signal, viewChild } from '@angular/core';

import { Producto } from '../../core/catalogo.api';
import { centavos, soles } from '../../core/formato';
import { GrupoOpciones, reglaDeGrupo } from '../../core/opciones.api';
import { ItemPedido } from '../../core/pedidos.api';

/** Lo que se eligió. item: si se está cambiando un plato que ya estaba en la cuenta (sin enviar). */
export interface EleccionOpciones {
  producto: Producto;
  item: ItemPedido | null;
  opciones: number[];
  cantidad: number;
  nota: string | null;
}

const MAXIMO_UNIDADES = 99;

/** La ventana donde el mozo marca el tamaño, los extras, etc. de un plato. */
@Component({
  selector: 'app-elegir-opciones',
  templateUrl: './elegir-opciones.html',
  styleUrl: './elegir-opciones.css',
})
export class ElegirOpciones {
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');
  readonly elegido = output<EleccionOpciones>();

  protected readonly soles = soles;
  protected readonly regla = reglaDeGrupo;
  protected readonly producto = signal<Producto | null>(null);
  protected readonly item = signal<ItemPedido | null>(null);
  protected readonly grupos = signal<GrupoOpciones[]>([]);
  private readonly marcadas = signal<ReadonlySet<number>>(new Set());
  protected readonly cantidad = signal(1);
  protected readonly nota = signal('');
  protected readonly error = signal('');

  /** El precio de una unidad con lo marcado. */
  private readonly unitario = computed(() => {
    const recargos = this.grupos()
      .flatMap((g) => g.opciones)
      .filter((o) => this.marcadas().has(o.id))
      .reduce((s, o) => s + centavos(o.precio), 0);
    return (centavos(this.producto()?.precio ?? 0) + recargos) / 100;
  });

  protected readonly total = computed(() => (centavos(this.unitario()) * this.cantidad()) / 100);

  abrir(producto: Producto, grupos: GrupoOpciones[], item: ItemPedido | null = null): void {
    this.producto.set(producto);
    this.grupos.set(grupos);
    this.item.set(item);
    const antes = new Set(item?.opciones.map((o) => o.id) ?? []);
    // Al cambiar un plato se marca lo que ya tenía (si todavía se ofrece).
    this.marcadas.set(new Set(grupos.flatMap((g) => g.opciones.map((o) => o.id)).filter((id) => antes.has(id))));
    this.cantidad.set(1);
    this.nota.set('');
    this.error.set('');
    this.dialogo().nativeElement.showModal();
  }

  protected marcada(id: number): boolean {
    return this.marcadas().has(id);
  }

  /** Un grupo obligatorio de una sola opción se muestra con círculos; los demás, con casillas. */
  protected esDeUna(g: GrupoOpciones): boolean {
    return g.minimo === 1 && g.maximo === 1;
  }

  /** Ya se llegó al máximo: las que no están marcadas se apagan. */
  protected bloqueada(g: GrupoOpciones, id: number): boolean {
    return g.maximo > 1 && !this.marcada(id) && this.marcadasDe(g) >= g.maximo;
  }

  protected marcar(g: GrupoOpciones, id: number, marcada: boolean): void {
    const nuevas = new Set(this.marcadas());
    if (marcada && g.maximo === 1) {
      // Solo una: la anterior se desmarca sola.
      g.opciones.forEach((o) => nuevas.delete(o.id));
    }
    if (marcada) {
      nuevas.add(id);
    } else {
      nuevas.delete(id);
    }
    this.marcadas.set(nuevas);
    this.error.set('');
  }

  protected sumar(cambio: number): void {
    this.cantidad.update((c) => Math.min(MAXIMO_UNIDADES, Math.max(1, c + cambio)));
  }

  protected confirmar(): void {
    const producto = this.producto();
    if (!producto) {
      return;
    }
    const falta = this.grupos().find((g) => this.marcadasDe(g) < Math.min(g.minimo, g.opciones.length));
    if (falta) {
      this.error.set(`Falta elegir en «${falta.nombre}».`);
      return;
    }
    this.elegido.emit({
      producto,
      item: this.item(),
      opciones: [...this.marcadas()],
      cantidad: this.cantidad(),
      nota: this.nota().trim() || null,
    });
    this.cerrar();
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }

  private marcadasDe(g: GrupoOpciones): number {
    return g.opciones.filter((o) => this.marcadas().has(o.id)).length;
  }
}
