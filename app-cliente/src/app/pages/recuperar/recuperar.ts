import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { AuthService } from '../../core/auth.service';
import { CorreoCuentaApi } from '../../core/correo-cuenta.api';
import { CLAVE_MAXIMA, CLAVE_MINIMA, codigoLimpio, problemaClaveNueva } from '../../core/recuperar-clave';

/**
 * "Olvidé mi contraseña" (sin sesión): 1) el usuario pide un código, que llega a su correo confirmado; 2) escribe el
 * código y su contraseña nueva. Al terminar vuelve al login con un aviso.
 */
@Component({
  selector: 'app-recuperar',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './recuperar.html',
  // login.css trae el diseño del inicio de sesión tal como está; lo nuevo va en recuperar.css.
  styleUrls: ['../login/login.css', './recuperar.css'],
})
export class Recuperar {
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly auth = inject(AuthService);
  private readonly api = inject(CorreoCuentaApi);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  protected readonly CLAVE_MINIMA = CLAVE_MINIMA;
  protected readonly CLAVE_MAXIMA = CLAVE_MAXIMA;

  /** Restaurante tomado de la dirección (demo.localhost). Sin él no se puede recuperar: se vuelve al login. */
  protected readonly subdominioFijo = this.auth.subdominioDelHost();
  /** Diez gajos, uno cada 36 grados, para dibujar la rodaja de yuzu (igual que en el login). */
  protected readonly gajos = Array.from({ length: 10 }, (_, i) => i * 36);

  protected readonly paso = signal<'usuario' | 'codigo'>('usuario');
  protected readonly cargando = signal(false);
  protected readonly error = signal('');
  /** Lo que respondió el servidor al pedir el código (es el mismo mensaje exista o no el usuario). */
  protected readonly aviso = signal('');
  protected readonly verClaves = signal(false);

  protected readonly form = this.fb.group({
    subdominio: [this.subdominioFijo, Validators.required],
    usuario: [this.route.snapshot.queryParamMap.get('usuario') ?? '', Validators.required],
    codigo: [''],
    nueva: [''],
    repetida: [''],
  });

  constructor() {
    if (!this.subdominioFijo) {
      void this.router.navigateByUrl('/login', { replaceUrl: true });
    }
  }

  protected pedir(otraVez = false): void {
    if (this.cargando()) {
      return;
    }
    const { subdominio, usuario } = this.form.getRawValue();
    if (!subdominio.trim() || !usuario.trim()) {
      this.form.controls.usuario.markAsTouched();
      return;
    }
    this.cargando.set(true);
    this.error.set('');
    this.api.pedirCodigoRecuperacion(subdominio.trim(), usuario.trim()).subscribe({
      next: (mensaje) => {
        this.cargando.set(false);
        this.aviso.set(otraVez ? 'Te mandamos otro código. ' + mensaje : mensaje);
        this.form.patchValue({ codigo: '' });
        this.paso.set('codigo');
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.error.set(this.mensajeDeError(e, 'No se pudo pedir el código. Inténtalo de nuevo.'));
      },
    });
  }

  protected cambiar(): void {
    if (this.cargando()) {
      return;
    }
    const v = this.form.getRawValue();
    const codigo = codigoLimpio(v.codigo);
    if (!codigo) {
      this.error.set('Escribe los 6 números del código que te llegó al correo.');
      return;
    }
    const problema = problemaClaveNueva(v.usuario, v.nueva, v.repetida);
    if (problema) {
      this.error.set(problema);
      return;
    }
    this.cargando.set(true);
    this.error.set('');
    this.api.recuperar(v.subdominio.trim(), v.usuario.trim(), codigo, v.nueva).subscribe({
      next: () => {
        this.cargando.set(false);
        void this.router.navigate(['/login'], { queryParams: { recuperada: 1, usuario: v.usuario.trim() } });
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.error.set(this.mensajeDeError(e, 'No se pudo cambiar la contraseña. Inténtalo de nuevo.'));
        // Si el código estaba mal, se borra para escribirlo otra vez; la contraseña nueva se deja.
        if (e.status === 400 && String(e.error?.mensaje ?? '').startsWith('El código')) {
          this.form.patchValue({ codigo: '' });
        }
      },
    });
  }

  protected otroUsuario(): void {
    this.paso.set('usuario');
    this.error.set('');
    this.aviso.set('');
    this.form.patchValue({ codigo: '', nueva: '', repetida: '' });
  }

  private mensajeDeError(e: HttpErrorResponse, siNoHay: string): string {
    if (e.status === 0) {
      return 'No se pudo conectar con el servidor. Revisa tu internet e inténtalo de nuevo.';
    }
    return e.error?.mensaje ?? siNoHay;
  }
}
