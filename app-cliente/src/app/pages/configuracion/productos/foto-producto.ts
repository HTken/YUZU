import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, inject, output, signal, viewChild } from '@angular/core';

import { urlFoto } from '../../../core/carta.api';
import { CatalogoApi, Producto } from '../../../core/catalogo.api';
import { achicarFoto } from '../../../core/fotos';

/** La foto de un plato para la carta digital: subirla (se achica antes de subir), cambiarla o quitarla. */
@Component({
  selector: 'app-foto-producto',
  templateUrl: './foto-producto.html',
  styleUrls: ['./productos.css', './foto-producto.css'],
})
export class FotoProducto {
  private readonly api = inject(CatalogoApi);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlgFoto');
  private readonly selector = viewChild<ElementRef<HTMLInputElement>>('archivo');

  /** Se guardó o se quitó la foto. */
  readonly cambiada = output<{ id: number; foto: string | null }>();

  protected readonly producto = signal<Producto | null>(null);
  /** La foto nueva (ya achicada) y su vista previa, antes de guardarla. */
  private nueva: Blob | null = null;
  protected readonly vistaPrevia = signal<string | null>(null);
  protected readonly preparando = signal(false);
  protected readonly ocupado = signal(false);
  protected readonly error = signal('');

  protected readonly urlFoto = urlFoto;

  constructor() {
    inject(DestroyRef).onDestroy(() => this.limpiarVistaPrevia());
  }

  abrir(producto: Producto): void {
    this.producto.set(producto);
    this.limpiarVistaPrevia();
    this.error.set('');
    this.ocupado.set(false);
    this.dialogo().nativeElement.showModal();
  }

  protected elegir(): void {
    this.selector()?.nativeElement.click();
  }

  protected async alElegir(evento: Event): Promise<void> {
    const entrada = evento.target as HTMLInputElement;
    const archivo = entrada.files?.[0];
    entrada.value = '';
    if (!archivo) {
      return;
    }
    this.error.set('');
    this.preparando.set(true);
    try {
      const achicada = await achicarFoto(archivo);
      this.limpiarVistaPrevia();
      this.nueva = achicada;
      this.vistaPrevia.set(URL.createObjectURL(achicada));
    } catch (e) {
      this.error.set(e instanceof Error ? e.message : 'No se pudo abrir esa foto.');
    } finally {
      this.preparando.set(false);
    }
  }

  protected guardar(): void {
    const p = this.producto();
    if (!p || !this.nueva || this.ocupado()) {
      return;
    }
    this.ocupado.set(true);
    this.error.set('');
    this.api.subirFoto(p.id, this.nueva).subscribe({
      next: (r) => this.terminar(p.id, r.foto),
      error: (e: HttpErrorResponse) => this.fallo(e),
    });
  }

  protected quitar(): void {
    const p = this.producto();
    if (!p || this.ocupado()) {
      return;
    }
    this.ocupado.set(true);
    this.error.set('');
    this.api.quitarFoto(p.id).subscribe({
      next: () => this.terminar(p.id, null),
      error: (e: HttpErrorResponse) => this.fallo(e),
    });
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
    this.limpiarVistaPrevia();
  }

  private terminar(id: number, foto: string | null): void {
    this.ocupado.set(false);
    this.cerrar();
    this.cambiada.emit({ id, foto });
  }

  private fallo(e: HttpErrorResponse): void {
    this.ocupado.set(false);
    this.error.set(
      e.error?.mensaje ??
        (e.status === 403
          ? 'Solo el administrador puede cambiar las fotos.'
          : 'No se pudo guardar. Revisa tu conexión e inténtalo de nuevo.'),
    );
  }

  private limpiarVistaPrevia(): void {
    const actual = this.vistaPrevia();
    if (actual) {
      URL.revokeObjectURL(actual);
    }
    this.vistaPrevia.set(null);
    this.nueva = null;
  }
}
