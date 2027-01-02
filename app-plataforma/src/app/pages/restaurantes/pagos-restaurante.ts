import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, inject, input, output, signal, viewChild } from '@angular/core';
import { Observable } from 'rxjs';

import { fechaHoraLima, formatearFecha } from '../../core/formato';
import { constancia, etiquetaMetodoPago, meses, soles } from '../../core/pagos';
import {
  HistorialPagos,
  PagoConsola,
  PlanInfo,
  PlataformaApi,
  RestauranteResumen,
} from '../../core/plataforma.api';
import { EnviarWhatsapp } from './enviar-whatsapp';
import { FormularioPago, ValorInicial } from './formulario-pago';

type Accion = 'corregir' | 'anular' | 'enviar';

/** Los pagos de un restaurante: corregir o anular el último, mandar su constancia y ver qué se cambió a mano. */
@Component({
  selector: 'app-pagos-restaurante',
  imports: [FormularioPago, EnviarWhatsapp],
  templateUrl: './pagos-restaurante.html',
  styleUrls: ['./ventana.css', './pagos-restaurante.css'],
})
export class PagosRestaurante {
  private readonly api = inject(PlataformaApi);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');
  private readonly formulario = viewChild(FormularioPago);

  readonly planes = input<PlanInfo[]>([]);
  readonly cambiado = output<void>();

  protected readonly soles = soles;
  protected readonly textoMeses = meses;
  protected readonly metodo = etiquetaMetodoPago;
  protected readonly fecha = formatearFecha;
  protected readonly momento = fechaHoraLima;

  protected readonly restaurante = signal<RestauranteResumen | null>(null);
  protected readonly historial = signal<HistorialPagos | null>(null);
  protected readonly abierto = signal<{ id: number; accion: Accion } | null>(null);
  protected readonly inicial = signal<ValorInicial | null>(null);
  protected readonly motivo = signal('');
  protected readonly guardando = signal(false);
  protected readonly error = signal('');

  abrir(r: RestauranteResumen): void {
    this.restaurante.set(r);
    this.historial.set(null);
    this.abierto.set(null);
    this.error.set('');
    this.dialogo().nativeElement.showModal();
    this.cargar();
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }

  protected mensajeDe(p: PagoConsola): string {
    return constancia(this.restaurante()?.nombre ?? '', p);
  }

  protected es(p: PagoConsola, accion: Accion): boolean {
    const abierto = this.abierto();
    return abierto?.id === p.id && abierto.accion === accion;
  }

  protected alternar(p: PagoConsola, accion: Accion): void {
    this.error.set('');
    if (this.es(p, accion)) {
      this.abierto.set(null);
      return;
    }
    this.motivo.set('');
    this.inicial.set({ planId: p.planId, meses: p.meses, monto: p.monto, metodo: p.metodo, referencia: p.referencia });
    this.abierto.set({ id: p.id, accion });
  }

  protected corregir(p: PagoConsola): void {
    const datos = this.formulario()?.datos();
    if (!datos) {
      this.error.set('Revisa cuánto pagó: un número con hasta 2 decimales.');
      return;
    }
    this.guardar(this.api.corregirPago(p.id, datos));
  }

  protected anular(p: PagoConsola): void {
    if (!this.motivo().trim()) {
      this.error.set('Escribe por qué se anula.');
      return;
    }
    this.guardar(this.api.anularPago(p.id, this.motivo().trim()));
  }

  private guardar(peticion: Observable<void>): void {
    if (this.guardando()) {
      return;
    }
    this.guardando.set(true);
    this.error.set('');
    peticion.subscribe({
      next: () => {
        this.guardando.set(false);
        this.abierto.set(null);
        this.cambiado.emit();
        this.cargar();
      },
      error: (e: HttpErrorResponse) => {
        this.guardando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo guardar. Inténtalo de nuevo.');
      },
    });
  }

  private cargar(): void {
    const r = this.restaurante();
    if (!r) {
      return;
    }
    this.api.pagos(r.id).subscribe({
      next: (h) => this.historial.set(h),
      error: (e: HttpErrorResponse) => this.error.set(e.error?.mensaje ?? 'No se pudieron cargar los pagos.'),
    });
  }
}
