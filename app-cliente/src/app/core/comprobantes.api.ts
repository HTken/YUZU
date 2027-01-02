import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { TicketVenta } from './caja.api';
import { API_URL } from './config';

export type TipoDocumento = 'NOTA_VENTA' | 'BOLETA' | 'FACTURA' | 'NOTA_CREDITO';

/** Una fila de "Boletas y facturas". */
export interface FilaComprobante {
  pedidoId: number;
  /** Solo en las notas de crédito. */
  notaId: number | null;
  tipo: TipoDocumento;
  /** "B001-00000012"; en la nota de venta, el número de ticket. */
  numero: string;
  fecha: string;
  documento: string | null;
  nombre: string | null;
  total: number;
  anulado: boolean;
  anula: string | null;
}

/** Boletas y facturas (administrador y cajero). Todavía no se envían a SUNAT. */
@Injectable({ providedIn: 'root' })
export class ComprobantesApi {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_URL}/api/comprobantes`;

  /** Días en hora de Lima, "AAAA-MM-DD". */
  listar(desde: string, hasta: string): Observable<FilaComprobante[]> {
    return this.http.get<FilaComprobante[]>(this.url, { params: new HttpParams().set('desde', desde).set('hasta', hasta) });
  }

  documento(fila: FilaComprobante): Observable<TicketVenta> {
    const ruta = fila.notaId !== null ? `notas/${fila.notaId}` : `ventas/${fila.pedidoId}`;
    return this.http.get<TicketVenta>(`${this.url}/${ruta}`);
  }

  /** El RUC del negocio ("" si falta). */
  emisor(): Observable<{ ruc: string }> {
    return this.http.get<{ ruc: string }>(`${this.url}/emisor`);
  }

  /** Lo usado antes con ese DNI o RUC; null si es la primera vez. */
  cliente(documento: string): Observable<{ nombre: string; direccion: string | null } | null> {
    return this.http.get<{ nombre: string; direccion: string | null } | null>(`${this.url}/cliente`, {
      params: new HttpParams().set('documento', documento),
    });
  }
}
