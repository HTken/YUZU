import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';

import { fechaHoraLima, horaLima } from '../../core/formato';
import { AdministradorRestaurante, PlataformaApi, RestauranteResumen } from '../../core/plataforma.api';

/**
 * Los administradores de un restaurante y su verificación en dos pasos. Sirve para ayudar al que perdió su celular
 * (y no tiene sus códigos de respaldo): se le quita el 2FA para que entre solo con usuario y clave.
 */
@Component({
  selector: 'app-administradores',
  templateUrl: './administradores.html',
  styleUrls: ['./restaurantes.css', './administradores.css', './administradores-correo.css'],
})
export class Administradores {
  private readonly api = inject(PlataformaApi);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogo');

  protected readonly fechaHoraLima = fechaHoraLima;
  protected readonly horaLima = horaLima;

  protected readonly restaurante = signal<RestauranteResumen | null>(null);
  protected readonly lista = signal<AdministradorRestaurante[]>([]);
  protected readonly cargando = signal(false);
  protected readonly error = signal('');
  protected readonly mensaje = signal('');

  /** El administrador al que se le va a quitar el 2FA (se pide confirmar antes). */
  protected readonly aQuitar = signal<AdministradorRestaurante | null>(null);
  protected readonly confirmo = signal(false);
  protected readonly quitando = signal(false);
  protected readonly errorQuitar = signal('');

  abrir(restaurante: RestauranteResumen): void {
    this.restaurante.set(restaurante);
    this.lista.set([]);
    this.mensaje.set('');
    this.cancelarQuitar();
    const d = this.dialogo().nativeElement;
    if (!d.open) {
      d.showModal();
    }
    this.cargar();
  }

  protected cargar(): void {
    const r = this.restaurante();
    if (!r) {
      return;
    }
    this.cargando.set(true);
    this.error.set('');
    this.api.administradores(r.id).subscribe({
      next: (lista) => {
        this.lista.set(lista);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudieron cargar los administradores. Inténtalo de nuevo.');
      },
    });
  }

  protected pedirQuitar(admin: AdministradorRestaurante): void {
    this.aQuitar.set(admin);
    this.confirmo.set(false);
    this.errorQuitar.set('');
    this.mensaje.set('');
  }

  protected cancelarQuitar(): void {
    this.aQuitar.set(null);
    this.confirmo.set(false);
    this.errorQuitar.set('');
  }

  protected quitar(): void {
    const r = this.restaurante();
    const admin = this.aQuitar();
    if (!r || !admin || !this.confirmo() || this.quitando()) {
      return;
    }
    this.quitando.set(true);
    this.errorQuitar.set('');
    this.api.quitarDosFactores(r.id, admin.id).subscribe({
      next: (actualizado) => {
        this.quitando.set(false);
        this.lista.update((l) => l.map((a) => (a.id === actualizado.id ? actualizado : a)));
        this.aQuitar.set(null);
        this.mensaje.set(
          `Listo: ${actualizado.nombre} ya puede entrar solo con su usuario y clave. Pídele que vuelva a activar la ` +
            'verificación en dos pasos con su celular nuevo (Configuración > Seguridad).',
        );
      },
      error: (e: HttpErrorResponse) => {
        this.quitando.set(false);
        this.errorQuitar.set(e.error?.mensaje ?? 'No se pudo quitar. Inténtalo de nuevo.');
      },
    });
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }
}
