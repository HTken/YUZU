import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, input, output, signal } from '@angular/core';
import { AbstractControl, NonNullableFormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';

import { Cliente, ClienteRequest, ClientesApi } from '../../core/clientes.api';
import { celularValido, correoValido, dniValido } from '../../core/clientes';

function validar(prueba: (texto: string) => boolean, error: string) {
  return (control: AbstractControl<string>): ValidationErrors | null =>
    prueba(control.value ?? '') ? null : { [error]: true };
}

/**
 * El formulario para registrar o editar un cliente. Se usa en la pantalla de Clientes y al elegir el cliente de una
 * cuenta. Guarda por su cuenta y avisa con "guardado"; quien lo usa decide qué hacer después.
 */
@Component({
  selector: 'app-cliente-form',
  imports: [ReactiveFormsModule],
  templateUrl: './cliente-form.html',
  styleUrl: './cliente-form.css',
})
export class ClienteForm {
  private readonly api = inject(ClientesApi);
  private readonly fb = inject(NonNullableFormBuilder);

  /** El cliente que se edita; null para registrar uno nuevo. */
  readonly cliente = input<Cliente | null>(null);
  /** El texto del botón de guardar. */
  readonly textoGuardar = input('Guardar');

  readonly guardado = output<Cliente>();
  readonly cancelado = output<void>();

  protected readonly ocupado = signal(false);
  protected readonly error = signal('');

  protected readonly form = this.fb.group({
    dni: ['', [Validators.required, validar(dniValido, 'dni')]],
    nombre: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(120)]],
    celular: ['', validar(celularValido, 'celular')],
    correo: ['', [Validators.maxLength(150), validar(correoValido, 'correo')]],
    cumpleanos: [''],
    notas: ['', Validators.maxLength(300)],
  });

  /** Deja el formulario listo: con los datos del cliente que se edita, o vacío (con el DNI que ya se escribió). */
  preparar(cliente: Cliente | null, dniInicial = ''): void {
    this.error.set('');
    this.ocupado.set(false);
    this.form.reset({
      dni: cliente?.dni ?? dniInicial,
      nombre: cliente?.nombre ?? '',
      celular: cliente?.celular ?? '',
      correo: cliente?.correo ?? '',
      cumpleanos: cliente?.cumpleanos ?? '',
      notas: cliente?.notas ?? '',
    });
  }

  protected invalido(campo: keyof typeof this.form.controls): boolean {
    const control = this.form.controls[campo];
    return control.invalid && control.touched;
  }

  protected guardar(): void {
    if (this.ocupado()) {
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const datos: ClienteRequest = {
      dni: v.dni.replace(/\s+/g, ''),
      nombre: v.nombre.trim(),
      celular: v.celular.trim() || null,
      correo: v.correo.trim() || null,
      cumpleanos: v.cumpleanos || null,
      notas: v.notas.trim() || null,
    };
    const actual = this.cliente();
    const peticion = actual ? this.api.actualizar(actual.id, datos) : this.api.crear(datos);

    this.error.set('');
    this.ocupado.set(true);
    peticion.subscribe({
      next: (cliente) => {
        this.ocupado.set(false);
        this.guardado.emit(cliente);
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(false);
        this.error.set(
          e.error?.mensaje ??
            (e.status === 403
              ? 'Tu rol no tiene permiso para hacer esto.'
              : 'No se pudo guardar el cliente. Revisa tu conexión e inténtalo de nuevo.'),
        );
      },
    });
  }

  protected cancelar(): void {
    this.cancelado.emit();
  }
}
