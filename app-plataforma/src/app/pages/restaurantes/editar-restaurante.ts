import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, inject, output, signal, viewChild } from '@angular/core';
import { of, switchMap } from 'rxjs';

import { PlataformaApi, RestauranteResumen } from '../../core/plataforma.api';
import { numeroWhatsapp } from '../../core/whatsapp';

/** Corregir lo que se escribió mal: nombre, RUC, WhatsApp o la fecha de vencimiento. */
@Component({
  selector: 'app-editar-restaurante',
  templateUrl: './editar-restaurante.html',
  styleUrl: './ventana.css',
})
export class EditarRestaurante {
  private readonly api = inject(PlataformaApi);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');

  readonly cambiado = output<void>();

  protected readonly restaurante = signal<RestauranteResumen | null>(null);
  protected readonly nombre = signal('');
  protected readonly ruc = signal('');
  protected readonly whatsapp = signal('');
  protected readonly fecha = signal('');
  protected readonly motivo = signal('');
  protected readonly guardando = signal(false);
  protected readonly error = signal('');

  abrir(r: RestauranteResumen): void {
    this.restaurante.set(r);
    this.nombre.set(r.nombre);
    this.ruc.set(r.ruc ?? '');
    this.whatsapp.set(r.whatsapp ?? '');
    this.fecha.set(r.venceEn);
    this.motivo.set('');
    this.error.set('');
    this.dialogo().nativeElement.showModal();
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }

  protected guardar(evento: Event): void {
    evento.preventDefault();
    const r = this.restaurante();
    if (!r || this.guardando()) {
      return;
    }
    const cambiaFecha = this.fecha() !== r.venceEn;
    const falta = !this.nombre().trim()
      ? 'Escribe el nombre del restaurante.'
      : this.ruc().trim() && !/^\d{11}$/.test(this.ruc().trim())
        ? 'El RUC tiene 11 números.'
        : this.whatsapp().trim() && !numeroWhatsapp(this.whatsapp())
          ? 'Revisa el WhatsApp: un celular de 9 números, o con el código de país.'
          : cambiaFecha && !this.fecha()
            ? 'Elige la fecha de vencimiento.'
            : cambiaFecha && !this.motivo().trim()
              ? 'Escribe por qué cambias la fecha.'
              : '';
    this.error.set(falta);
    if (falta) {
      return;
    }

    this.guardando.set(true);
    this.api
      .editarRestaurante(r.id, {
        nombre: this.nombre().trim(),
        ruc: this.ruc().trim() || null,
        whatsapp: this.whatsapp().trim() || null,
      })
      .pipe(
        switchMap(() =>
          cambiaFecha ? this.api.ajustarVencimiento(r.id, this.fecha(), this.motivo().trim()) : of(undefined),
        ),
      )
      .subscribe({
        next: () => {
          this.guardando.set(false);
          this.cambiado.emit();
          this.cerrar();
        },
        error: (e: HttpErrorResponse) => {
          this.guardando.set(false);
          this.error.set(e.error?.mensaje ?? 'No se pudo guardar. Inténtalo de nuevo.');
          this.cambiado.emit();
        },
      });
  }
}
