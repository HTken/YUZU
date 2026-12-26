import { Injectable, signal } from '@angular/core';

const CLAVE = 'yuzu.tema';

/** Modo claro u oscuro de este equipo. index.html lo aplica al cargar; aquí se cambia. */
@Injectable({ providedIn: 'root' })
export class Tema {
  readonly oscuro = signal(document.documentElement.getAttribute('data-tema') === 'oscuro');

  constructor() {
    // Si se cambia en otra pestaña, esta también cambia.
    addEventListener('storage', (e) => {
      if (e.key === CLAVE) {
        this.aplicar(e.newValue === 'oscuro');
      }
    });
  }

  alternar(): void {
    const oscuro = !this.oscuro();
    this.aplicar(oscuro);
    try {
      localStorage.setItem(CLAVE, oscuro ? 'oscuro' : 'claro');
    } catch {
      // Sin almacenamiento (modo privado): vale hasta recargar.
    }
  }

  private aplicar(oscuro: boolean): void {
    if (oscuro) {
      document.documentElement.setAttribute('data-tema', 'oscuro');
    } else {
      document.documentElement.removeAttribute('data-tema');
    }
    this.oscuro.set(oscuro);
  }
}
