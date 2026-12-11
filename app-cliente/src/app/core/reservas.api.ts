import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';

import { API_URL } from './config';

/**
 * PENDIENTE: todavía no llega. LLEGO: se sentó (tiene su cuenta). CANCELADA. NO_LLEGO: pasaron 15 minutos de su hora
 * (o se marcó a mano).
 */
export type EstadoReserva = 'PENDIENTE' | 'LLEGO' | 'CANCELADA' | 'NO_LLEGO';

export interface MesaDeReserva {
  id: number;
  nombre: string;
}

export interface ClienteDeReserva {
  id: number;
  dni: string;
  nombre: string;
}

export interface Reserva {
  id: number;
  /** Día y hora en UTC (2026-12-13T01:00:00Z = 12/12 a las 8:00 pm en Lima). */
  fechaHora: string;
  personas: number;
  nombre: string;
  telefono: string | null;
  cliente: ClienteDeReserva | null;
  nota: string | null;
  estado: EstadoReserva;
  /** Si ahora mismo su mesa se ve "Reservada" en el mapa (desde 1 hora antes hasta 15 minutos después). */
  enElMapa: boolean;
  /** Las mesas elegidas, la principal primero. Vacío = se elige al llegar. */
  mesas: MesaDeReserva[];
  /** La cuenta que se abrió cuando llegó. */
  pedidoId: number | null;
  llegoEn: string | null;
  creadaPor: string;
  creadaEn: string;
  actualizadaPor: string | null;
}

export interface ReservaRequest {
  /** Con zona horaria: 2026-12-12T20:00:00-05:00. */
  fechaHora: string;
  personas: number;
  nombre: string;
  telefono: string | null;
  clienteId: number | null;
  nota: string | null;
  mesaIds: number[];
}

/** Llegó el cliente: la reserva y la mesa principal donde se abrió su cuenta. */
export interface Llegada {
  reserva: Reserva;
  mesaId: number;
  pedidoId: number;
}

/** Si el servidor todavía no manda algo (versión anterior), se toma como "no hay". */
export function normalizarReserva(r: Reserva): Reserva {
  return { ...r, mesas: r.mesas ?? [], cliente: r.cliente ?? null, enElMapa: r.enElMapa ?? false };
}

/** Reservas de mesas. El restaurante lo decide el servidor según tu sesión, nunca se envía desde aquí. */
@Injectable({ providedIn: 'root' })
export class ReservasApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_URL}/api/reservas`;

  /** Las reservas de un día de Lima ("2026-12-12"). */
  delDia(fecha: string): Observable<Reserva[]> {
    return this.http.get<Reserva[]>(this.url, { params: { fecha } }).pipe(map((l) => l.map(normalizarReserva)));
  }

  /** Las que ahora mismo se ven en el mapa de mesas. */
  enElMapa(): Observable<Reserva[]> {
    return this.http.get<Reserva[]>(`${this.url}/mapa`).pipe(map((l) => l.map(normalizarReserva)));
  }

  crear(datos: ReservaRequest): Observable<Reserva> {
    return this.http.post<Reserva>(this.url, datos).pipe(map(normalizarReserva));
  }

  editar(id: number, datos: ReservaRequest): Observable<Reserva> {
    return this.http.put<Reserva>(`${this.url}/${id}`, datos).pipe(map(normalizarReserva));
  }

  /** CANCELADA, NO_LLEGO o PENDIENTE (volver a dejarla pendiente). */
  cambiarEstado(id: number, estado: 'CANCELADA' | 'NO_LLEGO' | 'PENDIENTE'): Observable<Reserva> {
    return this.http.post<Reserva>(`${this.url}/${id}/estado`, { estado }).pipe(map(normalizarReserva));
  }

  /** Llegó: se abre su cuenta en la primera mesa y se juntan las demás. Vacío = las mesas de la reserva. */
  llego(id: number, mesaIds: number[]): Observable<Llegada> {
    return this.http
      .post<Llegada>(`${this.url}/${id}/llego`, { mesaIds })
      .pipe(map((l) => ({ ...l, reserva: normalizarReserva(l.reserva) })));
  }
}
