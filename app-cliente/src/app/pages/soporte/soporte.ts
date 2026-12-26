import { Location } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';

import { AuthService } from '../../core/auth.service';

/**
 * Entrada del soporte de YUZU: la consola abre esta página con un código de un solo uso en la dirección
 * (/soporte#codigo=…). Se cambia por la sesión y se entra al sistema; aquí no se escribe ninguna contraseña.
 */
@Component({
  selector: 'app-soporte',
  template: `
    <main class="soporte-entrando">
      @if (error()) {
        <p role="alert">{{ error() }}</p>
      } @else {
        <p role="status">Entrando como soporte de YUZU…</p>
      }
    </main>
  `,
  styles: `
    .soporte-entrando {
      min-height: 100dvh;
      display: grid;
      place-items: center;
      padding: 24px;
      text-align: center;
      font-weight: 600;
    }

    p {
      max-width: 420px;
      margin: 0;
    }
  `,
})
export class Soporte implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly location = inject(Location);

  protected readonly error = signal('');

  ngOnInit(): void {
    const codigo = new URLSearchParams(this.route.snapshot.fragment ?? '').get('codigo');
    if (!codigo) {
      this.error.set('Falta el código de soporte. Vuelve a la consola y toca «Entrar como soporte».');
      return;
    }
    // El código sale de la barra de direcciones y del historial del navegador.
    this.location.replaceState('/soporte');
    this.auth.entrarComoSoporte(codigo).subscribe({
      next: () => void this.router.navigateByUrl('/', { replaceUrl: true }),
      error: (e: HttpErrorResponse) =>
        this.error.set(e.error?.mensaje ?? 'No se pudo conectar con el servidor. Inténtalo de nuevo.'),
    });
  }
}
