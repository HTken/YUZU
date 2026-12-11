import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnInit, computed, inject, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { fechaHoraLima } from '../../core/formato';
import { ImpactoPlan, PlanDatos, PlanInfo, PlataformaApi, ResultadoPlan } from '../../core/plataforma.api';

/** "S/ 129.00". */
function soles(monto: number): string {
  return `S/ ${monto.toFixed(2)}`;
}

/** Los planes de YUZU: crearlos y cambiar su precio, límites y si se venden (Mejora 10). */
@Component({
  selector: 'app-planes',
  imports: [ReactiveFormsModule],
  templateUrl: './planes.html',
  styleUrls: ['../restaurantes/restaurantes.css', './planes.css'],
})
export class Planes implements OnInit {
  private readonly api = inject(PlataformaApi);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogo');

  protected readonly soles = soles;
  protected readonly fechaHoraLima = fechaHoraLima;

  protected readonly lista = signal<PlanInfo[]>([]);
  protected readonly cargando = signal(true);
  protected readonly errorLista = signal('');
  protected readonly mensaje = signal('');
  protected readonly avisoCobros = signal('');
  protected readonly reintentando = signal<number | null>(null);

  protected readonly resumen = computed(() => {
    const l = this.lista();
    return { total: l.length, aLaVenta: l.filter((p) => p.activo).length };
  });

  /** null = plan nuevo. */
  protected readonly editando = signal<PlanInfo | null>(null);
  /** El paso de confirmar lo que pasará (solo al cambiar un plan que ya usan restaurantes). */
  protected readonly impacto = signal<ImpactoPlan | null>(null);
  protected readonly guardando = signal(false);
  protected readonly errorForm = signal('');

  protected readonly form = this.fb.group({
    nombre: ['', [Validators.required, Validators.maxLength(40)]],
    precioMensual: [0, [Validators.required, Validators.min(5), Validators.max(10000)]],
    maxUsuarios: [5, [Validators.required, Validators.min(1), Validators.max(10000)]],
    maxProductos: [100, [Validators.required, Validators.min(1), Validators.max(10000)]],
    maxMesas: [15, [Validators.required, Validators.min(1), Validators.max(10000)]],
    maxInsumos: [100, [Validators.required, Validators.min(1), Validators.max(10000)]],
    activo: [true],
  });

  /** El precio que hay escrito ahora es distinto del que tenía (para avisar debajo del campo). */
  protected readonly precioEscrito = signal(0);
  protected readonly cambiaPrecio = computed(() => {
    const p = this.editando();
    return p !== null && Math.round(this.precioEscrito() * 100) !== Math.round(p.precioMensual * 100);
  });

  constructor() {
    this.form.controls.precioMensual.valueChanges.subscribe((v) => this.precioEscrito.set(Number(v) || 0));
  }

  ngOnInit(): void {
    this.cargar();
  }

  protected cargar(): void {
    this.cargando.set(true);
    this.errorLista.set('');
    this.api.planes().subscribe({
      next: (l) => {
        this.lista.set(l);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.errorLista.set(e.error?.mensaje ?? 'No se pudieron cargar los planes. Revisa tu conexión.');
      },
    });
  }

  protected nuevo(): void {
    this.editando.set(null);
    this.form.reset({
      nombre: '',
      precioMensual: 0,
      maxUsuarios: 5,
      maxProductos: 100,
      maxMesas: 15,
      maxInsumos: 100,
      activo: true,
    });
    this.abrir();
  }

  protected cambiar(plan: PlanInfo): void {
    this.editando.set(plan);
    this.form.reset({
      nombre: plan.nombre,
      precioMensual: plan.precioMensual,
      maxUsuarios: plan.maxUsuarios,
      maxProductos: plan.maxProductos,
      maxMesas: plan.maxMesas,
      maxInsumos: plan.maxInsumos,
      activo: plan.activo,
    });
    this.abrir();
  }

  private abrir(): void {
    this.impacto.set(null);
    this.errorForm.set('');
    this.precioEscrito.set(Number(this.form.controls.precioMensual.value) || 0);
    this.dialogo().nativeElement.showModal();
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }

  private datos(): PlanDatos {
    const v = this.form.getRawValue();
    return {
      nombre: v.nombre.trim(),
      precioMensual: Number(v.precioMensual),
      maxUsuarios: Number(v.maxUsuarios),
      maxProductos: Number(v.maxProductos),
      maxMesas: Number(v.maxMesas),
      maxInsumos: Number(v.maxInsumos),
      activo: v.activo,
    };
  }

