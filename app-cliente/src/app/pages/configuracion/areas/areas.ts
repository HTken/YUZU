import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';

import { Area, ImpresionApi } from '../../../core/impresion.api';

/** Configuración > Áreas de preparación: la Cocina y las que se agreguen (Bar, Parrilla...). */
@Component({
  selector: 'app-areas',
  imports: [RouterLink],
  templateUrl: './areas.html',
  styleUrl: './areas.css',
})
export class Areas implements OnInit {
  private readonly api = inject(ImpresionApi);

  protected readonly areas = signal<Area[]>([]);
  protected readonly cargando = signal(true);
  protected readonly ocupado = signal(false);
  protected readonly error = signal('');
  protected readonly editando = signal<number | null>(null);

  ngOnInit(): void {
    this.api.areas().subscribe({
      next: (areas) => {
        this.areas.set(areas);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudieron cargar las áreas. Inténtalo de nuevo.');
      },
    });
  }

  protected crear(entrada: HTMLInputElement): void {
    this.enviar(this.api.crearArea(entrada.value), () => (entrada.value = ''));
  }

  protected renombrar(area: Area, nombre: string): void {
    this.enviar(this.api.cambiarArea(area.id, nombre, area.activo), () => this.editando.set(null));
  }

  protected encender(area: Area, activo: boolean): void {
    this.enviar(this.api.cambiarArea(area.id, area.nombre, activo));
  }

  private enviar(peticion: Observable<Area[]>, alTerminar?: () => void): void {
    if (this.ocupado()) {
      return;
    }
    this.ocupado.set(true);
    this.error.set('');
    peticion.subscribe({
      next: (areas) => {
        this.ocupado.set(false);
        this.areas.set(areas);
        alTerminar?.();
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo guardar. Inténtalo de nuevo.');
      },
    });
  }
}
