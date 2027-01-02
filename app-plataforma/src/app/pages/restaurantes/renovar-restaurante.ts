import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, computed, inject, input, output, signal, viewChild } from '@angular/core';

import { formatearFecha } from '../../core/formato';
import { constancia, nuevoVencimiento, soles } from '../../core/pagos';
import { PagoConsola, PlanInfo, PlataformaApi, RestauranteResumen } from '../../core/plataforma.api';
import { EnviarWhatsapp } from './enviar-whatsapp';
import { FormularioPago, ValorInicial } from './formulario-pago';

/** "Registrar pago y renovar" y, al terminar, la constancia para mandarla por WhatsApp. */
@Component({
  selector: 'app-renovar-restaurante',
  imports: [FormularioPago, EnviarWhatsapp],
  templateUrl: './renovar-restaurante.html',
  styleUrls: ['./ventana.css', './renovar-restaurante.css'],
})
export class RenovarRestaurante {
  private readonly api = inject(PlataformaApi);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');
  private readonly formulario = viewChild(FormularioPago);

  readonly planes = input<PlanInfo[]>([]);
  readonly cambiado = output<void>();

  protected readonly soles = soles;
  protected readonly formatearFecha = formatearFecha;
  protected readonly restaurante = signal<RestauranteResumen | null>(null);
  protected readonly inicial = signal<ValorInicial | null>(null);
  protected readonly guardando = signal(false);
  protected readonly error = signal('');
  /** El pago recién registrado (para la constancia). */
  protected readonly hecho = signal<PagoConsola | null>(null);

  /** "Vencerá el 19 may. 2027", según los meses elegidos. */
  protected readonly vencera = computed(() => {
    const r = this.restaurante();
    const f = this.formulario();
    return r && f ? formatearFecha(nuevoVencimiento(r.venceEn, f.cantidad())) : '';
  });

  protected readonly mensaje = computed(() => {
    const r = this.restaurante();
    const p = this.hecho();
    return r && p ? constancia(r.nombre, p) : '';
  });

  abrir(r: RestauranteResumen): void {
    this.restaurante.set(r);
    this.inicial.set({ planId: r.planId, meses: 1, monto: null, metodo: 'EFECTIVO', referencia: '' });
    this.hecho.set(null);
    this.error.set('');
    this.dialogo().nativeElement.showModal();
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }

  protected confirmar(evento: Event): void {
    evento.preventDefault();
    const r = this.restaurante();
    const datos = this.formulario()?.datos();
    if (!r || this.guardando() || this.hecho()) {
      return;
    }
    if (!datos) {
      this.error.set('Revisa cuánto pagó: un número con hasta 2 decimales.');
      return;
    }
    this.guardando.set(true);
    this.error.set('');
    this.api.renovar(r.id, datos).subscribe({
      next: () => {
        this.cambiado.emit();
        this.api.pagos(r.id).subscribe({
          next: (h) => {
            this.guardando.set(false);
            this.hecho.set(h.pagos[0] ?? null);
          },
          error: () => this.cerrar(),
        });
      },
      error: (e: HttpErrorResponse) => {
        this.guardando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo registrar el pago. Inténtalo de nuevo.');
      },
    });
  }
}