  /** Guardar: si el cambio afecta a restaurantes, primero se muestra qué pasará y se pide confirmar. */
  protected guardar(): void {
    if (this.guardando()) {
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.errorForm.set('Revisa los datos marcados en rojo.');
      return;
    }
    this.errorForm.set('');
    const plan = this.editando();
    const datos = this.datos();
    this.guardando.set(true);

    if (plan === null) {
      this.api.crearPlan(datos).subscribe({
        next: (creado) => {
          this.guardando.set(false);
          this.cerrar();
          this.mensaje.set(`Plan ${creado.nombre} creado (${soles(creado.precioMensual)} al mes).`);
          this.avisoCobros.set('');
          this.cargar();
        },
        error: (e: HttpErrorResponse) => this.fallo(e),
      });
      return;
    }

    if (this.impacto() !== null) {
      this.confirmarCambio(plan, datos);
      return;
    }
    this.api.impactoPlan(plan.id, datos).subscribe({
      next: (impacto) => {
        const hayAlgo =
          impacto.cobrosACancelar.length > 0 ||
          impacto.excesos.length > 0 ||
          (impacto.dejaDeVenderse && impacto.restaurantes > 0) ||
          (impacto.cambiaPrecio && impacto.restaurantes > 0);
        if (hayAlgo) {
          this.guardando.set(false);
          this.impacto.set(impacto);
          return;
        }
        this.confirmarCambio(plan, datos);
      },
      error: (e: HttpErrorResponse) => this.fallo(e),
    });
  }

  /** Vuelve al formulario desde la confirmación. */
  protected volver(): void {
    this.impacto.set(null);
  }

  private confirmarCambio(plan: PlanInfo, datos: PlanDatos): void {
    this.guardando.set(true);
    this.api.actualizarPlan(plan.id, datos).subscribe({
      next: (r) => {
        this.guardando.set(false);
        this.cerrar();
        this.mensaje.set(`Plan ${r.plan.nombre} guardado.`);
        this.avisoCobros.set(this.textoCobros(r));
        this.cargar();
      },
      error: (e: HttpErrorResponse) => this.fallo(e),
    });
  }

  protected reintentar(plan: PlanInfo): void {
    if (this.reintentando() !== null) {
      return;
    }
    this.reintentando.set(plan.id);
    this.mensaje.set('');
    this.api.cancelarCobrosPlan(plan.id).subscribe({
      next: (r) => {
        this.reintentando.set(null);
        this.avisoCobros.set(this.textoCobros(r) || 'No había cobros automáticos por cancelar.');
        this.cargar();
      },
      error: (e: HttpErrorResponse) => {
        this.reintentando.set(null);
        this.avisoCobros.set(e.error?.mensaje ?? 'No se pudo reintentar. Inténtalo de nuevo.');
      },
    });
  }

  private textoCobros(r: ResultadoPlan): string {
    const partes: string[] = [];
    if (r.cobrosCancelados > 0) {
      partes.push(
        r.cobrosCancelados === 1
          ? 'Se canceló el cobro automático de 1 restaurante: en Mi plan (y por correo) se le pide activarlo de nuevo.'
          : `Se canceló el cobro automático de ${r.cobrosCancelados} restaurantes: en Mi plan (y por correo) se les pide activarlo de nuevo.`,
      );
    }
    if (r.cobrosNoCancelados.length > 0) {
      const uno = r.cobrosNoCancelados.length === 1;
      partes.push(
        `Culqi no canceló el cobro automático de: ${r.cobrosNoCancelados.join(', ')}. ` +
          `${uno ? 'Sigue' : 'Siguen'} pagando el precio anterior: toca «Reintentar» en el plan.`,
      );
    }
    return partes.join(' ');
  }

  private fallo(e: HttpErrorResponse): void {
    this.guardando.set(false);
    this.errorForm.set(
      e.error?.mensaje ??
        (e.status === 0 ? 'No se pudo conectar con el servidor. Revisa tu conexión.' : 'No se pudo guardar el plan.'),
    );
  }

  protected campoMal(nombre: keyof PlanDatos): boolean {
    const c = this.form.controls[nombre];
    return c.touched && c.invalid;
  }
}
