import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { ClientesApi, ProgramaPuntos } from '../../../core/clientes.api';
import { montoCanje, puntosGanados } from '../../../core/clientes';
import { PATRON_MONTO, aNumero, soles } from '../../../core/formato';

/**
 * Configuración del programa de puntos (solo el administrador): si está activo, cuántos soles dan 1 punto y cuánto
 * vale 1 punto al canjearlo como descuento.
 */
@Component({
  selector: 'app-config-puntos',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './puntos.html',
  styleUrls: ['../negocio/negocio.css', './puntos.css'],
})
export class ConfigPuntos implements OnInit {
  private readonly api = inject(ClientesApi);
  private readonly fb = inject(NonNullableFormBuilder);

  protected readonly soles = soles;

  protected readonly cargando = signal(true);
  protected readonly errorCarga = signal('');
  protected readonly guardando = signal(false);
  protected readonly errorForm = signal('');
  protected readonly aviso = signal('');

  protected readonly form = this.fb.group({
    activo: [true],
    solesPorPunto: ['10.00', [Validators.required, Validators.pattern(PATRON_MONTO)]],
    valorPunto: ['0.10', [Validators.required, Validators.pattern(PATRON_MONTO)]],
  });

  /** Lo que se escribió, para el ejemplo (aunque todavía no se haya guardado). */
  private readonly escrito = signal<ProgramaPuntos | null>(null);

  /** "Un cliente que paga S/ 100 gana 10 puntos, que valen S/ 1.00." */
  protected readonly ejemplo = computed(() => {
    const p = this.escrito();
    if (!p || !(p.solesPorPunto > 0) || !(p.valorPunto > 0)) {
      return '';
    }
    const ganados = puntosGanados(100, { ...p, activo: true });
    return `Un cliente que paga ${soles(100)} gana ${ganados} ${ganados === 1 ? 'punto' : 'puntos'}, que valen ${soles(
      montoCanje(ganados, p),
    )} en su próxima visita.`;
  });

  ngOnInit(): void {
    this.form.valueChanges.subscribe(() => this.actualizarEjemplo());
    this.cargar();
  }

  protected cargar(): void {
    this.cargando.set(true);
    this.errorCarga.set('');
    this.api.programa().subscribe({
      next: (p) => {
        this.form.reset({
          activo: p.activo,
          solesPorPunto: p.solesPorPunto.toFixed(2),
          valorPunto: p.valorPunto.toFixed(2),
        });
        this.actualizarEjemplo();
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.errorCarga.set(e.error?.mensaje ?? 'No se pudo cargar el programa de puntos. Inténtalo de nuevo.');
      },
    });
  }

  protected guardar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    this.errorForm.set('');
    this.aviso.set('');
    this.guardando.set(true);
    this.api
      .guardarPrograma({ activo: v.activo, solesPorPunto: aNumero(v.solesPorPunto), valorPunto: aNumero(v.valorPunto) })
      .subscribe({
        next: (p) => {
          this.guardando.set(false);
          this.form.reset({
            activo: p.activo,
            solesPorPunto: p.solesPorPunto.toFixed(2),
            valorPunto: p.valorPunto.toFixed(2),
          });
          this.aviso.set('Se guardó el programa de puntos.');
        },
        error: (e: HttpErrorResponse) => {
          this.guardando.set(false);
          this.errorForm.set(
            e.error?.mensaje ??
              (e.status === 403
                ? 'Solo el administrador puede cambiar el programa de puntos.'
                : 'No se pudo guardar. Revisa tu conexión e inténtalo de nuevo.'),
          );
        },
      });
  }

  private actualizarEjemplo(): void {
    const v = this.form.getRawValue();
    this.escrito.set({ activo: v.activo, solesPorPunto: aNumero(v.solesPorPunto), valorPunto: aNumero(v.valorPunto) });
  }
}
