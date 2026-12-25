import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, computed, inject, output, signal, viewChild } from '@angular/core';

import { CompraDetalle, ComprasApi, MetodoProveedor, PagoProveedor } from '../../core/compras.api';
import {
  METODOS_PROVEEDOR,
  etiquetaMetodoProveedor,
  fechaCompra,
  precioUnitario,
  textoEstadoPago,
} from '../../core/compras';
import { PATRON_MONTO, aNumero, centavos, fechaHora, soles } from '../../core/formato';
import { abreviatura, conUnidad } from '../../core/inventario.api';

type Panel = 'nada' | 'pago' | 'anular';

/** El detalle de una compra: lo que llegó, sus pagos, registrar un pago (abono), anular un pago o la compra. */
@Component({
  selector: 'app-compra-detalle',
  templateUrl: './compra-detalle.html',
  styleUrls: ['../caja/caja.css', './compras-formularios.css', './compra-detalle.css'],
})
export class CompraDetalleVentana {
  private readonly api = inject(ComprasApi);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');

  /** Algo cambió (un pago, una anulación): la lista se vuelve a cargar. */
  readonly cambiada = output<CompraDetalle>();

  protected readonly soles = soles;
  protected readonly fechaCompra = fechaCompra;
  protected readonly fechaHora = fechaHora;
  protected readonly conUnidad = conUnidad;
  protected readonly abreviatura = abreviatura;
  protected readonly precioUnitario = precioUnitario;
  protected readonly textoEstadoPago = textoEstadoPago;
  protected readonly etiquetaMetodo = etiquetaMetodoProveedor;
  protected readonly metodos = METODOS_PROVEEDOR;

  protected readonly detalle = signal<CompraDetalle | null>(null);
  protected readonly cargando = signal(false);
  protected readonly panel = signal<Panel>('nada');
  protected readonly ocupado = signal(false);
  protected readonly error = signal('');
  protected readonly aviso = signal('');

  // ---- pago
  protected readonly monto = signal('');
  protected readonly metodo = signal<MetodoProveedor>('EFECTIVO');
  protected readonly deCaja = signal(false);
  protected readonly notaPago = signal('');
  // ---- anular
  protected readonly motivo = signal('');

  protected readonly vigente = computed(() => this.detalle()?.compra.estado === 'REGISTRADA');
  protected readonly saldo = computed(() => this.detalle()?.compra.saldo ?? 0);

  protected readonly errorMonto = computed(() => {
    const texto = this.monto().trim();
    if (!PATRON_MONTO.test(texto) || aNumero(texto) <= 0) {
      return 'Escribe un monto, por ejemplo 50 o 50.50';
    }
    if (centavos(aNumero(texto)) > centavos(this.saldo())) {
      return `Es más de lo que falta pagar (${soles(this.saldo())})`;
    }
    return '';
  });

  /** pagar: true abre directamente el formulario de pago (botón "Registrar pago" de la lista). */
  abrir(id: number, pagar = false): void {
    this.detalle.set(null);
    this.panel.set('nada');
    this.error.set('');
    this.aviso.set('');
    this.cargando.set(true);
    this.dialogo().nativeElement.showModal();
    this.api.detalle(id).subscribe({
      next: (d) => {
        this.detalle.set(d);
        this.cargando.set(false);
        if (pagar && d.compra.estado === 'REGISTRADA' && d.compra.saldo > 0) {
          this.abrirPago();
        }
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo cargar la compra. Revisa tu conexión e inténtalo de nuevo.');
      },
    });
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }

  protected abrirPago(): void {
    this.panel.set('pago');
    this.error.set('');
    this.aviso.set('');
    this.monto.set(this.saldo().toFixed(2));
    this.metodo.set('EFECTIVO');
    this.deCaja.set(false);
    this.notaPago.set('');
  }

  protected abrirAnular(): void {
    this.panel.set('anular');
    this.error.set('');
    this.aviso.set('');
    this.motivo.set('');
  }

  protected elegirMetodo(valor: string): void {
    this.metodo.set(valor as MetodoProveedor);
    if (valor !== 'EFECTIVO') {
      this.deCaja.set(false);
    }
  }

  protected pagar(): void {
    const d = this.detalle();
    if (!d || this.ocupado() || this.errorMonto()) {
      return;
    }
    this.enviar(
      this.api.pagar(d.compra.id, {
        monto: aNumero(this.monto()),
        metodo: this.metodo(),
        deCaja: this.metodo() === 'EFECTIVO' && this.deCaja(),
        nota: this.notaPago().trim() || null,
      }),
      (nueva) =>
        nueva.compra.saldo > 0
          ? `Pago registrado. Falta pagar ${soles(nueva.compra.saldo)}.`
          : 'Pago registrado. La compra quedó pagada.',
    );
  }

  protected anularPago(p: PagoProveedor): void {
    const d = this.detalle();
    if (!d || this.ocupado()) {
      return;
    }
    this.enviar(this.api.anularPago(d.compra.id, p.id), () =>
      p.deCaja
        ? `Se anuló el pago de ${soles(p.monto)}: el efectivo volvió a la caja.`
        : `Se anuló el pago de ${soles(p.monto)}.`,
    );
  }

  protected anular(): void {
    const d = this.detalle();
    if (!d || this.ocupado() || this.motivo().trim().length < 3) {
      return;
    }
    this.enviar(this.api.anular(d.compra.id, this.motivo().trim()), () =>
      'Compra anulada: lo que había entrado al stock volvió a salir.',
    );
  }

  private enviar(peticion: ReturnType<ComprasApi['pagar']>, mensaje: (d: CompraDetalle) => string): void {
    this.error.set('');
    this.ocupado.set(true);
    peticion.subscribe({
      next: (nueva) => {
        this.ocupado.set(false);
        this.detalle.set(nueva);
        this.panel.set('nada');
        this.aviso.set(mensaje(nueva));
        this.cambiada.emit(nueva);
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo completar. Revisa tu conexión e inténtalo de nuevo.');
      },
    });
  }
}
