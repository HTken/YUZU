import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';

import { AuthService, Sucursal } from '../../core/auth.service';

/** "14/12/2026" a partir de "2026-12-14". */
function fechaCorta(iso: string): string {
  const [a, m, d] = iso.split('-');
  return `${d}/${m}/${a}`;
}

/**
 * La ventana para pasar a otra sucursal (Mejora 12), solo para el dueño (quien entra a varias). Al elegir una, el
 * servidor deja lista la sesión de esa sucursal y el navegador va a su dirección, sin volver a escribir la clave. También
 * se puede abrir en otra pestaña: cada sucursal tiene su propia sesión, así que no se mezclan.
 */
@Component({
  selector: 'app-elegir-sucursal',
  templateUrl: './elegir-sucursal.html',
  styleUrls: ['../salon/pedido.css', './elegir-sucursal.css'],
})
export class ElegirSucursal {
  private readonly auth = inject(AuthService);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');

  protected readonly fechaCorta = fechaCorta;
  protected readonly lista = signal<Sucursal[]>([]);
  protected readonly cargando = signal(false);
  protected readonly yendo = signal<number | null>(null);
  protected readonly error = signal('');

  abrir(): void {
    this.error.set('');
    this.yendo.set(null);
    this.dialogo().nativeElement.showModal();
    this.cargando.set(true);
    this.auth.sucursales().subscribe({
      next: (l) => {
        this.lista.set(l);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudieron cargar las sucursales. Vuelve a intentarlo.');
      },
    });
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }

  protected estado(s: Sucursal): string {
    switch (s.estado) {
      case 'EN_GRACIA':
        return 'En gracia';
      case 'SUSPENDIDO':
        return 'Suspendida';
      default:
        return 'Activa';
    }
  }

  /** Pasa a esa sucursal en esta pestaña o en una nueva. */
  protected entrar(s: Sucursal, otraPestana: boolean): void {
    // La pestaña nueva se abre ya (al tocar), si no el navegador la bloquea; luego se le pone la dirección.
    const pestana = otraPestana ? window.open('', '_blank') : null;
    this.yendo.set(s.id);
    this.error.set('');
    this.auth.entrarA(s).subscribe({
      next: (direccion) => {
        if (pestana) {
          pestana.location.href = direccion;
          this.yendo.set(null);
          this.cerrar();
        } else {
          window.location.href = direccion;
        }
      },
      error: (e: HttpErrorResponse) => {
        pestana?.close();
        this.yendo.set(null);
        this.error.set(e.error?.mensaje ?? 'No se pudo entrar a esa sucursal. Vuelve a intentarlo.');
      },
    });
  }
}
