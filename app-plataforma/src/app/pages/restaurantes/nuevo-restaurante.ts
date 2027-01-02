import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, computed, inject, input, output, signal, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { environment } from '../../../environments/environment';
import { formatearFecha } from '../../core/formato';
import { hoyLima, soles } from '../../core/pagos';
import { PlanInfo, PlataformaApi, RestauranteCreado, RestauranteResumen } from '../../core/plataforma.api';
import { numeroWhatsapp } from '../../core/whatsapp';

/** "Nuevo restaurante" (o sucursal): sus datos, su plan y su administrador, en una sola vista. */
@Component({
  selector: 'app-nuevo-restaurante',
  imports: [ReactiveFormsModule],
  templateUrl: './nuevo-restaurante.html',
  styleUrl: './ventana.css',
})
export class NuevoRestaurante {
  private readonly api = inject(PlataformaApi);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');

  readonly lista = input<RestauranteResumen[]>([]);
  readonly planes = input<PlanInfo[]>([]);
  readonly creado = output<RestauranteCreado>();

  /** ".localhost:4200" en tu PC, ".yuzusato.com" en internet. */
  protected readonly sufijo = environment.urlRestaurante.split('{sub}')[1].replace(/\/$/, '');
  protected readonly soles = soles;
  protected readonly formatearFecha = formatearFecha;
  protected readonly guardando = signal(false);
  protected readonly error = signal('');
  protected readonly verClave = signal(false);

  protected readonly form = this.fb.group({
    nombre: ['', [Validators.required, Validators.maxLength(150)]],
    subdominio: [
      '',
      [Validators.required, Validators.maxLength(63), Validators.pattern(/^[a-z0-9]([a-z0-9-]*[a-z0-9])?$/i)],
    ],
    planId: [0, [Validators.required, Validators.min(1)]],
    diasDePrueba: [14, [Validators.required, Validators.min(0), Validators.max(365)]],
    // El administrador es obligatorio en un restaurante nuevo y opcional en una sucursal (se revisa al confirmar).
    adminUsuario: ['', [Validators.maxLength(60), Validators.pattern(/^[A-Za-z0-9._-]+$/)]],
    adminNombre: ['', [Validators.maxLength(150)]],
    adminClave: ['', [Validators.minLength(8), Validators.maxLength(64)]],
    ruc: ['', Validators.pattern(/^\s*(\d{11})?\s*$/)],
    whatsapp: ['', Validators.maxLength(25)],
    /** 0 = restaurante independiente; si no, de cuál es sucursal. */
    sucursalDe: [0],
    copiarCarta: [true],
  });

  private readonly valores = toSignal(this.form.valueChanges, { initialValue: this.form.getRawValue() });

  /** Los restaurantes que pueden tener sucursales (los que no son sucursal de otro). */
  protected readonly principales = computed(() =>
    this.lista()
      .filter((r) => r.sucursalDe === null)
      .sort((a, b) => a.nombre.localeCompare(b.nombre, 'es')),
  );

  /** "Vence el 16 ene. 2027; después, S/ 90.00 al mes", para revisar antes de crear. */
  protected readonly resumen = computed(() => {
    const v = this.valores();
    const plan = this.planes().find((p) => p.id === Number(v.planId));
    const dias = Number(v.diasDePrueba);
    if (!plan || !Number.isInteger(dias) || dias < 0 || dias > 365) {
      return '';
    }
    const [anio, mes, dia] = hoyLima().split('-').map(Number);
    const vence = new Date(Date.UTC(anio, mes - 1, dia + dias)).toISOString().slice(0, 10);
    return `Primer vencimiento: ${formatearFecha(vence)}. Plan ${plan.nombre}: ${soles(plan.precioMensual)} al mes.`;
  });

  abrir(principal: RestauranteResumen | null = null): void {
    this.error.set('');
    this.verClave.set(false);
    this.form.reset({
      nombre: '',
      subdominio: '',
      planId: this.planes().find((p) => p.activo)?.id ?? 0,
      diasDePrueba: 14,
      adminUsuario: '',
      adminNombre: '',
      adminClave: '',
      ruc: '',
      whatsapp: '',
      sucursalDe: principal ? (principal.sucursalDe ?? principal.id) : 0,
      copiarCarta: true,
    });
    this.dialogo().nativeElement.showModal();
  }

  protected nombreDe(id: number): string {
    return this.lista().find((r) => r.id === id)?.nombre ?? '';
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }

  protected confirmar(): void {
    if (this.guardando()) {
      return;
    }
    this.error.set('');
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.error.set('Revisa los campos marcados.');
      return;
    }
    const v = this.form.getRawValue();
    const esSucursal = v.sucursalDe > 0;
    const usuario = v.adminUsuario.trim();
    const nombre = v.adminNombre.trim();
    const algo = usuario !== '' || nombre !== '' || v.adminClave !== '';
    if ((!esSucursal || algo) && (usuario === '' || nombre === '' || v.adminClave.length < 8)) {
      this.form.markAllAsTouched();
      this.error.set(
        esSucursal
          ? 'Completa el nombre, el usuario y la contraseña del administrador de la sucursal, o deja los tres vacíos.'
          : 'Completa el nombre, el usuario y la contraseña (8 caracteres o más) del administrador.',
      );
      return;
    }
    if (v.whatsapp.trim() && !numeroWhatsapp(v.whatsapp)) {
      this.error.set('Revisa el WhatsApp: un celular de 9 números, o con el código de país.');
      return;
    }

    this.guardando.set(true);
    this.api
      .crear({
        nombre: v.nombre.trim(),
        subdominio: v.subdominio.trim().toLowerCase(),
        planId: v.planId,
        diasDePrueba: v.diasDePrueba,
        adminUsuario: algo ? usuario : null,
        adminNombre: algo ? nombre : null,
        adminClave: algo ? v.adminClave : null,
        sucursalDe: esSucursal ? v.sucursalDe : null,
        copiarCarta: esSucursal && v.copiarCarta,
        ruc: v.ruc.trim() || null,
        whatsapp: v.whatsapp.trim() || null,
      })
      .subscribe({
        next: (c) => {
          this.guardando.set(false);
          this.cerrar();
          this.creado.emit(c);
        },
        error: (e: HttpErrorResponse) => {
          this.guardando.set(false);
          this.error.set(e.error?.mensaje ?? 'No se pudo crear. Revisa tu conexión e inténtalo de nuevo.');
        },
      });
  }
}
