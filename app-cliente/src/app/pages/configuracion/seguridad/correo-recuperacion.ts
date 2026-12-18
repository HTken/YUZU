import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnInit, inject, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';

import { CorreoCuentaApi, MiCorreo } from '../../../core/correo-cuenta.api';
import { fechaHora, hora } from '../../../core/formato';
import { codigoLimpio, pareceCorreo } from '../../../core/recuperar-clave';

/**
 * Configuración > Seguridad: el correo con el que se recupera la contraseña. Un correo nuevo no se guarda hasta
 * escribir el código de 6 números que le llega; solo con un correo confirmado funciona "¿Olvidaste tu contraseña?".
 */
@Component({
  selector: 'app-correo-recuperacion',
  imports: [ReactiveFormsModule],
  templateUrl: './correo-recuperacion.html',
  // seguridad.css trae la tarjeta, los botones y la ventana tal como están; lo nuevo va en correo-recuperacion.css.
  styleUrls: ['./seguridad.css', './correo-recuperacion.css'],
})
export class CorreoRecuperacion implements OnInit {
  private readonly api = inject(CorreoCuentaApi);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogoCorreo');

  protected readonly hora = hora;
  protected readonly fechaHora = fechaHora;

  protected readonly estado = signal<MiCorreo | null>(null);
  protected readonly errorCarga = signal('');
  protected readonly paso = signal<'correo' | 'codigo'>('correo');
  protected readonly trabajando = signal(false);
  protected readonly error = signal('');
  protected readonly listo = signal(false);

  protected readonly form = this.fb.group({
    correo: [''],
    codigo: [''],
  });

  ngOnInit(): void {
    this.api.miCorreo().subscribe({
      next: (e) => this.estado.set(e),
      error: (e: HttpErrorResponse) =>
        this.errorCarga.set(e.error?.mensaje ?? 'No se pudo cargar tu correo. Recarga la página.'),
    });
  }

  /** Escribir un correo (el de ahora si está sin confirmar, o uno nuevo). */
  protected abrirCorreo(usarElActual: boolean): void {
    const e = this.estado();
    this.form.reset({ correo: usarElActual ? (e?.correo ?? '') : '', codigo: '' });
    this.error.set('');
    this.listo.set(false);
    this.paso.set('correo');
    this.abrir();
  }

  /** Ya se mandó un código: escribirlo. */
  protected abrirCodigo(): void {
    this.form.patchValue({ codigo: '' });
    this.error.set('');
    this.listo.set(false);
    this.paso.set('codigo');
    this.abrir();
  }

  protected enviar(correo = this.form.getRawValue().correo): void {
    if (this.trabajando()) {
      return;
    }
    if (!pareceCorreo(correo)) {
      this.error.set('Escribe un correo válido, por ejemplo: nombre@gmail.com');
      return;
    }
    this.trabajando.set(true);
    this.error.set('');
    this.api.pedirCodigoCorreo(correo.trim()).subscribe({
      next: (e) => {
        this.trabajando.set(false);
        this.estado.set(e);
        this.form.patchValue({ codigo: '' });
        this.paso.set('codigo');
      },
      error: (e: HttpErrorResponse) => {
        this.trabajando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo mandar el código. Inténtalo de nuevo.');
      },
    });
  }

  protected reenviar(): void {
    const pendiente = this.estado()?.pendiente;
    if (pendiente) {
      this.enviar(pendiente);
    }
  }

  protected confirmar(): void {
    if (this.trabajando()) {
      return;
    }
    const codigo = codigoLimpio(this.form.getRawValue().codigo);
    if (!codigo) {
      this.error.set('Escribe los 6 números del código que te llegó al correo.');
      return;
    }
    this.trabajando.set(true);
    this.error.set('');
    this.api.confirmarCorreo(codigo).subscribe({
      next: (e) => {
        this.trabajando.set(false);
        this.estado.set(e);
        this.cerrar();
        this.listo.set(true);
      },
      error: (e: HttpErrorResponse) => {
        this.trabajando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo confirmar el correo. Inténtalo de nuevo.');
        this.form.patchValue({ codigo: '' });
      },
    });
  }

  private abrir(): void {
    const d = this.dialogo().nativeElement;
    if (!d.open) {
      d.showModal();
    }
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }
}
