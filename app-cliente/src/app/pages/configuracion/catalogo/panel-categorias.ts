import { Component, input, output } from '@angular/core';

/** Qué se está mirando: todo, lo que no tiene categoría, o una categoría. */
export type ClaveCategoria = number | 'TODAS' | 'SIN';

export interface ItemPanel {
  clave: ClaveCategoria;
  nombre: string;
  cuenta: number;
  /** Si lleva el botón "Editar". */
  editable?: boolean;
}

/** La lista de categorías de la izquierda, igual en Insumos, Recetas y Toppings. */
@Component({
  selector: 'app-panel-categorias',
  template: `
    <aside class="panel-categorias" [attr.aria-label]="titulo()">
      <h2 class="subtitulo">{{ titulo() }}</h2>
      @if (items().length === 0) {
        <p class="vacio">{{ vacio() }}</p>
      } @else {
        <ul class="categorias">
          @for (i of items(); track i.clave) {
            <li class="fila-categoria">
              <button
                type="button"
                class="filtro"
                [class.seleccionado]="elegida() === i.clave"
                [attr.aria-pressed]="elegida() === i.clave"
                (click)="elegir.emit(i.clave)"
              >
                <span>{{ i.nombre }}</span>
                <span class="cuenta">{{ i.cuenta }}</span>
              </button>
              @if (i.editable) {
                <button type="button" class="enlace" (click)="editar.emit(+i.clave)">
                  Editar<span class="oculto"> {{ i.nombre }}</span>
                </button>
              }
            </li>
          }
        </ul>
      }
      @if (nota()) {
        <p class="nota">{{ nota() }}</p>
      }
    </aside>
  `,
  styleUrl: './panel-categorias.css',
})
export class PanelCategorias {
  readonly titulo = input('Categorías');
  readonly items = input.required<ItemPanel[]>();
  readonly elegida = input.required<ClaveCategoria>();
  readonly vacio = input('Todavía no hay categorías.');
  readonly nota = input('');
  readonly elegir = output<ClaveCategoria>();
  readonly editar = output<number>();
}
