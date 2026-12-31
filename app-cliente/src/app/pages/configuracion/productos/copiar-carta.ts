import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, computed, inject, output, signal, viewChild } from '@angular/core';

import { AuthService, Sucursal } from '../../../core/auth.service';
import { CatalogoApi, CopiaCarta } from '../../../core/catalogo.api';

/** "3 productos", "1 producto". */
function cuantos(n: number, uno: string, varios: string): string {
  return `${n} ${n === 1 ? uno : varios}`;
}

/** El resumen de lo copiado, en una línea. */
export function textoCopia(c: CopiaCarta): string {
  if (c.categorias + c.productos + c.insumos + c.recetas + c.gruposDeOpciones === 0) {
    return `No había nada nuevo que copiar de ${c.desde}.`;
  }
  const partes = [cuantos(c.productos, 'producto', 'productos')];
  if (c.categorias > 0) {
    partes.push(cuantos(c.categorias, 'categoría', 'categorías'));
  }
  if (c.fotos > 0) {
    partes.push(cuantos(c.fotos, 'foto', 'fotos'));
  }
  if (c.insumos > 0) {
    partes.push(cuantos(c.insumos, 'insumo (sin stock)', 'insumos (sin stock)'));
  }
  if (c.recetas > 0) {
    partes.push(cuantos(c.recetas, 'receta', 'recetas'));
  }
  if (c.gruposDeOpciones > 0) {
    partes.push(cuantos(c.gruposDeOpciones, 'grupo de toppings', 'grupos de toppings'));
  }
  return `Se copió de ${c.desde}: ${partes.join(', ')}.`;
}

/**
 * Copiar la carta de otra sucursal (Mejora 12), solo para el dueño. Lo que ya está en esta carta (mismo nombre) no se
 * toca; después cada sucursal cambia su carta y sus precios por su cuenta.
 */
@Component({
  selector: 'app-copiar-carta',
  templateUrl: './copiar-carta.html',
  styleUrls: ['./productos.css', './copiar-carta.css'],
})
export class CopiarCarta {
  private readonly auth = inject(AuthService);
  private readonly api = inject(CatalogoApi);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');

  readonly copiado = output<CopiaCarta>();

  protected readonly otras = signal<Sucursal[]>([]);
  protected readonly elegida = signal<number | null>(null);
  protected readonly conInsumos = signal(true);
  protected readonly cargando = signal(false);
  protected readonly copiando = signal(false);
  protected readonly error = signal('');

  protected readonly nombreElegida = computed(
    () => this.otras().find((s) => s.id === this.elegida())?.nombre ?? 'la otra sucursal',
  );

  abrir(): void {
    this.error.set('');
    this.conInsumos.set(true);
    this.dialogo().nativeElement.showModal();
    this.cargando.set(true);
    this.auth.sucursales().subscribe({
      next: (lista) => {
        const otras = lista.filter((s) => !s.actual);
        this.otras.set(otras);
        // Por defecto, la principal (de donde suele salir la carta).
        this.elegida.set((otras.find((s) => s.principal) ?? otras[0])?.id ?? null);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudieron cargar tus sucursales. Vuelve a intentarlo.');
      },
    });
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }

  protected copiar(): void {
    const desde = this.elegida();
    if (desde === null || this.copiando()) {
      return;
    }
    this.copiando.set(true);
    this.error.set('');
    this.api.copiarCarta(desde, this.conInsumos()).subscribe({
      next: (resultado) => {
        this.copiando.set(false);
        this.cerrar();
        this.copiado.emit(resultado);
      },
      error: (e: HttpErrorResponse) => {
        this.copiando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo copiar la carta. Vuelve a intentarlo.');
      },
    });
  }
}
