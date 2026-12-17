import { DestroyRef, Injectable, inject, signal } from '@angular/core';
import { catchError, forkJoin, of } from 'rxjs';

import { EnVivo } from './en-vivo.service';
import { hoyLima } from './periodo';
import { PedidoLlevar, PedidoResumen, PedidosApi } from './pedidos.api';
import { Reserva, ReservasApi } from './reservas.api';

/** Las rutas que son puntos de venta: el grupo "Ventas" del menú se abre solo al entrar a cualquiera de ellas. */
const RUTAS_VENTAS = ['/ventas', '/mesas', '/llevar', '/reservas'];

export function esRutaDeVentas(url: string): boolean {
  const ruta = url.split(/[?#]/)[0];
  return RUTAS_VENTAS.some((r) => ruta === r || ruta.startsWith(r + '/'));
}

/** Cómo está ahora cada punto de venta (mesas, para llevar y delivery, reservas de hoy). */
export interface ResumenVentas {
  /** Mesas con una cuenta abierta (también las que están unidas a otra cuenta). */
  mesasOcupadas: number;
  /** Cuentas abiertas en mesas. */
  cuentasMesa: number;
  /** Lo que suman esas cuentas. */
  enCuentasMesa: number;
  /** Platos que cocina ya dejó listos y falta servir. */
  listosParaServir: number;
  llevar: {
    preparacion: number;
    listos: number;
    enCamino: number;
    entregadosHoy: number;
    /** Sin entregar todavía (en preparación, listos o en camino). */
    activos: number;
    /** De esos, los que falta cobrar y cuánto suman. */
    porCobrar: number;
    enCuentas: number;
  };
  reservas: {
    /** Las de hoy que no se cancelaron. */
    hoy: number;
    personas: number;
    porLlegar: number;
    llegaron: number;
    /** La próxima que todavía no llega, o null. */
    proxima: Reserva | null;
  };
}

/** Los números de cada punto de venta, a partir de lo mismo que muestran sus pantallas. */
export function calcularResumen(abiertos: PedidoResumen[], llevar: PedidoLlevar[], reservas: Reserva[]): ResumenVentas {
  const ocupadas = new Set<number>();
  let enCuentasMesa = 0;
  let listos = 0;
  for (const p of abiertos) {
    if (p.mesaId !== null && p.mesaId !== undefined) {
      ocupadas.add(p.mesaId);
    }
    (p.mesasUnidas ?? []).forEach((m) => ocupadas.add(m));
    enCuentasMesa += p.total;
    listos += p.listos;
  }

  const activos = llevar.filter((p) => p.entrega.etapa !== 'ENTREGADO');
  const porCobrar = activos.filter((p) => p.estado === 'ABIERTO');

  const validas = reservas.filter((r) => r.estado !== 'CANCELADA');
  const pendientes = validas
    .filter((r) => r.estado === 'PENDIENTE')
    .sort((a, b) => a.fechaHora.localeCompare(b.fechaHora));

  return {
    mesasOcupadas: ocupadas.size,
    cuentasMesa: abiertos.length,
    enCuentasMesa,
    listosParaServir: listos,
    llevar: {
      preparacion: activos.filter((p) => p.entrega.etapa === 'EN_PREPARACION').length,
      listos: activos.filter((p) => p.entrega.etapa === 'LISTO').length,
      enCamino: activos.filter((p) => p.entrega.etapa === 'EN_CAMINO').length,
      entregadosHoy: llevar.length - activos.length,
      activos: activos.length,
      porCobrar: porCobrar.length,
      enCuentas: porCobrar.reduce((suma, p) => suma + p.total, 0),
    },
    reservas: {
      hoy: validas.length,
      personas: validas.reduce((suma, r) => suma + r.personas, 0),
      porLlegar: pendientes.length,
      llegaron: validas.filter((r) => r.estado === 'LLEGO').length,
      proxima: pendientes[0] ?? null,
    },
  };
}

/**
 * Lo que pasa ahora en los puntos de venta, para los contadores del menú "Ventas" y la página Puntos de venta. El menú
 * lo sigue (se actualiza en vivo cuando cambia un pedido o una reserva, y cada minuto por si se cortó la conexión); la
 * página solo lo lee.
 */
@Injectable({ providedIn: 'root' })
export class VentasEnCurso {
  private readonly pedidos = inject(PedidosApi);
  private readonly reservas = inject(ReservasApi);
  private readonly enVivo = inject(EnVivo);

  private readonly estado = signal<ResumenVentas | null>(null);
  readonly resumen = this.estado.asReadonly();

  /** Carga ya y se mantiene al día mientras exista quien lo pidió (el menú). */
  seguir(destruccion: DestroyRef): void {
    this.cargar();
    this.enVivo.alCambiar(['PEDIDOS', 'RESERVAS'], destruccion, () => this.cargar());
    const cada = setInterval(() => this.cargar(), 60000);
    destruccion.onDestroy(() => clearInterval(cada));
  }

  /** Vuelve a pedir los números. Si algo falla, se queda con lo que ya tenía (son solo contadores). */
  cargar(): void {
    forkJoin({
      abiertos: this.pedidos.abiertos().pipe(catchError(() => of(null))),
      llevar: this.pedidos.sinMesa().pipe(catchError(() => of(null))),
      reservas: this.reservas.delDia(hoyLima()).pipe(catchError(() => of(null))),
    }).subscribe(({ abiertos, llevar, reservas }) => {
      if (abiertos === null && llevar === null && reservas === null) {
        return;
      }
      this.estado.set(calcularResumen(abiertos ?? [], llevar ?? [], reservas ?? []));
    });
  }
}
