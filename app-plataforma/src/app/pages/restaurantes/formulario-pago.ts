import { Component, computed, effect, input, signal, untracked } from '@angular/core';

import { METODOS_PAGO, meses, soles } from '../../core/pagos';
import { DatosPago, PlanInfo } from '../../core/plataforma.api';

const OPCIONES_MESES = [1, 2, 3, 6, 12];

/** Lo que se escribe de un pago: plan, meses, cuánto pagó, cómo y el número de operación. */
export interface ValorInicial {
  planId: number;
  meses: number;
  /** null = el precio del plan por los meses. */
  monto: number | null;
  metodo: string;
  referencia: string | null;
}

@Component({
  selector: 'app-formulario-pago',
  templateUrl: './formulario-pago.html',
  styleUrls: ['./ventana.css', './formulario-pago.css'],
})
export class FormularioPago {
  readonly planes = input<PlanInfo[]>([]);
  readonly inicial = input.required<ValorInicial>();

  protected readonly metodos = METODOS_PAGO;
  protected readonly textoMeses = meses;
  protected readonly soles = soles;

  protected readonly planId = signal(0);
  readonly cantidad = signal(1);
  protected readonly metodo = signal('EFECTIVO');
  protected readonly referencia = signal('');
  /** Lo escrito a mano; null = sigue el precio del plan por los meses. */
  private readonly montoEscrito = signal<string | null>(null);

  /** Los planes a la venta y el que ya tiene, aunque no se venda más. */
  protected readonly opciones = computed(() => this.planes().filter((p) => p.activo || p.id === this.inicial().planId));
  protected readonly opcionesMeses = computed(() => {
    const n = this.inicial().meses;
    return OPCIONES_MESES.includes(n) ? OPCIONES_MESES : [...OPCIONES_MESES, n].sort((a, b) => a - b);
  });
  private readonly precio = computed(() => {
    const plan = this.planes().find((p) => p.id === this.planId());
    return plan ? Math.round(plan.precioMensual * 100 * this.cantidad()) / 100 : 0;
  });
  protected readonly monto = computed(() => this.montoEscrito() ?? this.precio().toFixed(2));
  protected readonly otroPrecio = computed(() => {
    const escrito = Number(this.monto().replace(',', '.'));
    return Number.isFinite(escrito) && Math.round(escrito * 100) !== Math.round(this.precio() * 100)
      ? this.precio()
      : null;
  });
  readonly cambiaPlan = computed(() => this.planId() !== this.inicial().planId);

  constructor() {
    effect(() => {
      const v = this.inicial();
      untracked(() => {
        this.planId.set(v.planId);
        this.cantidad.set(v.meses);
        this.metodo.set(v.metodo);
        this.referencia.set(v.referencia ?? '');
        this.montoEscrito.set(v.monto === null ? null : v.monto.toFixed(2));
      });
    });
  }

  /** Lo que se va a guardar, o null si el monto está mal escrito. */
  datos(): DatosPago | null {
    const texto = this.monto().trim().replace(',', '.');
    if (!/^\d{1,6}(\.\d{1,2})?$/.test(texto)) {
      return null;
    }
    return {
      planId: this.planId(),
      meses: this.cantidad(),
      monto: Number(texto),
      metodo: this.metodo(),
      referencia: this.referencia().trim() || null,
    };
  }

  protected elegirPlan(id: string): void {
    this.planId.set(Number(id));
    this.montoEscrito.set(null);
  }

  protected elegirMeses(n: number): void {
    this.cantidad.set(n);
    this.montoEscrito.set(null);
  }

  protected escribirMonto(texto: string): void {
    this.montoEscrito.set(texto);
  }

  protected elegirMetodo(m: string): void {
    this.metodo.set(m);
  }

  protected escribirReferencia(texto: string): void {
    this.referencia.set(texto);
  }
}
