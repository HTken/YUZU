import { DestroyRef, Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { AuthService } from './auth.service';
import { imprimirDocumentoDe } from './documentos';
import { EnVivo } from './en-vivo.service';
import { ImpresionApi } from './impresion.api';

/** Qué saca solo este equipo (el que tiene la impresora). Se guarda en el propio equipo. */
export interface ConfigImpresora {
  /** Áreas cuyas comandas salen aquí (0 = Cocina). */
  areas: number[];
  precuentas: boolean;
  /** Desde cuándo está activada: lo anterior no sale. */
  desde: string | null;
}

const APAGADA: ConfigImpresora = { areas: [], precuentas: false, desde: null };

/** Por si se corta la conexión en vivo: igual se revisa cada 10 segundos. */
const REVISAR_CADA_MS = 10000;

/**
 * La "impresora de este equipo": cuando está activada, las comandas (y las precuentas, si se marcó) que mandan los
 * mozos desde sus celulares salen solas aquí. El servidor marca cada una como tomada, así no sale dos veces.
 */
@Injectable({ providedIn: 'root' })
export class EstacionImpresion {
  private readonly api = inject(ImpresionApi);
  private readonly auth = inject(AuthService);
  private readonly enVivo = inject(EnVivo);

  private readonly actual = signal<ConfigImpresora>(APAGADA);
  readonly config = this.actual.asReadonly();
  readonly activa = computed(() => this.actual().areas.length > 0 || this.actual().precuentas);

  private ocupada = false;
  private otraVez = false;

  /** Se llama al entrar al sistema (lo hace el menú principal). */
  iniciar(destruccion: DestroyRef): void {
    this.actual.set(this.leer());
    this.enVivo.alCambiar(['IMPRESION'], destruccion, () => void this.procesar());
    const reloj = setInterval(() => void this.procesar(), REVISAR_CADA_MS);
    destruccion.onDestroy(() => clearInterval(reloj));
    void this.procesar();
  }

  async guardar(areas: number[], precuentas: boolean): Promise<void> {
    const activa = areas.length > 0 || precuentas;
    let desde = activa ? this.actual().desde : null;
    if (activa && !desde) {
      try {
        desde = (await firstValueFrom(this.api.ahora())).ahora;
      } catch {
        // Sin conexión: la hora de este equipo, con 5 minutos de margen por si su reloj está adelantado.
        desde = new Date(Date.now() - 5 * 60 * 1000).toISOString();
      }
    }
    const config: ConfigImpresora = { areas, precuentas, desde };
    this.actual.set(config);
    try {
      localStorage.setItem(this.clave(), JSON.stringify(config));
    } catch {
      // Sin almacenamiento: se queda activada hasta cerrar la pestaña.
    }
    void this.procesar();
  }

  /** Saca, una por una, las hojas que estén esperando. */
  private async procesar(): Promise<void> {
    if (!this.activa()) {
      return;
    }
    if (this.ocupada) {
      this.otraVez = true;
      return;
    }
    this.ocupada = true;
    try {
      const { areas, precuentas, desde } = this.actual();
      const pendientes = await firstValueFrom(this.api.pendientes(areas, precuentas, desde));
      for (const documento of pendientes) {
        try {
          await firstValueFrom(this.api.tomar(documento.id));
        } catch {
          continue; // Otro equipo la tomó antes.
        }
        await imprimirDocumentoDe(documento);
      }
    } catch {
      // Sin conexión o sin permiso: se vuelve a intentar en la siguiente vuelta.
    } finally {
      this.ocupada = false;
      if (this.otraVez) {
        this.otraVez = false;
        void this.procesar();
      }
    }
  }

  private clave(): string {
    return `yuzu_impresora_${this.auth.subdominioActual() ?? ''}`;
  }

  private leer(): ConfigImpresora {
    try {
      const guardado = JSON.parse(localStorage.getItem(this.clave()) ?? 'null') as Partial<ConfigImpresora> | null;
      if (guardado && Array.isArray(guardado.areas)) {
        return {
          areas: guardado.areas.filter((a) => typeof a === 'number'),
          precuentas: guardado.precuentas === true,
          desde: typeof guardado.desde === 'string' ? guardado.desde : null,
        };
      }
    } catch {
      // Dato dañado o sin almacenamiento: apagada.
    }
    return APAGADA;
  }
}
