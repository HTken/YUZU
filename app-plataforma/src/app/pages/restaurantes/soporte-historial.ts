import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';

import { fechaHoraLima } from '../../core/formato';
import { AccesoSoporte, PlataformaApi } from '../../core/plataforma.api';

/** Las últimas entradas de soporte a los sistemas de los clientes (solo se ve en la consola). */
@Component({
  selector: 'app-soporte-historial',
  template: `
    <dialog #dialogo aria-labelledby="titulo-historial">
      <h2 id="titulo-historial">Historial de soporte</h2>
      <p class="texto">Las últimas 50 veces que se entró al sistema de un cliente.</p>

      @if (cargando()) {
        <p class="aviso-estado">Cargando…</p>
      } @else if (error()) {
        <p class="aviso-estado con-error" role="alert">{{ error() }}</p>
      } @else if (lista().length === 0) {
        <p class="aviso-estado">Todavía no has entrado como soporte a ningún restaurante.</p>
      } @else {
        <ul class="accesos">
          @for (a of lista(); track a.id) {
            <li>
              <strong>{{ a.restaurante }}</strong>
              <span>{{ fechaHoraLima(a.entradoEn) }} · {{ a.administrador }}</span>
            </li>
          }
        </ul>
      }

      <div class="botones">
        <button type="button" class="secundario" (click)="dialogo.close()">Cerrar</button>
      </div>
    </dialog>
  `,
  styleUrls: ['./restaurantes.css'],
  styles: `
    .accesos {
      margin: 0 0 16px;
      padding: 0;
      list-style: none;
      max-height: 55vh;
      overflow-y: auto;
    }

    .accesos li {
      display: flex;
      flex-direction: column;
      padding: 8px 0;
      border-bottom: 1px solid var(--borde);
    }

    .accesos span {
      color: var(--texto-suave);
      font-size: 0.9rem;
    }
  `,
})
export class SoporteHistorial {
  private readonly api = inject(PlataformaApi);
  private readonly dialogo = viewChild.required<ElementRef<HTMLDialogElement>>('dialogo');

  protected readonly fechaHoraLima = fechaHoraLima;
  protected readonly lista = signal<AccesoSoporte[]>([]);
  protected readonly cargando = signal(false);
  protected readonly error = signal('');

  abrir(): void {
    this.cargando.set(true);
    this.error.set('');
    this.dialogo().nativeElement.showModal();
    this.api.accesosSoporte().subscribe({
      next: (lista) => {
        this.lista.set(lista);
        this.cargando.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.cargando.set(false);
        this.error.set(e.error?.mensaje ?? 'No se pudo cargar el historial. Cierra y vuelve a abrirlo.');
      },
    });
  }
}
