import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';

import { AvisoListos, EnVivo } from '../../core/en-vivo.service';
import { Sonido } from '../../core/sonido';

interface AvisoEnPantalla {
  pedidoId: number;
  mesaId: number | null;
  texto: string;
  platos: number;
  etiqueta: string;
  esMesa: boolean;
}

/** Como mucho se ven estos avisos a la vez (los más nuevos arriba). */
const MAXIMO_AVISOS = 5;

/**
 * Avisos "Mesa 3: 2 platos listos para servir" para el mozo que abrió la cuenta, en cualquier pantalla en la que esté.
 * Tocarlo abre esa cuenta. Suena (y vibra en el celular) si el sonido de avisos está activado.
 */
@Component({
  selector: 'app-avisos-listos',
  templateUrl: './avisos-listos.html',
  styleUrl: './avisos-listos.css',
})
export class AvisosListos {
  private readonly enVivo = inject(EnVivo);
  private readonly sonido = inject(Sonido);
  private readonly router = inject(Router);

  protected readonly avisos = signal<AvisoEnPantalla[]>([]);

  constructor() {
    this.enVivo.listos.pipe(takeUntilDestroyed()).subscribe((aviso) => this.agregar(aviso));
  }

  private agregar(aviso: AvisoListos): void {
    const anterior = this.avisos().find((a) => a.pedidoId === aviso.pedidoId);
    const platos = (anterior?.platos ?? 0) + aviso.platos;
    const esMesa = aviso.tipo === 'MESA' && aviso.mesaId !== null;
    const nuevo: AvisoEnPantalla = {
      pedidoId: aviso.pedidoId,
      mesaId: aviso.mesaId,
      etiqueta: aviso.etiqueta,
      platos,
      esMesa,
      texto: textoAviso(aviso.etiqueta, platos, esMesa),
    };
    this.avisos.update((lista) =>
      [nuevo, ...lista.filter((a) => a.pedidoId !== aviso.pedidoId)].slice(0, MAXIMO_AVISOS),
    );

    if (this.sonido.activado('avisos')()) {
      this.sonido.pitar('listo');
      try {
        navigator.vibrate?.([150, 80, 150]);
      } catch {
        // Sin vibración en este equipo.
      }
    }
  }

  protected abrir(aviso: AvisoEnPantalla): void {
    this.quitar(aviso);
    if (aviso.esMesa) {
      // Si ya está en la pantalla de otra mesa, Angular reutilizaría la pantalla: se pasa por el mapa para recargarla.
      void this.router
        .navigateByUrl('/mesas', { skipLocationChange: true })
        .then(() => this.router.navigate(['/mesas', aviso.mesaId]));
    } else {
      void this.router
        .navigateByUrl('/llevar', { skipLocationChange: true })
        .then(() => this.router.navigate(['/llevar', aviso.pedidoId]));
    }
  }

  protected quitar(aviso: AvisoEnPantalla): void {
    this.avisos.update((lista) => lista.filter((a) => a.pedidoId !== aviso.pedidoId));
  }
}

/** "Mesa 3: 1 plato listo para servir", "Delivery N.° 4: 2 platos listos". */
export function textoAviso(etiqueta: string, platos: number, esMesa: boolean): string {
  const cuantos = platos === 1 ? '1 plato listo' : `${platos} platos listos`;
  return `${etiqueta}: ${cuantos}${esMesa ? ' para servir' : ''}`;
}
