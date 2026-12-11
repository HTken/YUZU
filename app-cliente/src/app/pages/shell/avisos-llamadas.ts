import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import { filter } from 'rxjs';

import { EnVivo } from '../../core/en-vivo.service';
import { LlamadaMesa, LlamadasApi } from '../../core/llamadas.api';
import { Sonido } from '../../core/sonido';

/**
 * Los avisos de la carta QR para el personal: "Mesa 3 llama al mozo", "Mesa 3 pide la cuenta". Se ven en cualquier
 * pantalla (arriba a la derecha), suenan y vibran. "Voy" los quita de todas las pantallas; tocar el texto abre la mesa.
 */
@Component({
  selector: 'app-avisos-llamadas',
  templateUrl: './avisos-llamadas.html',
  styleUrl: './avisos-llamadas.css',
})
export class AvisosLlamadas implements OnInit {
  private readonly api = inject(LlamadasApi);
  private readonly enVivo = inject(EnVivo);
  private readonly sonido = inject(Sonido);
  private readonly router = inject(Router);
  private readonly destruccion = inject(DestroyRef);

  protected readonly llamadas = signal<LlamadaMesa[]>([]);
  protected readonly ocupado = signal<number | null>(null);
  protected readonly ahora = signal(Date.now());

  constructor() {
    // Una llamada nueva (o alguien que insiste): suena y queda arriba.
    this.enVivo.llamadas.pipe(takeUntilDestroyed()).subscribe((llamada) => {
      this.ahora.set(Date.now());
      this.llamadas.update((lista) => [llamada, ...lista.filter((l) => l.id !== llamada.id)]);
      this.avisar();
    });
    // Alguien tocó "Voy" en otro equipo, o se reconectó: se vuelve a pedir la lista.
    this.enVivo.cambios
      .pipe(
        filter((temas) => temas.includes('LLAMADAS')),
        takeUntilDestroyed(),
      )
      .subscribe(() => this.cargar());
  }

  ngOnInit(): void {
    this.cargar();
    // Para que "hace 2 min" avance, y por si se corta lo en vivo.
    const reloj = setInterval(() => {
      this.ahora.set(Date.now());
      this.cargar();
    }, 30000);
    this.destruccion.onDestroy(() => clearInterval(reloj));
  }

  private cargar(): void {
    this.api.pendientes().subscribe({
      // Las más nuevas arriba.
      next: (lista) => this.llamadas.set([...lista].reverse()),
      error: () => {
        // Sin conexión (o un servidor de antes de la carta QR): se queda lo que había.
      },
    });
  }

  /** "hace un momento", "hace 3 min" (desde la última vez que tocaron el botón). */
  protected hace(l: LlamadaMesa): string {
    const minutos = Math.floor((this.ahora() - new Date(l.ultimoAvisoEn).getTime()) / 60000);
    return minutos < 1 ? 'hace un momento' : `hace ${minutos} min`;
  }

  protected voy(l: LlamadaMesa): void {
    if (this.ocupado() !== null) {
      return;
    }
    this.ocupado.set(l.id);
    this.api.atender(l.id).subscribe({
      next: (lista) => {
        this.ocupado.set(null);
        this.llamadas.set([...lista].reverse());
      },
      error: (e: HttpErrorResponse) => {
        this.ocupado.set(null);
        if (e.status === 404) {
          this.llamadas.update((lista) => lista.filter((x) => x.id !== l.id));
        }
      },
    });
  }

  /** Abre la mesa (y la da por atendida: quien la abre es quien va). */
  protected abrir(l: LlamadaMesa): void {
    this.voy(l);
    void this.router
      .navigateByUrl('/mesas', { skipLocationChange: true })
      .then(() => this.router.navigate(['/mesas', l.mesaId]));
  }

  private avisar(): void {
    if (!this.sonido.activado('avisos')()) {
      return;
    }
    this.sonido.pitar('llamada');
    try {
      navigator.vibrate?.([120, 60, 120, 60, 200]);
    } catch {
      // Sin vibración en este equipo.
    }
  }
}
