import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnInit, inject, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';

import { AuthService } from '../../core/auth.service';
import { CLAVE_MAXIMA, CLAVE_MINIMA, problemaClaveNueva } from '../../core/clave';
import { CuentaApi, CuentaPlataforma } from '../../core/cuenta.api';
import { fechaHoraLima } from '../../core/formato';

/**
 * Mi cuenta > Contraseña: el SUPERADMIN cambia su propia contraseña. Pide la actual; al cambiarla, sus otras sesiones
 * abiertas de la consola se cierran y esta sigue (el backend manda la cookie nueva).
 */
@Component({
  selector: 'app-cambiar-clave',
  imports: [ReactiveFormsModule],
  templateUrl: './cambiar-clave.html',
  // cuenta.css trae la tarjeta, los botones y la ventana de Mi cuenta tal como están; lo nuevo va en cambiar-clave.css.
  styleUrls: ['./cuenta.css', './cambiar-clave.css'],
})
export class CambiarClave implements OnInit {
  private readonly api = inject(CuentaApi);
  private readonly auth = inject(AuthService);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogoClave');

  protected readonly CLAVE_MINIMA = CLAVE_MINIMA;
  protected readonly CLAVE_MAXIMA = CLAVE_MAXIMA;
  protected readonly fechaHoraLima = fechaHoraLima;

  protected readonly cuenta = signal<CuentaPlataforma | null>(null);
  protected readonly guardando = signal(false);
  protected readonly error = signal('');
  protected readonly verClaves = signal(false);
  /** Después de cambiarla: el aviso de que se cerraron las otras sesiones. */
  protected readonly recienCambiada = signal(false);

  protected readonly form = this.fb.group({
    actual: [''],
    nueva: [''],
    repetida: [''],
  });

  ngOnInit(): void {
    this.api.cuenta().subscribe({
      next: (c) => this.cuenta.set(c),
      // Sin la fecha del último cambio igual se puede cambiar la contraseña: no hace falta avisar.
      error: () => this.cuenta.set(null),
    });
  }

  protected abrir(): void {
    this.form.reset({ actual: '', nueva: '', repetida: '' });
    this.error.set('');
    this.verClaves.set(false);
    this.recienCambiada.set(false);
    const d = this.dialogo().nativeElement;
    if (!d.open) {
      d.showModal();
    }
  }

  protected cerrar(): void {
    this.dialogo().nativeElement.close();
  }

  /** Al cerrar la ventana (también con Esc), no quedan contraseñas escritas en el formulario. */
  protected alCerrar(): void {
    this.form.reset({ actual: '', nueva: '', repetida: '' });
    this.error.set('');
  }

  protected guardar(): void {
    if (this.guardando()) {
      return;
    }
    const { actual, nueva, repetida } = this.form.getRawValue();
    const problema = problemaClaveNueva(this.auth.sesion()?.usuario ?? '', actual, nueva, repetida);
    if (problema) {
      this.error.set(problema);
      return;
    }

    this.guardando.set(true);
    this.error.set('');
    this.api.cambiarClave(actual, nueva).subscribe({
      next: (c) => {
        this.guardando.set(false);
        this.cuenta.set(c);
        this.cerrar();
        this.recienCambiada.set(true);
      },
      error: (e: HttpErrorResponse) => {
        this.guardando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo cambiar la contraseña. Inténtalo de nuevo.');
        // Si la actual estaba mal, se borra para escribirla otra vez; la nueva se deja.
        if (e.status === 400 && (e.error?.mensaje ?? '').startsWith('La contraseña actual')) {
          this.form.controls.actual.setValue('');
        }
      },
    });
  }
}
