import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_URL } from './config';

/** Un cliente frecuente con lo básico de su consumo (solo cuentan las ventas cobradas y no anuladas). */
export interface Cliente {
  id: number;
  /** 8 números. */
  dni: string;
  nombre: string;
  celular: string | null;
  correo: string | null;
  /** Fecha como 1990-05-21, o null. */
  cumpleanos: string | null;
  notas: string | null;
  /** Saldo de puntos. Puede ser negativo si se anuló una venta cuyos puntos ya había usado. */
  puntos: number;
  visitas: number;
  gastado: number;
  /** Fecha de la última compra (hora UTC, 2026-11-18T07:05:12Z), o null si todavía no compró. */
  ultimaVisita: string | null;
}

/** El cliente puesto en una cuenta: lo justo para la mesa y el cobro. */
export interface ClienteEnCuenta {
  id: number;
  dni: string;
  nombre: string;
  puntos: number;
}

export interface VisitaCliente {
  pedidoId: number;
  ticket: number;
  fecha: string;
  mesa: string;
  total: number;
  puntosGanados: number;
  puntosCanjeados: number;
  /** En qué sucursal fue (Mejora 12: los clientes se comparten entre sucursales); null si hay una sola. */
  sucursal: string | null;
}

export interface FavoritoCliente {
  nombre: string;
  cantidad: number;
}

export type TipoMovimientoPuntos = 'GANADOS' | 'CANJEADOS' | 'AJUSTE' | 'ANULACION';

export interface MovimientoPuntos {
  id: number;
  tipo: TipoMovimientoPuntos;
  /** Con signo: positivo suma, negativo resta. */
  puntos: number;
  /** El saldo que quedó. */
  saldo: number;
  ticket: number | null;
  motivo: string | null;
  registradoPor: string;
  creadoEn: string;
  /** En qué sucursal pasó; null si hay una sola. */
  sucursal: string | null;
}

export interface ClienteDetalle {
  cliente: Cliente;
  ticketPromedio: number;
  visitas: VisitaCliente[];
  favoritos: FavoritoCliente[];
  movimientos: MovimientoPuntos[];
}

export interface ClienteRequest {
  dni: string;
  nombre: string;
  celular: string | null;
  correo: string | null;
  /** Fecha como 1990-05-21, o null. */
  cumpleanos: string | null;
  notas: string | null;
}

/** Cómo funcionan los puntos: cuántos soles dan 1 punto y cuánto vale 1 punto al canjearlo. */
export interface ProgramaPuntos {
  activo: boolean;
  solesPorPunto: number;
  valorPunto: number;
}

/** Clientes frecuentes. El restaurante lo decide el servidor según tu sesión, nunca se envía desde aquí. */
@Injectable({ providedIn: 'root' })
export class ClientesApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_URL}/api/clientes`;

  /** Por DNI (números) o por nombre; sin texto, los últimos registrados o cambiados. Como mucho 50. */
  buscar(texto = ''): Observable<Cliente[]> {
    const params = texto.trim() ? new HttpParams().set('buscar', texto.trim()) : undefined;
    return this.http.get<Cliente[]>(this.url, { params });
  }

  obtener(id: number): Observable<ClienteDetalle> {
    return this.http.get<ClienteDetalle>(`${this.url}/${id}`);
  }

  crear(datos: ClienteRequest): Observable<Cliente> {
    return this.http.post<Cliente>(this.url, datos);
  }

  actualizar(id: number, datos: ClienteRequest): Observable<Cliente> {
    return this.http.put<Cliente>(`${this.url}/${id}`, datos);
  }

  /** Sumar (positivo) o quitar (negativo) puntos a mano, con motivo. Solo el administrador. */
  ajustar(id: number, puntos: number, motivo: string): Observable<ClienteDetalle> {
    return this.http.post<ClienteDetalle>(`${this.url}/${id}/ajustes`, { puntos, motivo });
  }

  programa(): Observable<ProgramaPuntos> {
    return this.http.get<ProgramaPuntos>(`${this.url}/programa`);
  }

  /** Solo el administrador. */
  guardarPrograma(datos: ProgramaPuntos): Observable<ProgramaPuntos> {
    return this.http.put<ProgramaPuntos>(`${this.url}/programa`, datos);
  }
}
