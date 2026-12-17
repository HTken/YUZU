import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';

import { soles } from '../../core/formato';
import { Mesa, MesasApi, Salon } from '../../core/mesas.api';
import { horaReserva, textoCorto } from '../../core/reservas';
import { VentasEnCurso } from '../../core/ventas';

/** "3 pedidos", "1 pedido". */
function cuantos(n: number, uno: string, varios: string): string {
  return `${n} ${n === 1 ? uno : varios}`;
}

/**
 * Puntos de venta: cómo están ahora las mesas, los pedidos para llevar y delivery y las reservas de hoy, con un botón
 * para entrar a cada uno. Los números son los del menú "Ventas" y se actualizan solos (en vivo).
 */
@Component({
  selector: 'app-ventas',
  imports: [RouterLink],
  templateUrl: './ventas.html',
  styleUrls: ['./ventas.css', './ventas-canales.css'],
})
export class Ventas implements OnInit {
  private readonly mesasApi = inject(MesasApi);
  protected readonly ventas = inject(VentasEnCurso);

  protected readonly soles = soles;
  protected readonly cuantos = cuantos;
  protected readonly horaReserva = horaReserva;
  protected readonly textoCorto = textoCorto;

  /** null mientras cargan (así no se ve "0 mesas" por un momento). */
  private readonly mesas = signal<Mesa[] | null>(null);
  private readonly salones = signal<Salon[] | null>(null);

  protected readonly totalMesas = computed(() => this.mesas()?.filter((m) => m.activo).length ?? null);
  /** "Salón principal · Terraza": los salones que tienen mesas activas. */
  protected readonly textoSalones = computed(() => {
    const lista = this.salones();
    if (lista === null) {
      return '';
    }
    const nombres = lista
      .filter((s) => s.activo && s.mesasActivas > 0)
      .sort((a, b) => a.orden - b.orden)
      .map((s) => s.nombre);
    return nombres.length > 0 ? nombres.join(' · ') : 'Atención en el local';
  });

  ngOnInit(): void {
    // Los contadores ya los mantiene al día el menú; aquí solo se piden de nuevo al entrar.
    this.ventas.cargar();
    forkJoin({
      mesas: this.mesasApi.mesas().pipe(catchError(() => of([] as Mesa[]))),
      salones: this.mesasApi.salones().pipe(catchError(() => of([] as Salon[]))),
    }).subscribe(({ mesas, salones }) => {
      this.mesas.set(mesas);
      this.salones.set(salones);
    });
  }
}
