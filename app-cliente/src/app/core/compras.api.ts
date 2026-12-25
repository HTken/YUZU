import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_URL } from './config';

export type TipoComprobante = 'FACTURA' | 'BOLETA' | 'NOTA_VENTA' | 'GUIA' | 'NINGUNO';
/** Los precios ya traen IGV, se le suma el 18 % o está exonerada. */
export type IgvModo = 'INCLUIDO' | 'SUMADO' | 'EXONERADO';
export type Condicion = 'CONTADO' | 'CREDITO';
export type MetodoProveedor = 'EFECTIVO' | 'TRANSFERENCIA' | 'YAPE' | 'PLIN' | 'TARJETA';
/** Se calcula: POR_PAGAR, VENCIDA (tiene saldo y pasó su vencimiento), PAGADA o ANULADA. */
export type EstadoPago = 'POR_PAGAR' | 'VENCIDA' | 'PAGADA' | 'ANULADA';

export interface Proveedor {
  id: number;
  nombre: string;
  ruc: string | null;
  contacto: string | null;
  telefono: string | null;
  correo: string | null;
  direccion: string | null;
  /** Cuántos días de crédito da normalmente (propone el vencimiento de cada compra). */
  diasCredito: number | null;
  notas: string | null;
  activo: boolean;
  /** Lo que se le debe (todas sus compras). */
  deuda: number;
  /** De eso, lo que ya venció. */
  vencido: number;
  compras: number;
  /** "2026-12-11", o null. */
  ultimaCompra: string | null;
  /** Qué vende. */
  rubro: string | null;
}

export interface ProveedorRequest {
  nombre: string;
  ruc: string | null;
  contacto: string | null;
  telefono: string | null;
  correo: string | null;
  direccion: string | null;
  diasCredito: number | null;
  notas: string | null;
  activo: boolean;
  rubro: string | null;
}

/** Una compra en la lista. Fechas "2026-12-11" (día de Lima). */
export interface CompraResumen {
  id: number;
  fecha: string;
  proveedorId: number;
  proveedor: string;
  tipoComprobante: TipoComprobante;
  numeroComprobante: string | null;
  /** "Factura F001-123" o "Sin comprobante". */
  comprobante: string;
  condicion: Condicion;
  venceEn: string | null;
  total: number;
  pagado: number;
  saldo: number;
  estado: 'REGISTRADA' | 'ANULADA';
  estadoPago: EstadoPago;
  /** Negativo si ya venció; null si no debe nada o no tiene vencimiento. */
  diasParaVencer: number | null;
  insumos: number;
  /** El día del último pago, solo si ya está pagada. */
  pagadaEn: string | null;
}

export interface LineaCompra {
  insumoId: number;
  insumo: string;
  unidad: string;
  cantidad: number;
  costoTotal: number;
  costoUnitario: number;
}

export interface PagoProveedor {
  id: number;
  monto: number;
  metodo: MetodoProveedor;
  deCaja: boolean;
  nota: string | null;
  registradoPor: string;
  /** UTC. */
  registradoEn: string;
  anulado: boolean;
  anuladoPor: string | null;
  anuladoEn: string | null;
}

export interface CompraDetalle {
  compra: CompraResumen;
  nota: string | null;
  lineas: LineaCompra[];
  pagos: PagoProveedor[];
  registradaPor: string;
  registradaEn: string;
  anuladaPor: string | null;
  anuladaEn: string | null;
  motivoAnulacion: string | null;
  subtotal: number;
  descuento: number;
  /** null en las compras de antes. */
  igvModo: IgvModo | null;
  igv: number;
}

/** La pantalla de compras: deudas de siempre + las compras del periodo (o las por pagar). */
export interface ListaCompras {
  porPagar: number;
  vencido: number;
  porVencer7Dias: number;
  compradoEnPeriodo: number;
  compras: CompraResumen[];
}

export interface FiltroCompras {
  desde?: string;
  hasta?: string;
  proveedorId?: number | null;
  /** CON_SALDO: todo lo que se debe, vencido o no. */
  estado?: EstadoPago | 'CON_SALDO' | '';
}

export interface LineaCompraRequest {
  insumoId: number;
  cantidad: number;
  costoTotal: number;
}

export interface CompraRequest {
  proveedorId: number;
  fecha: string;
  tipoComprobante: TipoComprobante;
  numeroComprobante: string | null;
  condicion: Condicion;
  venceEn: string | null;
  lineas: LineaCompraRequest[];
  metodoPago: MetodoProveedor | null;
  deCaja: boolean;
  nota: string | null;
  descuento: number;
  igvModo: IgvModo;
  /** false: sus precios no se usan como "último precio". */
  actualizaPrecio: boolean;
}

export interface PagoRequest {
  monto: number;
  metodo: MetodoProveedor;
  deCaja: boolean;
  nota: string | null;
}

export interface UltimoPrecio {
  insumoId: number;
  costoUnitario: number;
  fecha: string;
  proveedor: string | null;
}

/** Proveedores y compras: solo el administrador. El restaurante lo decide el servidor según tu sesión. */
@Injectable({ providedIn: 'root' })
export class ComprasApi {
  private readonly http = inject(HttpClient);
  private readonly urlProveedores = `${API_URL}/api/proveedores`;
  private readonly urlCompras = `${API_URL}/api/compras`;

  proveedores(): Observable<Proveedor[]> {
    return this.http.get<Proveedor[]>(this.urlProveedores);
  }

  crearProveedor(datos: ProveedorRequest): Observable<Proveedor> {
    return this.http.post<Proveedor>(this.urlProveedores, datos);
  }

  actualizarProveedor(id: number, datos: ProveedorRequest): Observable<Proveedor> {
    return this.http.put<Proveedor>(`${this.urlProveedores}/${id}`, datos);
  }

  compras(filtro: FiltroCompras): Observable<ListaCompras> {
    const params: Record<string, string> = {};
    if (filtro.desde) {
      params['desde'] = filtro.desde;
    }
    if (filtro.hasta) {
      params['hasta'] = filtro.hasta;
    }
    if (filtro.proveedorId) {
      params['proveedorId'] = String(filtro.proveedorId);
    }
    if (filtro.estado) {
      params['estado'] = filtro.estado;
    }
    return this.http.get<ListaCompras>(this.urlCompras, { params });
  }

  detalle(id: number): Observable<CompraDetalle> {
    return this.http.get<CompraDetalle>(`${this.urlCompras}/${id}`);
  }

  ultimosPrecios(): Observable<UltimoPrecio[]> {
    return this.http.get<UltimoPrecio[]>(`${this.urlCompras}/ultimos-precios`);
  }

  registrar(datos: CompraRequest): Observable<CompraDetalle> {
    return this.http.post<CompraDetalle>(this.urlCompras, datos);
  }

  pagar(id: number, datos: PagoRequest): Observable<CompraDetalle> {
    return this.http.post<CompraDetalle>(`${this.urlCompras}/${id}/pagos`, datos);
  }

  anularPago(id: number, pagoId: number): Observable<CompraDetalle> {
    return this.http.post<CompraDetalle>(`${this.urlCompras}/${id}/pagos/${pagoId}/anular`, {});
  }

  anular(id: number, motivo: string): Observable<CompraDetalle> {
    return this.http.post<CompraDetalle>(`${this.urlCompras}/${id}/anular`, { motivo });
  }
}
